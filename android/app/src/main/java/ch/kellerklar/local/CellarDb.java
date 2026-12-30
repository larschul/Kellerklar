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
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

final class CellarDb extends SQLiteOpenHelper {
    static final String[] LEGACY_FIELDS = {"producer","name","vintage","rack","slot","drinkFrom","drinkUntil","peakFrom","peakUntil","priceCents","notes","consumed"};
    static final String[] EXTRA_FIELDS = {"country","region","grapes","wineType"};
    static final String[] MARKET_FIELDS={"bottleMl","marketLowCents","marketValueCents","marketSource","marketAsOf"};
    static final String[] FIELDS = {"producer","name","vintage","rack","slot","drinkFrom","drinkUntil","peakFrom","peakUntil","priceCents","notes","consumed","country","region","grapes","wineType","sharedSlot","bottleMl","marketLowCents","marketValueCents","marketSource","marketAsOf","cellar","criticReviews","wineSource","purchaseSource","removedReason","removedOn","removedNote","removedRating","drinkWindowEvidence"};
    CellarDb(Context context) { super(context, "kellerklar.db", null, 11); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE bottles (id INTEGER PRIMARY KEY, producer TEXT NOT NULL, name TEXT NOT NULL, vintage INTEGER, rack TEXT NOT NULL, slot TEXT NOT NULL, rackKey TEXT NOT NULL, slotKey TEXT NOT NULL, drinkFrom INTEGER, drinkUntil INTEGER, peakFrom INTEGER, peakUntil INTEGER, priceCents INTEGER, notes TEXT NOT NULL, consumed INTEGER NOT NULL DEFAULT 0 CHECK(consumed IN (0,1)), photo BLOB, country TEXT NOT NULL DEFAULT '', region TEXT NOT NULL DEFAULT '', grapes TEXT NOT NULL DEFAULT '', wineType TEXT NOT NULL DEFAULT '', sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK(sharedSlot IN (0,1)), bottleMl INTEGER, marketLowCents INTEGER, marketValueCents INTEGER, marketSource TEXT NOT NULL DEFAULT '', marketAsOf TEXT NOT NULL DEFAULT '', cellar TEXT NOT NULL DEFAULT 'Mein Keller', cellarKey TEXT NOT NULL DEFAULT 'mein keller', criticReviews TEXT NOT NULL DEFAULT '[]', wineSource TEXT NOT NULL DEFAULT '', purchaseSource TEXT NOT NULL DEFAULT '', removedReason TEXT NOT NULL DEFAULT '', removedOn TEXT NOT NULL DEFAULT '', removedNote TEXT NOT NULL DEFAULT '', removedRating INTEGER, drinkWindowEvidence TEXT NOT NULL DEFAULT '')");
        createLocationRules(db);createRackTable(db);createPhysicalRackTable(db);
    }
    private void createRackTable(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS rack_layouts (cellar TEXT NOT NULL, rack TEXT NOT NULL, cellarKey TEXT NOT NULL, rackKey TEXT NOT NULL, rows INTEGER NOT NULL, cols INTEGER NOT NULL, prefix TEXT NOT NULL, coordinate INTEGER NOT NULL, geometry TEXT NOT NULL DEFAULT '', PRIMARY KEY(cellarKey,rackKey))");
    }
    private void createPhysicalRackTable(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS physical_rack_views (name TEXT NOT NULL, nameKey TEXT PRIMARY KEY NOT NULL, rows INTEGER NOT NULL, cols INTEGER NOT NULL, mode INTEGER NOT NULL, firstNumber INTEGER NOT NULL, links TEXT NOT NULL)");
    }
    private void createLocationRules(SQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX unique_active_slot ON bottles(cellarKey,rackKey,slotKey) WHERE consumed=0 AND sharedSlot=0 AND rackKey<>'' AND slotKey<>''");
        db.execSQL("CREATE INDEX active_location ON bottles(cellarKey,rackKey,slotKey,sharedSlot) WHERE consumed=0");
        db.execSQL("CREATE TRIGGER prevent_mixed_location_insert BEFORE INSERT ON bottles WHEN NEW.consumed=0 AND NEW.rackKey<>'' AND NEW.slotKey<>'' AND EXISTS (SELECT 1 FROM bottles WHERE consumed=0 AND cellarKey=NEW.cellarKey AND rackKey=NEW.rackKey AND slotKey=NEW.slotKey AND sharedSlot<>NEW.sharedSlot) BEGIN SELECT RAISE(ABORT,'Conflicting location type'); END");
        db.execSQL("CREATE TRIGGER prevent_mixed_location_update BEFORE UPDATE ON bottles WHEN NEW.consumed=0 AND NEW.rackKey<>'' AND NEW.slotKey<>'' AND EXISTS (SELECT 1 FROM bottles WHERE id<>OLD.id AND consumed=0 AND cellarKey=NEW.cellarKey AND rackKey=NEW.rackKey AND slotKey=NEW.slotKey AND sharedSlot<>NEW.sharedSlot) BEGIN SELECT RAISE(ABORT,'Conflicting location type'); END");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if(newVersion!=11||oldVersion<1||oldVersion>10)throw new IllegalStateException("Missing migration; data not deleted.");
        if(oldVersion<7){
        if (oldVersion == 1) {
            db.execSQL("ALTER TABLE bottles ADD COLUMN country TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN region TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN grapes TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE bottles ADD COLUMN wineType TEXT NOT NULL DEFAULT ''");
        }
        if(oldVersion<3){
            db.execSQL("ALTER TABLE bottles ADD COLUMN sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK(sharedSlot IN (0,1))");

        }
        if(oldVersion<4){
        db.execSQL("ALTER TABLE bottles ADD COLUMN bottleMl INTEGER");
        db.execSQL("ALTER TABLE bottles ADD COLUMN marketLowCents INTEGER");
        db.execSQL("ALTER TABLE bottles ADD COLUMN marketValueCents INTEGER");
        db.execSQL("ALTER TABLE bottles ADD COLUMN marketSource TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE bottles ADD COLUMN marketAsOf TEXT NOT NULL DEFAULT ''");
        }
        if(oldVersion<5){
        db.execSQL("ALTER TABLE bottles ADD COLUMN cellar TEXT NOT NULL DEFAULT 'Mein Keller'");
        db.execSQL("ALTER TABLE bottles ADD COLUMN cellarKey TEXT NOT NULL DEFAULT 'mein keller'");
        db.execSQL("DROP INDEX IF EXISTS unique_active_slot");
        db.execSQL("DROP INDEX IF EXISTS active_location");
        db.execSQL("DROP TRIGGER IF EXISTS prevent_mixed_location_insert");
        db.execSQL("DROP TRIGGER IF EXISTS prevent_mixed_location_update");
        createLocationRules(db);
        }
        if(oldVersion<6){db.execSQL("ALTER TABLE bottles ADD COLUMN criticReviews TEXT NOT NULL DEFAULT '[]'");createRackTable(db);}
        db.execSQL("ALTER TABLE bottles ADD COLUMN wineSource TEXT NOT NULL DEFAULT ''");
        }
        if(oldVersion<8)createPhysicalRackTable(db);
        if(oldVersion<9){
        db.execSQL("ALTER TABLE bottles ADD COLUMN purchaseSource TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE bottles ADD COLUMN removedReason TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE bottles ADD COLUMN removedOn TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE bottles ADD COLUMN removedNote TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE bottles ADD COLUMN removedRating INTEGER");
        }
        if(oldVersion>=6&&oldVersion<10)db.execSQL("ALTER TABLE rack_layouts ADD COLUMN geometry TEXT NOT NULL DEFAULT ''");
        if(oldVersion<11)db.execSQL("ALTER TABLE bottles ADD COLUMN drinkWindowEvidence TEXT NOT NULL DEFAULT ''");
    }

