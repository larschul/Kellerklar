// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;
import android.graphics.BitmapFactory;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.Reader;
import java.io.Writer;
import java.util.HashSet;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class CellarDb extends SQLiteOpenHelper {
    static final String[] LEGACY_FIELDS = {"producer","name","vintage","rack","slot","drinkFrom","drinkUntil","peakFrom","peakUntil","priceCents","notes","consumed"};
    static final String[] EXTRA_FIELDS = {"country","region","grapes","wineType"};
    static final String[] FIELDS = {"producer","name","vintage","rack","slot","drinkFrom","drinkUntil","peakFrom","peakUntil","priceCents","notes","consumed","country","region","grapes","wineType","sharedSlot"};
    CellarDb(Context context) { super(context, "kellerklar.db", null, 3); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE bottles (id INTEGER PRIMARY KEY, producer TEXT NOT NULL, name TEXT NOT NULL, vintage INTEGER, rack TEXT NOT NULL, slot TEXT NOT NULL, rackKey TEXT NOT NULL, slotKey TEXT NOT NULL, drinkFrom INTEGER, drinkUntil INTEGER, peakFrom INTEGER, peakUntil INTEGER, priceCents INTEGER, notes TEXT NOT NULL, consumed INTEGER NOT NULL DEFAULT 0 CHECK(consumed IN (0,1)), photo BLOB, country TEXT NOT NULL DEFAULT '', region TEXT NOT NULL DEFAULT '', grapes TEXT NOT NULL DEFAULT '', wineType TEXT NOT NULL DEFAULT '', sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK(sharedSlot IN (0,1)))");
        createLocationRules(db);
    }
    private void createLocationRules(SQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX unique_active_slot ON bottles(rackKey,slotKey) WHERE consumed=0 AND sharedSlot=0 AND rackKey<>'' AND slotKey<>''");
        db.execSQL("CREATE INDEX active_location ON bottles(rackKey,slotKey,sharedSlot) WHERE consumed=0");
        db.execSQL("CREATE TRIGGER prevent_mixed_location_insert BEFORE INSERT ON bottles WHEN NEW.consumed=0 AND NEW.rackKey<>'' AND NEW.slotKey<>'' AND EXISTS (SELECT 1 FROM bottles WHERE consumed=0 AND rackKey=NEW.rackKey AND slotKey=NEW.slotKey AND sharedSlot<>NEW.sharedSlot) BEGIN SELECT RAISE(ABORT,'Conflicting location type'); END");
        db.execSQL("CREATE TRIGGER prevent_mixed_location_update BEFORE UPDATE ON bottles WHEN NEW.consumed=0 AND NEW.rackKey<>'' AND NEW.slotKey<>'' AND EXISTS (SELECT 1 FROM bottles WHERE id<>OLD.id AND consumed=0 AND rackKey=NEW.rackKey AND slotKey=NEW.slotKey AND sharedSlot<>NEW.sharedSlot) BEGIN SELECT RAISE(ABORT,'Conflicting location type'); END");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (newVersion!=3 || oldVersion<1 || oldVersion>2) throw new IllegalStateException("Missing migration; data not deleted.");
        if (oldVersion == 1) {
            db.execSQL("ALTER TABLE bottles ADD COLUMN country TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN region TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN grapes TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN wineType TEXT NOT NULL DEFAULT ''");
        }
        db.execSQL("ALTER TABLE bottles ADD COLUMN sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK(sharedSlot IN (0,1))");
        db.execSQL("DROP INDEX unique_active_slot");
        createLocationRules(db);
    }

    private static ContentValues values(Bottle b) {
        b.validate();
        ContentValues v = new ContentValues();
        v.put("producer", b.producer); v.put("name", b.name); v.put("vintage", b.vintage);
        v.put("country", b.country); v.put("region", b.region); v.put("grapes", b.grapes); v.put("wineType", b.wineType);
        v.put("rack", b.rack); v.put("slot", b.slot);
        v.put("rackKey", Bottle.normalize(b.rack)); v.put("slotKey", Bottle.normalize(b.slot));
        v.put("drinkFrom", b.drinkFrom); v.put("drinkUntil", b.drinkUntil);
        v.put("peakFrom", b.peakFrom); v.put("peakUntil", b.peakUntil);
        v.put("priceCents", b.priceCents); v.put("notes", b.notes);
        v.put("consumed", b.consumed ? 1 : 0); v.put("sharedSlot",b.sharedSlot?1:0);
        return v;
    }
    long saveBatch(Bottle b, int quantity, byte[] picture) {
        return saveBatches(java.util.Collections.singletonList(b),java.util.Collections.singletonList(quantity),picture);
    }
    /** Atomic intake for mixed vintages; only the first vintage receives its label photo. */
    long saveBatches(List<Bottle> batches,List<Integer> quantities,byte[] picture) {
        if(batches.isEmpty() || batches.size()!=quantities.size() || batches.size()>21)
            throw new IllegalArgumentException("Ungültige Jahrgangsliste.");
        int total=0;
        for(int j=0;j<batches.size();j++){
            Bottle b=batches.get(j);int quantity=quantities.get(j);
            if(quantity<1||quantity>200||(b.id!=0&&(quantity!=1||batches.size()!=1)))
                throw new IllegalArgumentException("Ungültige Anzahl.");
            b.validate();b.storageSlot(quantity-1);
            if(batches.size()>1 && (!b.sharedSlot||!Bottle.normalize(b.rack).equals(Bottle.normalize(batches.get(0).rack))
                ||!Bottle.normalize(b.slot).equals(Bottle.normalize(batches.get(0).slot))))
                throw new IllegalArgumentException("Mehrere Jahrgänge benötigen dasselbe Grossfach.");
            total+=quantity;
        }
        if(total>1000) throw new IllegalArgumentException("Maximal 1000 Flaschen pro Erfassung.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            long firstId=0;
            for(int j=0;j<batches.size();j++){
                Bottle b=batches.get(j);String first=b.slot;
                try{
                    for(int i=0;i<quantities.get(j);i++){
                        b.slot=b.sharedSlot?first:Bottle.batchSlot(first,i);
                        ContentValues v=values(b);
                        if(j==0&&picture!=null)v.put("photo",picture);
                        long id;
                        if(b.id==0)id=db.insertOrThrow("bottles",null,v);
                        else{
                            if(db.update("bottles",v,"id=?",new String[]{Long.toString(b.id)})!=1)
                                throw new IllegalStateException("Flasche nicht gefunden.");
                            id=b.id;
                        }
                        if(firstId==0)firstId=id;
                    }
                }finally{b.slot=first;}
            }
            db.setTransactionSuccessful();return firstId;
        }finally{db.endTransaction();}
    }
    void consume(long id) {
        ContentValues v = new ContentValues(); v.put("consumed", 1);
        getWritableDatabase().update("bottles", v, "id=?", new String[]{Long.toString(id)});
    }
    void delete(long id) { getWritableDatabase().delete("bottles", "id=?", new String[]{Long.toString(id)}); }
    void photo(long id, byte[] data) {
        ContentValues v = new ContentValues(); v.put("photo", data);
        getWritableDatabase().update("bottles", v, "id=?", new String[]{Long.toString(id)});
    }
    byte[] photo(long id) {
        try (Cursor c = getReadableDatabase().query("bottles", new String[]{"photo"}, "id=?", new String[]{Long.toString(id)}, null,null,null)) {
            return c.moveToFirst() && !c.isNull(0) ? c.getBlob(0) : null;
        }
    }
    private static int col(Cursor c,String name) { return c.getColumnIndexOrThrow(name); }
    private static Integer integer(Cursor c,String n) { int i=col(c,n); return c.isNull(i)?null:c.getInt(i); }
    private static String string(Cursor c,String n) { return c.getString(col(c,n)); }
    private static Bottle read(Cursor c) {
        Bottle b = new Bottle();
        b.id=c.getLong(col(c,"id")); b.name=string(c,"name"); b.producer=string(c,"producer");
        b.country=string(c,"country"); b.region=string(c,"region"); b.grapes=string(c,"grapes"); b.wineType=string(c,"wineType");
        b.vintage=integer(c,"vintage"); b.rack=string(c,"rack"); b.slot=string(c,"slot");
        b.drinkFrom=integer(c,"drinkFrom"); b.drinkUntil=integer(c,"drinkUntil");
        b.peakFrom=integer(c,"peakFrom"); b.peakUntil=integer(c,"peakUntil");
        int p=col(c,"priceCents"); b.priceCents=c.isNull(p)?null:c.getLong(p);
        b.notes=string(c,"notes"); b.consumed=integer(c,"consumed")==1; b.sharedSlot=integer(c,"sharedSlot")==1;
        return b;
    }
    List<Bottle> list() {
        List<Bottle> result=new ArrayList<>();
        String[] projection=new String[FIELDS.length+1]; projection[0]="id";
        System.arraycopy(FIELDS,0,projection,1,FIELDS.length);
        try (Cursor c=getReadableDatabase().query("bottles",projection,null,null,null,null,"name COLLATE NOCASE, vintage, id")) {
            while(c.moveToNext()) result.add(read(c));
        }
        return result;
    }
    // Version 3 includes shared compartments and preserves legacy restore support.
    void exportBackup(Writer out) throws Exception {
        out.write("{\"format\":\"kellerklar-local\",\"version\":3,\"bottles\":[");
        boolean first=true;
        for(Bottle b:list()) {
            ContentValues v=values(b); JSONObject row=new JSONObject();
            for(String f:FIELDS) row.put(f,v.get(f)==null?JSONObject.NULL:v.get(f));
            byte[] p=photo(b.id); if(p!=null) row.put("photo",Base64.encodeToString(p,Base64.NO_WRAP));
            if(!first) out.write(",");
            out.write(row.toString()); first=false;
        }
        out.write("]}");
    }
    private static String csv(String value) {
        String s=value==null?"":value;
        if(!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0))>=0) s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    void exportCsv(Writer out) throws Exception {
        out.write("\ufeffProduzent;Wein;Jahrgang;Land;Region;Rebsorten;Weintyp;Regal;Platz;Platztyp;Status;Preis CHF;Trinkfenster von;Trinkfenster bis;Persönliches Fenster von;Persönliches Fenster bis;Notizen\r\n");
        for(Bottle b:list()) {
            String[] fields={b.producer,b.name,b.vintage==null?"":b.vintage.toString(),b.country,b.region,b.grapes,b.wineType,b.rack,b.slot,b.sharedSlot?"Grossfach":"Einzelplatz",b.consumed?"Getrunken":"Bestand",Bottle.price(b.priceCents),
                b.drinkFrom==null?"":b.drinkFrom.toString(),b.drinkUntil==null?"":b.drinkUntil.toString(),b.peakFrom==null?"":b.peakFrom.toString(),b.peakUntil==null?"":b.peakUntil.toString(),b.notes};
            for(int i=0;i<fields.length;i++){if(i!=0)out.write(";");out.write(csv(fields[i]));} out.write("\r\n");
        }
    }
    private static Integer optYear(JSONObject o,String k) throws Exception {
        if(o.isNull(k)) return null;
        return Bottle.year(o.get(k).toString());
    }
    private static Bottle fromJson(JSONObject o) throws Exception {
        Bottle b=new Bottle();
        b.name=o.getString("name"); b.producer=o.getString("producer"); b.vintage=optYear(o,"vintage");
        b.country=o.optString("country",""); b.region=o.optString("region",""); b.grapes=o.optString("grapes",""); b.wineType=o.optString("wineType","");
        b.rack=o.getString("rack"); b.slot=o.getString("slot");
        b.drinkFrom=optYear(o,"drinkFrom"); b.drinkUntil=optYear(o,"drinkUntil");
        b.peakFrom=optYear(o,"peakFrom"); b.peakUntil=optYear(o,"peakUntil");
        if(!o.isNull("priceCents")) {
            String p=o.get("priceCents").toString();
            if(!p.matches("[0-9]{1,11}")) throw new IllegalArgumentException("Ungültiger Preis im Backup.");
            b.priceCents=Long.parseLong(p);
        }
        b.notes=o.getString("notes");
        String state=o.get("consumed").toString();
        if(!state.equals("0")&&!state.equals("1")) throw new IllegalArgumentException("Ungültiger Flaschenstatus.");
        b.consumed=state.equals("1");
        String shared=o.optString("sharedSlot","0");
        if(!shared.equals("0")&&!shared.equals("1"))throw new IllegalArgumentException("Ungültiger Platztyp.");
        b.sharedSlot=shared.equals("1");b.validate();return b;
    }
    // All-or-nothing replacement. Read one row at a time; validate even if
    // the format/version keys appear after the array in an older backup.
    int restoreBackup(Reader source) throws Exception {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try (JsonReader data=new JsonReader(source)) {
            db.delete("bottles",null,null);
            String format=null; int version=-1,count=0; boolean rowsSeen=false, missingExtra=false, missingShared=false;
            HashSet<String> keys=new HashSet<>();
            data.beginObject();
            while(data.hasNext()){
                String key=data.nextName();
                if(!keys.add(key)) throw new IllegalArgumentException("Doppeltes Backup-Feld.");
                switch(key){
                case "format": format=data.nextString(); break;
                case "version": version=data.nextInt(); break;
                case "bottles":
                    data.beginArray(); rowsSeen=true;
                    while(data.hasNext()){
                        JSONObject row=new JSONObject();
                        data.beginObject();
                        while(data.hasNext()){
                            String k=data.nextName();
                            if(row.has(k)) throw new IllegalArgumentException("Doppeltes Flaschenfeld.");
                            if(data.peek()==JsonToken.NULL){data.nextNull();row.put(k,JSONObject.NULL);}
                            else if(data.peek()==JsonToken.STRING||data.peek()==JsonToken.NUMBER) row.put(k,data.nextString());
                            else throw new IllegalArgumentException("Ungültiges Flaschenfeld.");
                        }
                        data.endObject();
                        for(String f:LEGACY_FIELDS) if(!row.has(f)) throw new IllegalArgumentException("Fehlendes Flaschenfeld: "+f);
                        for(String f:EXTRA_FIELDS) if(!row.has(f)||row.isNull(f)) missingExtra=true;
                        if(!row.has("sharedSlot")||row.isNull("sharedSlot"))missingShared=true;
                        ContentValues v=values(fromJson(row));
                        if(!row.isNull("photo")){
                            String encoded=row.getString("photo");
                            if(encoded.length()>670000) throw new IllegalArgumentException("Ungültiges Foto im Backup.");
                            byte[] p=Base64.decode(encoded,Base64.DEFAULT);
                            if(p.length>500000||p.length<1) throw new IllegalArgumentException("Ungültiges Foto im Backup.");
                            BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
                            BitmapFactory.decodeByteArray(p,0,p.length,bounds);
                            if(bounds.outWidth<1||bounds.outWidth>1600||bounds.outHeight<1||bounds.outHeight>1600)
                                throw new IllegalArgumentException("Ungültige Fotoabmessungen im Backup.");
                            v.put("photo",p);
                        }
                        db.insertOrThrow("bottles",null,v); count++;
                    }
                    data.endArray(); break;
                default: data.skipValue();
                }
            }
            data.endObject();
            if(data.peek()!=JsonToken.END_DOCUMENT||!rowsSeen||!"kellerklar-local".equals(format)||(version<1||version>3)||(version>=2&&missingExtra)||(version==3&&missingShared))
                throw new IllegalArgumentException("Kein unterstütztes oder vollständiges Kellerklar-Backup.");
            db.setTransactionSuccessful(); return count;
        } finally {db.endTransaction();}
    }
}

