// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class CellarDb extends SQLiteOpenHelper {
    static final String[] FIELDS = {"producer","name","vintage","rack","slot","drinkFrom","drinkUntil","peakFrom","peakUntil","priceCents","notes","consumed"};
    CellarDb(Context context) { super(context, "kellerklar.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE bottles (id INTEGER PRIMARY KEY, producer TEXT NOT NULL, name TEXT NOT NULL, vintage INTEGER, rack TEXT NOT NULL, slot TEXT NOT NULL, rackKey TEXT NOT NULL, slotKey TEXT NOT NULL, drinkFrom INTEGER, drinkUntil INTEGER, peakFrom INTEGER, peakUntil INTEGER, priceCents INTEGER, notes TEXT NOT NULL, consumed INTEGER NOT NULL DEFAULT 0 CHECK(consumed IN (0,1)), photo BLOB)");
        db.execSQL("CREATE UNIQUE INDEX unique_active_slot ON bottles(rackKey,slotKey) WHERE consumed=0 AND rackKey<>'' AND slotKey<>''");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing migration; data not deleted.");
    }

    private static ContentValues values(Bottle b) {
        b.validate();
        ContentValues v = new ContentValues();
        v.put("producer", b.producer); v.put("name", b.name); v.put("vintage", b.vintage);
        v.put("rack", b.rack); v.put("slot", b.slot);
        v.put("rackKey", Bottle.normalize(b.rack)); v.put("slotKey", Bottle.normalize(b.slot));
        v.put("drinkFrom", b.drinkFrom); v.put("drinkUntil", b.drinkUntil);
        v.put("peakFrom", b.peakFrom); v.put("peakUntil", b.peakUntil);
        v.put("priceCents", b.priceCents); v.put("notes", b.notes);
        v.put("consumed", b.consumed ? 1 : 0);
        return v;
    }
    long save(Bottle b) {
        ContentValues v = values(b);
        SQLiteDatabase db = getWritableDatabase();
        if (b.id == 0) return db.insertOrThrow("bottles", null, v);
        if (db.update("bottles", v, "id=?", new String[]{Long.toString(b.id)}) != 1) throw new IllegalStateException("Flasche nicht gefunden.");
        return b.id;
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
        b.vintage=integer(c,"vintage"); b.rack=string(c,"rack"); b.slot=string(c,"slot");
        b.drinkFrom=integer(c,"drinkFrom"); b.drinkUntil=integer(c,"drinkUntil");
        b.peakFrom=integer(c,"peakFrom"); b.peakUntil=integer(c,"peakUntil");
        int p=col(c,"priceCents"); b.priceCents=c.isNull(p)?null:c.getLong(p);
        b.notes=string(c,"notes"); b.consumed=integer(c,"consumed")==1;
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
    JSONObject exportBackup() throws Exception {
        JSONArray rows=new JSONArray();
        for(Bottle b:list()) {
            ContentValues v=values(b); JSONObject row=new JSONObject();
            for(String f:FIELDS) row.put(f,v.get(f)==null?JSONObject.NULL:v.get(f));
            byte[] p=photo(b.id); if(p!=null) row.put("photo",Base64.encodeToString(p,Base64.NO_WRAP));
            rows.put(row);
        }
        return new JSONObject().put("format","kellerklar-local").put("version",1).put("bottles",rows);
    }
    private static Integer optYear(JSONObject o,String k) throws Exception {
        if(o.isNull(k)) return null;
        return Bottle.year(o.get(k).toString());
    }
    private static Bottle fromJson(JSONObject o) throws Exception {
        Bottle b=new Bottle();
        b.name=o.getString("name"); b.producer=o.getString("producer"); b.vintage=optYear(o,"vintage");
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
        b.consumed=state.equals("1"); b.validate(); return b;
    }
    // All-or-nothing replacement; malformed backup or slot conflict rolls back.
    void restoreBackup(JSONObject data) throws Exception {
        if(!"kellerklar-local".equals(data.getString("format")) || data.getInt("version")!=1)
            throw new IllegalArgumentException("Kein unterstütztes Kellerklar-Backup.");
        JSONArray rows=data.getJSONArray("bottles");
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            db.delete("bottles",null,null);
            for(int i=0;i<rows.length();i++) {
                JSONObject row=rows.getJSONObject(i); ContentValues v=values(fromJson(row));
                if(!row.isNull("photo")) {
                    byte[] p=Base64.decode(row.getString("photo"),Base64.DEFAULT);
                    if(p.length>500000 || p.length<1) throw new IllegalArgumentException("Ungültiges Foto im Backup.");
                    BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(p,0,p.length,bounds);
                    if(bounds.outWidth<1 || bounds.outWidth>1600 || bounds.outHeight<1 || bounds.outHeight>1600)
                        throw new IllegalArgumentException("Ungültige Fotoabmessungen im Backup.");
                    v.put("photo",p);
                }
                db.insertOrThrow("bottles",null,v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