    private static ContentValues values(Bottle b) {
        b.validate();
        ContentValues v = new ContentValues();
        v.put("producer", b.producer); v.put("name", b.name); v.put("vintage", b.vintage);
        v.put("country", b.country); v.put("region", b.region); v.put("grapes", b.grapes); v.put("wineType", b.wineType);
        v.put("cellar",b.cellar);v.put("cellarKey",Bottle.normalize(b.cellar));v.put("rack", b.rack); v.put("slot", b.slot);
        v.put("rackKey", Bottle.normalize(b.rack)); v.put("slotKey", Bottle.normalize(b.slot));
        v.put("drinkFrom", b.drinkFrom); v.put("drinkUntil", b.drinkUntil);v.put("drinkWindowEvidence",b.drinkWindowEvidence);
        v.put("peakFrom", b.peakFrom); v.put("peakUntil", b.peakUntil);
        v.put("priceCents", b.priceCents);v.put("bottleMl",b.bottleMl);v.put("marketLowCents",b.marketLowCents);
        v.put("marketValueCents",b.marketValueCents);v.put("marketSource",b.marketSource);v.put("marketAsOf",b.marketAsOf);
        v.put("notes", b.notes);v.put("wineSource",b.wineSource);
        v.put("purchaseSource",b.purchaseSource);v.put("removedReason",b.removedReason);v.put("removedOn",b.removedOn);
        v.put("removedNote",b.removedNote);v.put("removedRating",b.removedRating);
        try{v.put("criticReviews",CriticReviews.clean(b.criticReviews));}catch(Exception e){throw new IllegalArgumentException("Ungültige Kritikerbewertungen.",e);}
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
        List<RackLayout> layouts=racks();
        RackLayout[] assigned=new RackLayout[batches.size()];
        int[][] positions=new int[batches.size()][];
        for(int j=0;j<batches.size();j++){
            Bottle b=batches.get(j);int quantity=quantities.get(j);
            if(quantity<1||quantity>200||(b.id!=0&&(quantity!=1||batches.size()!=1)))
                throw new IllegalArgumentException("Ungültige Anzahl.");
            b.validate();
            for(RackLayout layout:layouts)if(Bottle.matchesValue(b.cellar,layout.cellar)&&Bottle.matchesValue(b.rack,layout.rack)){
                if(b.sharedSlot)throw new IllegalArgumentException("Dieses Regal hat nur Einzelplätze.");
                assigned[j]=layout;positions[j]=layout.batchIndices(b.slot,quantity);break;
            }
            if(assigned[j]==null)b.storageSlot(quantity-1);
            if(batches.size()>1 && (!b.sharedSlot||!Bottle.normalize(b.cellar).equals(Bottle.normalize(batches.get(0).cellar))||!Bottle.normalize(b.rack).equals(Bottle.normalize(batches.get(0).rack))
                ||!Bottle.normalize(b.slot).equals(Bottle.normalize(batches.get(0).slot))))
                throw new IllegalArgumentException("Mehrere Jahrgänge benötigen dasselbe Grossfach.");
            total+=quantity;
        }
        if(total>1000) throw new IllegalArgumentException("Maximal 1000 Flaschen pro Erfassung.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            // Check physical positions, including legacy A01 spelling, inside the transaction.
            List<Bottle> stock=list();
            for(int j=0;j<batches.size();j++){
                RackLayout layout=assigned[j];Bottle incoming=batches.get(j);
                if(layout==null||incoming.consumed)continue;
                if(incoming.bottleMl!=null&&incoming.bottleMl<=750)for(int planned:positions[j])if(layout.reserved(planned)){
                    boolean unchanged=false;
                    for(Bottle existing:stock)if(existing.id==incoming.id&&layout.contains(existing)&&layout.index(existing.slot)==planned)unchanged=true;
                    if(!unchanged)throw new IllegalArgumentException("Dieser Platz ist für Grossflaschen reserviert.");
                }
                for(Bottle existing:stock)if(existing.id!=incoming.id&&layout.contains(existing)){
                    int pos=layout.index(existing.slot);
                    for(int planned:positions[j])if(pos==planned)
                        throw new IllegalArgumentException("Einzelplatz "+layout.slot(pos)+" ist bereits belegt.");
                }
            }
            long firstId=0;
            for(int j=0;j<batches.size();j++){
                Bottle b=batches.get(j);String first=b.slot;
                try{
                    for(int i=0;i<quantities.get(j);i++){
                        b.slot=assigned[j]!=null?assigned[j].slot(positions[j][i]):b.sharedSlot?first:Bottle.batchSlot(first,i);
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
    /** Apply confirmed spelling corrections only; preserve all other columns and reject stale selections atomically. */
    int correctWineTypes(List<Bottle> approved){
        if(approved.isEmpty())throw new IllegalArgumentException("Keine Korrekturen ausgewählt.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            HashSet<Long> ids=new HashSet<>();int count=0;
            for(Bottle b:approved){
                String replacement=Bottle.wineTypeSuggestion(b.wineType);
                if(b.id<=0||b.consumed||!ids.add(b.id)||replacement.isEmpty()||replacement.equals(b.wineType))
                    throw new IllegalArgumentException("Ungültiger Korrekturvorschlag.");
                ContentValues patch=new ContentValues();patch.put("wineType",replacement);
                if(db.update("bottles",patch,"id=? AND consumed=0 AND wineType=?",new String[]{Long.toString(b.id),b.wineType})!=1)
                    throw new IllegalStateException("Bestand geändert. Bitte Vorschläge neu öffnen.");
                count++;
            }
            db.setTransactionSuccessful();return count;
        }finally{db.endTransaction();}
    }
    /** Update only price and/or notes; all other fields and photos remain untouched. */
    void updateDetails(List<List<Bottle>> groups,List<Long> prices,List<String> notes) {
        if(groups.isEmpty()||groups.size()!=prices.size()||groups.size()!=notes.size())
            throw new IllegalArgumentException("Ungültige Bearbeitungsliste.");
        // Validate the complete batch before opening a transaction.
        HashSet<Long> ids=new HashSet<>();
        ArrayList<ContentValues> patches=new ArrayList<>();
        for(int i=0;i<groups.size();i++){
            List<Bottle> group=groups.get(i);
            if(group.isEmpty())throw new IllegalArgumentException("Leere Weinauswahl.");
            Long price=prices.get(i);
            if(price!=null&&(price<0||price>99999999999L))throw new IllegalArgumentException("Ungültiger Kaufpreis.");
            String note=Bottle.cleanNotes(notes.get(i));
            Bottle sample=group.get(0);
            ContentValues patch=new ContentValues();
            if(!java.util.Objects.equals(price,sample.priceCents))patch.put("priceCents",price);
            if(!java.util.Objects.equals(note,sample.notes))patch.put("notes",note);
            for(Bottle b:group){
                if(b.id<=0||!ids.add(b.id)||!sample.groupKey().equals(b.groupKey()))
                    throw new IllegalArgumentException("Ungültige oder doppelte Flaschenauswahl.");
            }
            patches.add(patch);
        }
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(int i=0;i<groups.size();i++){
                ContentValues patch=patches.get(i);
                if(patch.size()==0)continue;
                for(Bottle b:groups.get(i)){
                    if(db.update("bottles",patch,"id=?",new String[]{Long.toString(b.id)})!=1)
                        throw new IllegalStateException("Flasche nicht mehr gefunden. Keine Änderungen gespeichert.");
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }

    void updateMarket(List<Bottle> group,Bottle valuation) {
        updateMarkets(java.util.Collections.singletonList(group),java.util.Collections.singletonList(valuation));
    }
    void updateMarkets(List<List<Bottle>> groups,List<Bottle> valuations) {
        if(groups.size()!=valuations.size())throw new IllegalArgumentException("Ungültige Preisliste.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(int i=0;i<groups.size();i++){
                Bottle valuation=valuations.get(i);valuation.validate();
                ContentValues v=new ContentValues();v.put("bottleMl",valuation.bottleMl);v.put("marketLowCents",valuation.marketLowCents);
                v.put("marketValueCents",valuation.marketValueCents);v.put("marketSource",valuation.marketSource);v.put("marketAsOf",valuation.marketAsOf);
                for(Bottle b:groups.get(i)){
                    if(db.update("bottles",v,"id=?",new String[]{Long.toString(b.id)})!=1)
                        throw new IllegalStateException("Flasche nicht gefunden; keine Marktpreise gespeichert.");
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void updateDrinkingWindow(List<Bottle> group,Bottle value) {
        value.validate();ContentValues v=new ContentValues();v.put("drinkFrom",value.drinkFrom);v.put("drinkUntil",value.drinkUntil);
        v.putNull("peakFrom");v.putNull("peakUntil");v.put("drinkWindowEvidence","");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{for(Bottle b:group)if(db.update("bottles",v,"id=? AND consumed=0",new String[]{Long.toString(b.id)})!=1)
            throw new IllegalStateException("Flasche nicht mehr im Bestand.");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    /** Apply confirmed proposals atomically, without replacing existing drinking windows or physical stock. */
    void updateResearch(List<List<Bottle>> groups,List<Bottle> results) throws Exception {
        if(groups.isEmpty()||groups.size()!=results.size())throw new IllegalArgumentException("Ungültige Recherche.");
        SQLiteDatabase sql=getWritableDatabase();sql.beginTransaction();
        try{
            java.util.Map<Long,Bottle> current=new java.util.HashMap<>();for(Bottle b:list())current.put(b.id,b);
            HashSet<Long> seen=new HashSet<>();
            for(int i=0;i<groups.size();i++){
                Bottle v=results.get(i);v.validate();
                for(Bottle old:groups.get(i)){
                    Bottle b=current.get(old.id);
                    if(b==null||b.consumed||!seen.add(old.id)||!ResearchKey.id(old).equals(ResearchKey.id(b))
                            ||!ResearchKey.id(v).equals(ResearchKey.id(b))||!Bottle.matchesValue(old.cellar,b.cellar))
                        throw new IllegalStateException("Bestand hat sich geändert. Recherche nicht gespeichert.");
                    ContentValues patch=new ContentValues();
                    // Never discard a previous market estimate when the research found only one offer.
                    if(v.marketValueCents!=null||(v.marketLowCents!=null&&b.marketValueCents==null)){
                        patch.put("marketLowCents",v.marketLowCents);patch.put("marketValueCents",v.marketValueCents);
                        patch.put("marketSource",v.marketSource);patch.put("marketAsOf",v.marketAsOf);
                    }
                    if(!"[]".equals(v.criticReviews))patch.put("criticReviews",CriticReviews.merge(b.criticReviews,v.criticReviews));
                    if(v.drinkFrom!=null&&!v.drinkWindowEvidence.isEmpty()&&b.drinkFrom==null&&b.drinkUntil==null){
                        patch.put("drinkFrom",v.drinkFrom);patch.put("drinkUntil",v.drinkUntil);
                        patch.put("drinkWindowEvidence",v.drinkWindowEvidence);
                    }
                    if(patch.size()>0&&sql.update("bottles",patch,"id=? AND consumed=0",new String[]{Long.toString(b.id)})!=1)
                        throw new IllegalStateException("Flasche nicht gefunden. Recherche nicht gespeichert.");
                }
            }
            sql.setTransactionSuccessful();
        }finally{sql.endTransaction();}
    }
    private static ContentValues rackValues(RackLayout r){
        ContentValues v=new ContentValues();v.put("cellar",r.cellar);v.put("rack",r.rack);
        v.put("cellarKey",Bottle.normalize(r.cellar));v.put("rackKey",Bottle.normalize(r.rack));
        v.put("rows",r.rows);v.put("cols",r.cols);v.put("prefix",r.prefix);v.put("coordinate",r.mode);v.put("geometry",r.geometry());return v;
    }
    void saveRacks(List<RackLayout> racks){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(RackLayout r:racks)if(db.insertWithOnConflict("rack_layouts",null,rackValues(r),SQLiteDatabase.CONFLICT_REPLACE)<0)
                throw new IllegalStateException("Regal konnte nicht gespeichert werden.");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    List<RackLayout> racks(){
        ArrayList<RackLayout> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("rack_layouts",null,null,null,null,null,"cellar COLLATE NOCASE,rack COLLATE NOCASE")){
            while(c.moveToNext())result.add(new RackLayout(string(c,"cellar"),string(c,"rack"),integer(c,"rows"),integer(c,"cols"),string(c,"prefix"),integer(c,"coordinate"),string(c,"geometry")));
        }return result;
    }
    /** Geometry-only update, with optimistic revision and active stock checks. Never writes bottles. */
    void saveEditedRack(RackLayout original,RackLayout edited){
        SQLiteDatabase sql=getWritableDatabase();sql.beginTransaction();
        try{
            RackLayout current=null;
            for(RackLayout r:racks())if(Bottle.matchesValue(r.cellar,original.cellar)&&Bottle.matchesValue(r.rack,original.rack)){current=r;break;}
            if(!original.sameLayout(current))throw new IllegalStateException("Regal hat sich geändert. Bitte Editor neu öffnen.");
            edited.requirePreserves(original);
            validateRackStock(edited,list());
            if(sql.update("rack_layouts",rackValues(edited),"cellarKey=? AND rackKey=?",new String[]{Bottle.normalize(original.cellar),Bottle.normalize(original.rack)})!=1)
                throw new IllegalStateException("Regal nicht gespeichert.");
            sql.setTransactionSuccessful();
        }finally{sql.endTransaction();}
    }
    private static void validateRackStock(RackLayout layout,List<Bottle> stock){
        HashSet<Integer> positions=new HashSet<>();
        for(Bottle b:stock)if(layout.contains(b)){
            int pos=layout.index(b.slot);
            if(b.sharedSlot||pos<0||!positions.add(pos))
                throw new IllegalArgumentException("Bestehenden Lagerplatz prüfen: "+b.slot+". Keine Regaländerung gespeichert.");
        }
    }
    private static ContentValues physicalValues(PhysicalRack view){
        ContentValues values=new ContentValues();values.put("name",view.name);values.put("nameKey",Bottle.normalize(view.name));
        values.put("rows",view.rows);values.put("cols",view.cols);values.put("mode",view.mode);values.put("firstNumber",view.first);
        JSONArray links=new JSONArray();
        try{for(PhysicalRack.Link link:view.links)links.put(new JSONObject().put("cellar",link.cellar).put("rack",link.rack));}
        catch(Exception e){throw new IllegalArgumentException("Ungültige Lagerbereiche.",e);}
        values.put("links",links.toString());return values;
    }
    private static PhysicalRack physicalFromValues(String name,int rows,int cols,int mode,int first,String json){
        try{
            JSONArray entries=new JSONArray(json);List<PhysicalRack.Link> links=new ArrayList<>();
            if(entries.length()>30)throw new IllegalArgumentException("Zu viele Lagerbereiche.");
            for(int i=0;i<entries.length();i++){JSONObject l=entries.getJSONObject(i);links.add(new PhysicalRack.Link(l.getString("cellar"),l.getString("rack")));}
            return new PhysicalRack(name,rows,cols,mode,first,links);
        }catch(Exception e){throw new IllegalArgumentException("Ungültige gemeinsame Regalansicht.",e);}
    }
    List<PhysicalRack> physicalRacks(){
        List<PhysicalRack> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("physical_rack_views",null,null,null,null,null,"name COLLATE NOCASE")){
            while(c.moveToNext())result.add(physicalFromValues(string(c,"name"),integer(c,"rows"),integer(c,"cols"),integer(c,"mode"),integer(c,"firstNumber"),string(c,"links")));
        }return result;
    }
    void savePhysicalRack(PhysicalRack view,String originalName){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            String key=Bottle.normalize(view.name),old=Bottle.normalize(originalName);
            for(PhysicalRack existing:physicalRacks())if(!Bottle.normalize(existing.name).equals(old)&&Bottle.normalize(existing.name).equals(key))
                throw new IllegalArgumentException("Ein gemeinsames Gestell mit diesem Namen existiert bereits.");
            if(!old.isEmpty()&&!old.equals(key))db.delete("physical_rack_views","nameKey=?",new String[]{old});
            if(db.insertWithOnConflict("physical_rack_views",null,physicalValues(view),SQLiteDatabase.CONFLICT_REPLACE)<0)
                throw new IllegalStateException("Gestell konnte nicht gespeichert werden.");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void deletePhysicalRack(String name){getWritableDatabase().delete("physical_rack_views","nameKey=?",new String[]{Bottle.normalize(name)});}
    /** Move only location columns, preserving photo and all wine metadata. */
    void moveBottle(long id,String cellar,String rack,String slot,boolean shared){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            StorageAreas.Destination target=StorageAreas.destination(id,cellar,rack,slot,shared,racks(),list());
            ContentValues patch=new ContentValues();
            patch.put("cellar",target.cellar);patch.put("cellarKey",Bottle.normalize(target.cellar));
            patch.put("rack",target.rack);patch.put("rackKey",Bottle.normalize(target.rack));
            patch.put("slot",target.slot);patch.put("slotKey",Bottle.normalize(target.slot));
            patch.put("sharedSlot",target.shared?1:0);
            if(db.update("bottles",patch,"id=? AND consumed=0",new String[]{Long.toString(id)})!=1)
                throw new IllegalStateException("Flasche nicht mehr im Bestand.");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    /** Move every active bottle of the source compartment in one transaction, retaining IDs, photos and wine data. */
    int moveBin(StorageAreas.BinMove approved){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            StorageAreas.Destination target=approved.target;
            StorageAreas.BinMove current=StorageAreas.planBinMove(approved.sourceCellar,approved.sourceRack,approved.sourceSlot,
                target.cellar,target.rack,target.slot,racks(),list());
            StorageAreas.requireSameBinMove(approved,current);
            ContentValues patch=new ContentValues();
            patch.put("cellar",target.cellar);patch.put("cellarKey",Bottle.normalize(target.cellar));
            patch.put("rack",target.rack);patch.put("rackKey",Bottle.normalize(target.rack));
            patch.put("slot",target.slot);patch.put("slotKey",Bottle.normalize(target.slot));
            int moved=db.update("bottles",patch,"consumed=0 AND sharedSlot=1 AND cellarKey=? AND rackKey=? AND slotKey=?",
                new String[]{Bottle.normalize(approved.sourceCellar),Bottle.normalize(approved.sourceRack),Bottle.normalize(approved.sourceSlot)});
            if(moved!=approved.sourceIds.size())
                throw new IllegalStateException("Fachinhalt hat sich geändert. Keine Flasche verschoben.");
            db.setTransactionSuccessful();return moved;
        }finally{db.endTransaction();}
    }
    /** Reassign selected existing bottles without creating any new records. */
    int moveSelected(StorageAreas.SelectedMove approved){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            StorageAreas.Destination target=approved.target;
            StorageAreas.SelectedMove current=StorageAreas.planSelectedMove(approved.sources,target.cellar,target.rack,target.slot,target.shared,racks(),list());
            if(!current.targetIds.equals(approved.targetIds))
                throw new IllegalArgumentException("Zielfach hat sich geändert. Bitte Auswahl erneut prüfen.");
            ContentValues patch=new ContentValues();
            patch.put("cellar",target.cellar);patch.put("cellarKey",Bottle.normalize(target.cellar));
            patch.put("rack",target.rack);patch.put("rackKey",Bottle.normalize(target.rack));
            patch.put("slot",target.slot);patch.put("slotKey",Bottle.normalize(target.slot));
            patch.put("sharedSlot",target.shared?1:0);
            for(Bottle b:current.sources)
                if(db.update("bottles",patch,"id=? AND consumed=0",new String[]{Long.toString(b.id)})!=1)
                    throw new IllegalStateException("Bestand hat sich geändert. Keine Flasche verschoben.");
            db.setTransactionSuccessful();return current.sources.size();
        }finally{db.endTransaction();}
    }
    /** An explicit quantity is archived atomically; stale or duplicate IDs roll back all updates. */
    void consumeMany(List<Bottle> group){consumeMany(group,"",java.time.LocalDate.now().toString(),"",null);}
    void consumeMany(List<Bottle> group,String reason,String date,String note,Integer rating){
        if(group.isEmpty())throw new IllegalArgumentException("Keine Flaschen ausgewählt.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            HashSet<Long> ids=new HashSet<>();
            ContentValues patch=new ContentValues();patch.put("consumed",1);
            patch.put("removedReason",Bottle.removalReason(reason));patch.put("removedOn",Bottle.removalDate(date));patch.put("removedNote",Bottle.cleanNotes(note));
            if(rating!=null&&(rating<1||rating>5))throw new IllegalArgumentException("Bewertung muss 1–5 sein.");patch.put("removedRating",rating);
            for(Bottle b:group){
                if(b.id<=0||!ids.add(b.id)||db.update("bottles",patch,"id=? AND consumed=0",new String[]{Long.toString(b.id)})!=1)
                    throw new IllegalStateException("Bestand hat sich geändert. Keine Flasche entnommen.");
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    /** Restore only the original archived records; SQLite location constraints roll back conflicts. */
    void restoreConsumed(List<Bottle> group){
        if(group.isEmpty())return;
        SQLiteDatabase database=getWritableDatabase();database.beginTransaction();
        try{
            HashSet<Long> ids=new HashSet<>();
            ContentValues patch=new ContentValues();patch.put("consumed",0);
            patch.put("removedReason","");patch.put("removedOn","");patch.put("removedNote","");patch.putNull("removedRating");
            for(Bottle b:group){
                if(b.id<=0||!ids.add(b.id)||database.update("bottles",patch,"id=? AND consumed=1",new String[]{Long.toString(b.id)})!=1)
                    throw new IllegalStateException("Archiv hat sich geändert. Keine Flasche wiederhergestellt.");
            }
            database.setTransactionSuccessful();
        }finally{database.endTransaction();}
    }
    void consume(long id) {
        ContentValues v = new ContentValues(); v.put("consumed", 1);v.put("removedOn",java.time.LocalDate.now().toString());
        getWritableDatabase().update("bottles", v, "id=?", new String[]{Long.toString(id)});
    }
    void delete(long id) { getWritableDatabase().delete("bottles", "id=?", new String[]{Long.toString(id)}); }
    void deleteBottles(List<Bottle> group){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(Bottle b:group)if(db.delete("bottles","id=?",new String[]{Long.toString(b.id)})!=1)
                throw new IllegalStateException("Flasche nicht gefunden. Keine Einträge gelöscht.");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void deleteCellar(String cellar,int expected){
        String key=Bottle.normalize(cellar);
        if(key.isEmpty())throw new IllegalArgumentException("Kellername fehlt.");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            int removed=db.delete("bottles","cellarKey=?",new String[]{key});
            if(removed!=expected)throw new IllegalStateException("Bestand hat sich geändert. Bitte erneut prüfen.");
            db.delete("rack_layouts","cellarKey=?",new String[]{key});
            for(PhysicalRack view:physicalRacks()){
                List<PhysicalRack.Link> retained=new ArrayList<>();
                for(PhysicalRack.Link link:view.links)if(!Bottle.matchesValue(link.cellar,cellar))retained.add(link);
                if(retained.size()==view.links.size())continue;
                if(retained.isEmpty())db.delete("physical_rack_views","nameKey=?",new String[]{Bottle.normalize(view.name)});
                else db.insertWithOnConflict("physical_rack_views",null,physicalValues(new PhysicalRack(view.name,view.rows,view.cols,view.mode,view.first,retained)),SQLiteDatabase.CONFLICT_REPLACE);
            }

            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void photo(long id, byte[] data) {
        ContentValues v = new ContentValues(); v.put("photo", data);
        getWritableDatabase().update("bottles", v, "id=?", new String[]{Long.toString(id)});
    }
    HashSet<Long> photoIds(){
        HashSet<Long> result=new HashSet<>();
        try(Cursor c=getReadableDatabase().query("bottles",new String[]{"id"},"photo IS NOT NULL AND length(photo)>0",null,null,null,null)){
            while(c.moveToNext())result.add(c.getLong(0));
        }
        return result;
    }
    /** Copy only exact matching label photos to still-empty records. Existing pictures are never overwritten. */
    int copyMissingPhotos(java.util.Map<Long,Long> pairs){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            java.util.Map<Long,Bottle> stock=new java.util.HashMap<>();for(Bottle b:list())stock.put(b.id,b);
            int count=0;
            for(java.util.Map.Entry<Long,Long> pair:pairs.entrySet()){
                Bottle target=stock.get(pair.getKey()),source=stock.get(pair.getValue());
                if(target==null||source==null||target.consumed||target.id==source.id||!Bottle.sameLabelVintage(target,source))continue;
                byte[] picture=photo(source.id);if(picture==null||picture.length==0)continue;
                ContentValues v=new ContentValues();v.put("photo",picture);
                count+=db.update("bottles",v,"id=? AND consumed=0 AND (photo IS NULL OR length(photo)=0)",new String[]{Long.toString(target.id)});
            }
            db.setTransactionSuccessful();return count;
        }finally{db.endTransaction();}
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
        b.vintage=integer(c,"vintage"); b.cellar=string(c,"cellar"); b.rack=string(c,"rack"); b.slot=string(c,"slot");
        b.drinkFrom=integer(c,"drinkFrom"); b.drinkUntil=integer(c,"drinkUntil");b.drinkWindowEvidence=string(c,"drinkWindowEvidence");
        b.peakFrom=integer(c,"peakFrom"); b.peakUntil=integer(c,"peakUntil");
        int p=col(c,"priceCents"); b.priceCents=c.isNull(p)?null:c.getLong(p);
        b.bottleMl=integer(c,"bottleMl");
        p=col(c,"marketLowCents");b.marketLowCents=c.isNull(p)?null:c.getLong(p);
        p=col(c,"marketValueCents");b.marketValueCents=c.isNull(p)?null:c.getLong(p);
        b.marketSource=string(c,"marketSource");b.marketAsOf=string(c,"marketAsOf");
        b.criticReviews=string(c,"criticReviews");b.wineSource=string(c,"wineSource");
        b.purchaseSource=string(c,"purchaseSource");b.removedReason=string(c,"removedReason");b.removedOn=string(c,"removedOn");b.removedNote=string(c,"removedNote");b.removedRating=integer(c,"removedRating");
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
    // Version 12 includes drinking-window provenance; previous formats remain readable.
    int exportBackup(Writer out) throws Exception {
        int records=0;
        out.write("{\"format\":\"kellerklar-local\",\"version\":12,\"bottles\":[");
        boolean first=true;
        for(Bottle b:list()) {
            ContentValues v=values(b); JSONObject row=new JSONObject();
            for(String f:FIELDS) row.put(f,v.get(f)==null?JSONObject.NULL:v.get(f));
            byte[] p=photo(b.id); if(p!=null) row.put("photo",Base64.encodeToString(p,Base64.NO_WRAP));
            if(!first) out.write(",");
            out.write(row.toString()); first=false; records++;
        }
        out.write("],\"racks\":[");
        first=true;for(RackLayout r:racks()){
            JSONObject row=new JSONObject();ContentValues v=rackValues(r);
            for(String k:new String[]{"cellar","rack","rows","cols","prefix","coordinate","geometry"})row.put(k,v.get(k));
            if(!first)out.write(",");out.write(row.toString());first=false;
        }
        out.write("],\"physicalRacks\":[");
        first=true;for(PhysicalRack r:physicalRacks()){
            JSONObject row=new JSONObject();ContentValues v=physicalValues(r);
            for(String k:new String[]{"name","rows","cols","mode","firstNumber","links"})row.put(k,v.get(k));
            if(!first)out.write(",");out.write(row.toString());first=false;
        }
        out.write("]}");
        return records;
    }
    private static String csv(String value) {
        String s=value==null?"":value;
        if(!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0))>=0) s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    int exportCsv(Writer out) throws Exception {
        int records=0;
        out.write("\ufeffProduzent;Wein;Jahrgang;Land;Region;Rebsorten;Weintyp;Keller;Regal;Platz;Platztyp;Status;Preis CHF;Flaschengrösse ml;Günstigster Angebotspreis CHF;Geschätzter Marktwert CHF;Preisquelle;Preisdatum;Trinkfenster von;Trinkfenster bis;Persönliches Fenster von;Persönliches Fenster bis;Notizen;Kritikerbewertungen;Weindatenquelle;Kaufquelle;Entnahmegrund;Entnahmedatum;Entnahmenotiz;Bewertung 1-5;Trinkfenster-Quelle\r\n");
        for(Bottle b:list()) {
            String[] fields={b.producer,b.name,b.vintage==null?"":b.vintage.toString(),b.country,b.region,b.grapes,b.wineType,b.cellar,b.rack,b.slot,b.sharedSlot?"Grossfach":"Einzelplatz",b.consumed?"Getrunken":"Bestand",Bottle.price(b.priceCents),b.bottleMl==null?"":b.bottleMl.toString(),Bottle.price(b.marketLowCents),Bottle.price(b.marketValueCents),b.marketSource,b.marketAsOf,
                b.drinkFrom==null?"":b.drinkFrom.toString(),b.drinkUntil==null?"":b.drinkUntil.toString(),b.peakFrom==null?"":b.peakFrom.toString(),b.peakUntil==null?"":b.peakUntil.toString(),b.notes,CriticReviews.display(b.criticReviews,true),b.wineSource,b.purchaseSource,b.removedReason,b.removedOn,b.removedNote,b.removedRating==null?"":b.removedRating.toString(),b.drinkWindowEvidence};
            for(int i=0;i<fields.length;i++){if(i!=0)out.write(";");out.write(csv(fields[i]));} out.write("\r\n"); records++;
        }
        return records;
    }
    private static Integer optYear(JSONObject o,String k) throws Exception {
        if(o.isNull(k)) return null;
        return Bottle.year(o.get(k).toString());
    }
    private static Long optCents(JSONObject o,String k) throws Exception {
        if(o.isNull(k))return null;
        String v=o.get(k).toString();
        if(!v.matches("[0-9]{1,11}"))throw new IllegalArgumentException("Ungültiger Preis im Backup.");
        return Long.parseLong(v);
    }
    private static Bottle fromJson(JSONObject o) throws Exception {
        Bottle b=new Bottle();
        b.name=o.getString("name"); b.producer=o.getString("producer"); b.vintage=optYear(o,"vintage");
        b.country=o.optString("country",""); b.region=o.optString("region",""); b.grapes=o.optString("grapes",""); b.wineType=o.optString("wineType","");
        b.cellar=o.optString("cellar",Bottle.DEFAULT_CELLAR);b.rack=o.getString("rack"); b.slot=o.getString("slot");
        b.drinkFrom=optYear(o,"drinkFrom"); b.drinkUntil=optYear(o,"drinkUntil");b.drinkWindowEvidence=o.optString("drinkWindowEvidence","");
        b.peakFrom=optYear(o,"peakFrom"); b.peakUntil=optYear(o,"peakUntil");
        if(!o.isNull("priceCents")) {
            String p=o.get("priceCents").toString();
            if(!p.matches("[0-9]{1,11}")) throw new IllegalArgumentException("Ungültiger Preis im Backup.");
            b.priceCents=Long.parseLong(p);
        }
        b.notes=o.getString("notes");b.criticReviews=CriticReviews.clean(o.optString("criticReviews","[]"));b.wineSource=o.optString("wineSource","");
        String state=o.get("consumed").toString();
        if(!state.equals("0")&&!state.equals("1")) throw new IllegalArgumentException("Ungültiger Flaschenstatus.");
        b.consumed=state.equals("1");
        b.purchaseSource=o.optString("purchaseSource","");b.removedReason=o.optString("removedReason","");
        b.removedOn=o.optString("removedOn","");b.removedNote=o.optString("removedNote","");
        b.removedRating=o.isNull("removedRating")?null:Bottle.removalRating(o.get("removedRating").toString());
        String shared=o.optString("sharedSlot","0");
        if(!shared.equals("0")&&!shared.equals("1"))throw new IllegalArgumentException("Ungültiger Platztyp.");
        b.sharedSlot=shared.equals("1");
        b.bottleMl=o.isNull("bottleMl")?null:Bottle.volume(o.get("bottleMl").toString());
        b.marketLowCents=optCents(o,"marketLowCents");b.marketValueCents=optCents(o,"marketValueCents");
        b.marketSource=o.optString("marketSource","");b.marketAsOf=o.optString("marketAsOf","");
        b.validate();return b;
    }
    // All-or-nothing replacement. Read one row at a time; validate even if
    // the format/version keys appear after the array in an older backup.
    int restoreBackup(Reader source) throws Exception {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try (JsonReader data=new JsonReader(source)) {
            db.delete("bottles",null,null);db.delete("rack_layouts",null,null);db.delete("physical_rack_views",null,null);
            String format=null; int version=-1,count=0; boolean rowsSeen=false, missingExtra=false, missingShared=false, missingMarket=false, missingCellar=false, missingCritics=false, missingSource=false, missingIntake=false, racksSeen=false, physicalSeen=false, missingGeometry=false,missingWindowEvidence=false;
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
                        for(String f:MARKET_FIELDS)if(!row.has(f))missingMarket=true;
                        if(row.isNull("marketSource")||row.isNull("marketAsOf"))missingMarket=true;
                        if(!row.has("cellar")||row.isNull("cellar"))missingCellar=true;
                        if(!row.has("criticReviews")||row.isNull("criticReviews"))missingCritics=true;
                        if(!row.has("wineSource")||row.isNull("wineSource"))missingSource=true;
                        if(!row.has("drinkWindowEvidence")||row.isNull("drinkWindowEvidence"))missingWindowEvidence=true;
                        for(String field:new String[]{"purchaseSource","removedReason","removedOn","removedNote"})if(!row.has(field)||row.isNull(field))missingIntake=true;
                        if(!row.has("removedRating"))missingIntake=true;
                        ContentValues v=values(fromJson(row));
                        if(!row.isNull("photo")){
                            String encoded=row.getString("photo");
                            if(encoded.length()>Bottle.MAX_PHOTO_BASE64) throw new IllegalArgumentException("Ungültiges Foto im Backup.");
                            byte[] p=Base64.decode(encoded,Base64.DEFAULT);
                            if(p.length>Bottle.MAX_PHOTO_BYTES||p.length<1) throw new IllegalArgumentException("Ungültiges Foto im Backup.");
                            BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
                            BitmapFactory.decodeByteArray(p,0,p.length,bounds);
                            if(!Bottle.validPhotoBounds(p.length,bounds.outWidth,bounds.outHeight))
                                throw new IllegalArgumentException("Ungültige Fotoabmessungen im Backup.");
                            v.put("photo",p);
                        }
                        db.insertOrThrow("bottles",null,v); count++;
                    }
                    data.endArray(); break;
                case "racks":
                    racksSeen=true;data.beginArray();
                    while(data.hasNext()){
                        JSONObject row=new JSONObject();data.beginObject();
                        while(data.hasNext()){
                            String k=data.nextName();if(row.has(k))throw new IllegalArgumentException("Doppeltes Regalfeld.");
                            row.put(k,data.nextString());
                        }data.endObject();
                        String mode=row.getString("coordinate");if(!mode.equals("0")&&!mode.equals("1")&&!mode.equals("2"))throw new IllegalArgumentException("Ungültige Regalnummerierung.");
                        missingGeometry|=!row.has("geometry");
                        RackLayout r=new RackLayout(row.getString("cellar"),row.getString("rack"),row.getInt("rows"),row.getInt("cols"),row.getString("prefix"),Integer.parseInt(mode),row.optString("geometry",""));
                        db.insertOrThrow("rack_layouts",null,rackValues(r));
                    }data.endArray();break;
                case "physicalRacks":
                    physicalSeen=true;data.beginArray();
                    while(data.hasNext()){
                        JSONObject row=new JSONObject();data.beginObject();
                        while(data.hasNext()){
                            String k=data.nextName();if(row.has(k))throw new IllegalArgumentException("Doppeltes Gestellfeld.");
                            row.put(k,data.nextString());
                        }data.endObject();
                        PhysicalRack view=physicalFromValues(row.getString("name"),row.getInt("rows"),row.getInt("cols"),row.getInt("mode"),row.getInt("firstNumber"),row.getString("links"));
                        db.insertOrThrow("physical_rack_views",null,physicalValues(view));
                    }data.endArray();break;
                default: data.skipValue();
                }
            }
            data.endObject();
            if(data.peek()!=JsonToken.END_DOCUMENT||!rowsSeen||!"kellerklar-local".equals(format)||(version<1||version>12)||(version>=2&&missingExtra)||(version>=3&&missingShared)||(version>=4&&missingMarket)||(version>=5&&missingCellar)||(version>=6&&(missingCritics||!racksSeen))||(version>=7&&missingSource)||(version>=9&&!physicalSeen)||(version>=10&&missingIntake)||(version>=11&&(!racksSeen||missingGeometry))||(version>=12&&missingWindowEvidence))
                throw new IllegalArgumentException("Kein unterstütztes oder vollständiges Kellerklar-Backup.");
            List<Bottle> restored=list();
            for(RackLayout layout:racks())if(layout.custom)validateRackStock(layout,restored);
            db.setTransactionSuccessful(); return count;
        } finally {db.endTransaction();}
    }
}


