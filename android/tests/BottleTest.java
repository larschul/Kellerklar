// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
public final class BottleTest {
    private static int checks;
    private static void check(boolean ok) { checks++; if(!ok) throw new AssertionError("Check "+checks); }
    private static void invalid(Runnable run) {
        try {run.run();}catch(IllegalArgumentException expected){checks++;return;}
        throw new AssertionError("Expected rejection");
    }
    public static void main(String[] args) {
        check(Bottle.autofillTitle("CHÂTEAU MOUTON ROTHSCHILD").equals("Château Mouton Rothschild"));
        check(Bottle.autofillTitle("RIESLING-SYLVANER, PINOT NOIR 2022").equals("Riesling-Sylvaner, Pinot Noir 2022"));
        check(Bottle.autofillTitle("d’Arenberg McLaren").equals("D’Arenberg McLaren"));
        check(Bottle.autofillTitle("").isEmpty());
        check(Bottle.WINE_TYPES.length==6);
        check(Bottle.wineTypeSuggestion("White Wine").equals("Weisswein"));
        check(Bottle.wineTypeSuggestion("Süßwein").equals("Süsswein"));
        check(Bottle.wineTypeSuggestion("Port Wine").equals("Portwein"));
        check(Bottle.wineTypeSuggestion("fortified").isEmpty());
        check(Bottle.wineTypeSuggestion("Orange Wine").isEmpty());
        check(Bottle.wineTypeSuggestion("Rotwei").equals("Rotwein"));
        check(Bottle.wineTypeSuggestion("Weisswwein").equals("Weisswein"));
        check(Bottle.wineTypeSuggestion("Secco").isEmpty());
        check(Bottle.matchesWineType("Rotwei","Rotwein"));
        check(Bottle.matchesWineType("Rotwein","Rotwei"));
        check(!Bottle.matchesWineType("Rosé","Rotwein"));
        check(!Bottle.matchesWineType("Secco","Schaumwein"));
        check(Bottle.validPhotoBounds(499937,1500,2000));
        check(Bottle.validPhotoBounds(500000,2000,1500));
        check(!Bottle.validPhotoBounds(500001,1500,2000));
        check(!Bottle.validPhotoBounds(100,2001,1500));
        check(!Bottle.validPhotoBounds(100,0,2000));
        check(Bottle.MAX_PHOTO_BASE64==666668);
        Bottle typo=new Bottle();typo.wineType="Rotwei";typo.cellar="A";
        Bottle fixed=new Bottle();fixed.wineType="Rotwein";fixed.cellar="A";
        Bottle archiveTypo=new Bottle();archiveTypo.wineType="Rotwei";archiveTypo.consumed=true;archiveTypo.cellar="A";
        Bottle unknownType=new Bottle();unknownType.wineType="Secco";unknownType.cellar="A";
        Bottle otherCellar=new Bottle();otherCellar.wineType="Weisswwein";otherCellar.cellar="B";
        java.util.List<Bottle> mix=java.util.Arrays.asList(typo,fixed,archiveTypo,unknownType,otherCellar);
        check(Bottle.wineTypeCorrections(mix,"A").get("Rotwei").size()==1);
        check(Bottle.wineTypeCorrections(mix,null).size()==2);
        check(typo.wineType.equals("Rotwei"));

        check(new LabelScan("Portwein 2020",2026).wineType.equals("Portwein"));
        check(Bottle.year("")==null);check(Bottle.year(" 2022 ")==2022);
        invalid(()->Bottle.year("22"));invalid(()->Bottle.year("2201"));invalid(()->Bottle.year("2022.0"));
        check(Bottle.cents("39,90")==3990);check(Bottle.cents("0")==0);check(Bottle.cents("")==null);
        invalid(()->Bottle.cents("-1"));invalid(()->Bottle.cents("1,999"));invalid(()->Bottle.cents("1e3"));
        check(Bottle.price(999L).equals("9.99"));
        check(Bottle.cleanNotes("  Test\nNotiz  ").equals("Test\nNotiz"));
        check(Bottle.cleanNotes("").isEmpty());invalid(()->Bottle.cleanNotes("x".repeat(10001)));
        check(Bottle.quantity("1")==1);check(Bottle.quantity("200")==200);
        invalid(()->Bottle.quantity("0"));invalid(()->Bottle.quantity("201"));invalid(()->Bottle.quantity("2.0"));
        check(Bottle.batchSlot("A-01",5).equals("A-06"));
        check(Bottle.batchSlot("A-99",1).equals("A-100"));
        check(Bottle.batchSlot("001",1).equals("002"));
        check(Bottle.batchSlot("",12).equals(""));
        check(Bottle.batchSlot("Z",0).equals("Z"));
        invalid(()->Bottle.batchSlot("Z",1));
        invalid(()->Bottle.batchSlot("A-1234567890",1));
        Bottle pending=Bottle.pendingLabel("Privatkeller","Wand","A-01");
        check(pending.isPendingLabel()&&pending.vintage==null&&pending.bottleMl==null&&pending.producer.isEmpty());
        check(pending.matchesSearch("Etikett offen A-01"));
        invalid(()->Bottle.pendingLabel("Privatkeller","Wand",""));
        RackLayout wallSerial=new RackLayout("Privatkeller","Wand",12,24,"",RackLayout.LETTER_ROW);
        Bottle occupiedNext=Bottle.pendingLabel("Privatkeller","Wand","A-02");
        check(wallSerial.serialNext(java.util.Arrays.asList(pending,occupiedNext),0)==2);
        check(wallSerial.index("A01")==0);
        Bottle stored=new Bottle();stored.id=71;stored.name="Cuvée";stored.cellar="Privatkeller";stored.rack="Kartons";stored.slot="Fach 2";stored.sharedSlot=true;
        Bottle stored2=stored.additionalVintage(2022);stored2.id=72;stored2.rack="kartons";stored2.slot="fach 2";
        Bottle archived=stored.additionalVintage(2019);archived.id=73;archived.consumed=true;
        Bottle other=stored.additionalVintage(2023);other.id=74;other.cellar="Jahrgangskeller";
        Bottle grid=stored.additionalVintage(2024);grid.id=75;grid.rack="Wand";grid.slot="A01";grid.sharedSlot=false;
        Bottle noPlace=new Bottle();noPlace.id=76;noPlace.name="Unsortiert";noPlace.cellar="Privatkeller";
        java.util.List<Bottle> sampleStock=java.util.Arrays.asList(stored,stored2,archived,other,grid,noPlace);
        java.util.List<RackLayout> sampleLayouts=java.util.Collections.singletonList(wallSerial);
        java.util.List<StorageAreas.Area> areas=StorageAreas.unconfigured(sampleStock,sampleLayouts,"Privatkeller");
        check(areas.size()==2&&areas.get(0).rack.isEmpty()&&areas.get(0).count==1&&areas.get(0).bins.isEmpty());
        check(areas.get(1).count==2&&areas.get(1).bins.size()==1&&areas.get(1).bins.get(0).count==2&&areas.get(1).bins.get(0).shared);
        check(StorageAreas.unconfigured(sampleStock,sampleLayouts,null).size()==3);
        check(StorageAreas.withdrawalQuantity(" 2 ",2)==2);
        invalid(()->StorageAreas.withdrawalQuantity("3",2));
        invalid(()->StorageAreas.withdrawalQuantity("0",2));
        invalid(()->StorageAreas.withdrawalQuantity("1.5",2));
        check(StorageAreas.destination(71,"Privatkeller","Wand","A02",false,sampleLayouts,sampleStock).slot.equals("A-02"));
        invalid(()->StorageAreas.destination(71,"Privatkeller","Wand","A-01",false,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.destination(71,"Privatkeller","Wand","A-02",true,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.destination(71,"Privatkeller","Kartons","Fach 2",false,sampleLayouts,sampleStock));
        check(StorageAreas.destination(75,"Privatkeller","Kartons","Fach 2",true,sampleLayouts,sampleStock).shared);
        check(StorageAreas.destination(75,"Privatkeller","","",false,sampleLayouts,sampleStock).rack.isEmpty());
        check(StorageAreas.destination(75,"Privatkeller","Wand","A-01",false,sampleLayouts,sampleStock).slot.equals("A-01"));
        check(stored.rack.equals("Kartons")&&grid.slot.equals("A01")); // preview must never change source

        // A shared physical gross rack is a projection only: no change to logical cellar or slot.
        java.util.List<PhysicalRack.Link> sharedLinks=java.util.Arrays.asList(
            new PhysicalRack.Link("Privatkeller","Kartons"),new PhysicalRack.Link("Jahrgangskeller","Kartons"));
        PhysicalRack gross=new PhysicalRack("Grossregal",2,3,PhysicalRack.ROW_MAJOR,1,sharedLinks);
        Bottle vintageBin=other.additionalVintage(2025);vintageBin.slot="05";vintageBin.id=81;
        Bottle outside=stored.additionalVintage(2024);outside.slot="Fach 9";outside.id=82;
        java.util.List<Bottle> grossStock=java.util.Arrays.asList(stored,stored2,archived,vintageBin,grid,noPlace,outside);
        PhysicalRack.Projection projection=gross.project(grossStock);
        check(projection.bottleCount==4&&projection.occupied==2&&projection.outsideCount==1&&projection.collisions==0);
        check(projection.cells.get(1).size()==1&&projection.cells.get(1).get(0).bottles.size()==2);
        check(projection.cells.get(4).get(0).link.cellar.equals("Jahrgangskeller")&&projection.cells.get(0).isEmpty());
        check(gross.suggestedSlot(sharedLinks.get(1),2,grossStock).equals("03"));
        check(gross.suggestedSlot(sharedLinks.get(0),3,grossStock).equals("Fach 4"));
        check(gross.includesCellar("jahrgangskeller")&&!gross.includesCellar("Sonstige"));
        vintageBin.slot="02";projection=gross.project(grossStock);
        check(projection.collisions==1&&projection.cells.get(1).size()==2&&projection.bottleCount==4);
        check(stored.cellar.equals("Privatkeller")&&stored.slot.equals("Fach 2")&&vintageBin.cellar.equals("Jahrgangskeller"));
        PhysicalRack columnRack=new PhysicalRack("Columns",2,3,PhysicalRack.COLUMN_MAJOR,10,sharedLinks);
        check(columnRack.index("Fach 11")==3&&columnRack.index("12")==1&&columnRack.label(3).equals("Fach 11"));
        PhysicalRack letterRack=new PhysicalRack("Letters",2,3,PhysicalRack.LETTER_ROW,1,sharedLinks);
        check(letterRack.index("B03")==5&&letterRack.label(4).equals("B-02")&&letterRack.index("A04")==-1);
        check(gross.index("Fach 0")==-1&&gross.index("Fach 7")==-1&&gross.index("unknown")==-1);
        invalid(()->new PhysicalRack("Too large",30,30,0,1,sharedLinks));
        invalid(()->new PhysicalRack("Duplicate",2,3,0,1,java.util.Arrays.asList(sharedLinks.get(0),sharedLinks.get(0))));

        // A compartment move includes different wine identities and vintages, but not its archive or neighbours.
        stored2.name="Other vintage and wine";
        StorageAreas.BinMove binMove=StorageAreas.planBinMove("privatkeller","kartons","FACH 2",
            "Jahrgangskeller","Kartons","Fach 2",sampleLayouts,sampleStock);
        check(binMove.sourceIds.equals(java.util.Arrays.asList(71L,72L)));
        check(binMove.targetIds.equals(java.util.Collections.singletonList(74L)));
        check(binMove.target.shared&&binMove.target.cellar.equals("Jahrgangskeller"));
        check(stored.cellar.equals("Privatkeller")&&stored2.cellar.equals("Privatkeller"));
        invalid(()->StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2","Privatkeller","kartons","fach 2",sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2","Privatkeller","Wand","A02",sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planBinMove("Privatkeller","Wand","A01","Jahrgangskeller","Kartons","Fach 2",sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planBinMove("Privatkeller","Kartons","Fach X","Jahrgangskeller","Kartons","Fach 2",sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2","Jahrgangskeller","Kartons","",sampleLayouts,sampleStock));
        StorageAreas.BinMove newBin=StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2",
            "Neuer Keller","Grossregal","Fach 3",sampleLayouts,sampleStock);
        check(newBin.targetIds.isEmpty()&&newBin.sourceIds.equals(binMove.sourceIds));
        StorageAreas.requireSameBinMove(binMove,binMove);
        stored2.consumed=true;
        StorageAreas.BinMove stale=StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2","Jahrgangskeller","Kartons","Fach 2",sampleLayouts,sampleStock);
        invalid(()->StorageAreas.requireSameBinMove(binMove,stale));stored2.consumed=false;
        other.consumed=true;
        StorageAreas.BinMove changedTarget=StorageAreas.planBinMove("Privatkeller","Kartons","Fach 2","Jahrgangskeller","Kartons","Fach 2",sampleLayouts,sampleStock);
        invalid(()->StorageAreas.requireSameBinMove(binMove,changedTarget));other.consumed=false;
        // Existing bottles from arbitrary source locations can be assigned without duplicating them.
        StorageAreas.SelectedMove selection=StorageAreas.planSelectedMove(java.util.Arrays.asList(noPlace,stored2),
            "Jahrgangskeller","Grossregal","Fach 4",true,sampleLayouts,sampleStock);
        check(selection.sources.size()==2&&selection.targetIds.isEmpty()&&selection.target.shared);
        check(noPlace.rack.isEmpty()&&stored2.rack.equals("kartons"));
        StorageAreas.SelectedMove addToBin=StorageAreas.planSelectedMove(java.util.Collections.singletonList(noPlace),
            "Jahrgangskeller","Kartons","Fach 2",true,sampleLayouts,sampleStock);
        check(addToBin.targetIds.equals(java.util.Collections.singletonList(74L)));
        StorageAreas.SelectedMove single=StorageAreas.planSelectedMove(java.util.Collections.singletonList(stored),
            "Privatkeller","Wand","A02",false,sampleLayouts,sampleStock);
        check(!single.target.shared&&single.target.slot.equals("A-02"));
        invalid(()->StorageAreas.planSelectedMove(java.util.Arrays.asList(stored,stored2),"Privatkeller","Wand","A02",false,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planSelectedMove(java.util.Arrays.asList(noPlace,noPlace),"Jahrgangskeller","Grossregal","Fach 4",true,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planSelectedMove(java.util.Collections.singletonList(archived),"Jahrgangskeller","Grossregal","Fach 4",true,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planSelectedMove(java.util.Collections.singletonList(stored),"Privatkeller","Wand","A01",false,sampleLayouts,sampleStock));
        invalid(()->StorageAreas.planSelectedMove(java.util.Collections.singletonList(stored),"Privatkeller","Kartons","Fach 2",true,sampleLayouts,sampleStock));
        stored.bottleMl=750;
        invalid(()->StorageAreas.planSelectedMove(java.util.Collections.singletonList(stored),"Privatkeller","Wand","L01",false,sampleLayouts,sampleStock));
        stored.bottleMl=null;
        Bottle unplacedTwin=noPlace.additionalVintage(noPlace.vintage);unplacedTwin.id=99;unplacedTwin.name=noPlace.name;unplacedTwin.rack="";unplacedTwin.slot="";
        check(StorageAreas.selectionGroupKey(unplacedTwin).equals(StorageAreas.selectionGroupKey(noPlace)));
        check(!StorageAreas.selectionGroupKey(grid).equals(StorageAreas.selectionGroupKey(noPlace)));
        Bottle legacy=Bottle.pendingLabel("Privatkeller","Wand","A01");
        check(wallSerial.occupied(java.util.Arrays.asList(legacy))[0]==legacy);
        java.util.HashSet<Integer> visited=new java.util.HashSet<>();
        for(int pos=wallSerial.firstFree(java.util.Collections.emptyList());pos>=0;pos=wallSerial.serialNext(java.util.Collections.emptyList(),pos)){
            check(visited.add(pos)&&pos/24<11);
        }
        check(visited.size()==264);
        check(wallSerial.serialNext(java.util.Collections.emptyList(),3)==24); // A04 -> B01
        check(wallSerial.serialNext(java.util.Collections.emptyList(),243)==4); // K04 -> A05
        check(wallSerial.serialNext(java.util.Collections.emptyList(),263)==-1); // K24 is the last normal slot
        check(wallSerial.serialNext(java.util.Collections.emptyList(),267)==268); // L04 -> L05
        check(wallSerial.firstFree(java.util.Arrays.asList(pending,occupiedNext))==2);
        java.util.ArrayList<Bottle> normalFull=new java.util.ArrayList<>();
        for(int i=0;i<264;i++)normalFull.add(Bottle.pendingLabel("Privatkeller","Wand",wallSerial.slot(i)));
        check(wallSerial.firstFree(normalFull)==-1);
        check(wallSerial.serialNext(normalFull,0)==-1);
        check(wallSerial.serialNext(java.util.Collections.emptyList(),240)==241);
        check(wallSerial.serialNext(java.util.Collections.emptyList(),287)==-1);
        check(DashboardStats.summarize(java.util.Collections.singletonList(pending),"Privatkeller","Wand",2026).wines==0);
        Bottle b=new Bottle();invalid(b::validate);b.name=" Pinot ";b.rack="A";invalid(b::validate);
        b.slot="1";b.validate();check(b.name.equals("Pinot"));check(Bottle.normalize("  A ").equals("a"));
        check(b.maturity(2026).equals("Trinkfenster offen"));
        b.drinkFrom=2024;invalid(b::validate);b.drinkUntil=2030;b.validate();
        check(b.maturity(2023).equals("Noch lagern"));check(b.maturity(2031).equals("Trinkfenster überschritten"));
        b.peakFrom=2026;b.peakUntil=2028;b.validate();check(b.maturity(2027).equals("Persönliches Trinkfenster"));
        check(b.maturity(2024).equals("Trinkbereit"));b.peakUntil=2031;invalid(b::validate);
        b.peakUntil=2028;
        b.country="  Frankreich ";b.region=" Burgund ";b.wineType="Rotwein";b.grapes="Pinot Noir";b.validate();
        check(b.country.equals("Frankreich")&&b.region.equals("Burgund"));
        check(b.matchesSearch("burgund pinot"));check(b.matchesSearch(" FRANKREICH Rotwein "));check(!b.matchesSearch("Bordeaux"));
        check(Bottle.matchesValue(b.country,"frankreich"));check(!Bottle.matchesValue(b.country,""));check(Bottle.matchesValue(b.country,null));
        check(b.matchesMaturity(1,2027));check(b.matchesMaturity(2,2027));check(b.matchesMaturity(1,2024));check(!b.matchesMaturity(2,2024));
        check(b.matchesMaturity(3,2023));check(b.matchesMaturity(4,2031));check(!b.matchesMaturity(1,2031));
        Bottle unknown=new Bottle();check(unknown.matchesMaturity(5,2026));check(!unknown.matchesMaturity(1,2026));
        b.consumed=true;check(b.maturity(2027).equals("Getrunken"));check(!b.matchesMaturity(1,2027));
        LabelScan scan=new LabelScan("Domaine Exemple\nBourgogne\n2021\nFrance",2026);
        check(scan.year.equals("2021"));check(scan.region.equals("Burgund"));check(scan.country.equals("Frankreich"));check(scan.lines.size()==4);
        scan=new LabelScan("Since 1950\n2022\nSwitzerland\nLuzern",2026);
        check(scan.year.equals("2022"));check(scan.country.equals("Schweiz"));check(scan.region.equals("Luzern"));
        scan=new LabelScan("2021\n2022\nFrance Italy",2026);
        check(scan.year.isEmpty()&&scan.country.isEmpty());
        scan=new LabelScan("francesca\n2077",2026);
        check(scan.year.isEmpty()&&scan.country.isEmpty());
        scan=new LabelScan("Domaine Exemple\nPinot Noir\n2021\n75 cl\nVin Rouge",2026);
        check(scan.bottleMl.equals("750"));check(scan.grapes.equals("Pinot Noir"));check(scan.wineType.equals("Rotwein"));
        Bottle known=new Bottle();known.name="Pinot Noir";known.producer="Domaine Exemple";known.vintage=2021;
        check(scan.localCandidates(java.util.Arrays.asList(known)).size()==1);
        check(new LabelScan("0,75 l\n150 cl",2026).bottleMl.isEmpty());
        invalid(()->Bottle.suggest(2026,2025,0));invalid(()->Bottle.suggest(2025,2026,3));
        for(int a=1900;a<=2200;a++) for(int z=a;z<=2200;z++) for(int p=0;p<3;p++) {
            int[] r=Bottle.suggest(a,z,p);
            check(a<=r[0]&&r[0]<=r[1]&&r[1]<=z);
            check(r[0]==a+(int)Math.floor((z-a)*p/3.0));
            check(r[1]==a+(int)Math.ceil((z-a)*(p+1)/3.0));
        }
        Bottle shared=new Bottle();
        shared.name="Cuvée";shared.producer="Domaine";shared.country="Schweiz";
        shared.rack=" R1 ";shared.slot=" Fach A ";shared.sharedSlot=true;shared.vintage=2018;
        shared.drinkFrom=2020;shared.drinkUntil=2030;shared.priceCents=2500L;shared.notes="2018 tasting";
        shared.validate();check(shared.storageSlot(19).equals("Fach A"));
        Bottle another=shared.additionalVintage(2020);another.validate();
        check(another.sharedSlot&&another.rack.equals("R1")&&another.slot.equals("Fach A")&&another.vintage==2020);
        check(another.priceCents==null&&another.drinkFrom==null&&another.notes.isEmpty());
        check(!shared.groupKey().equals(another.groupKey()));
        Bottle same=shared.additionalVintage(2018);same.drinkFrom=2020;same.drinkUntil=2030;same.priceCents=2500L;same.notes="2018 tasting";
        check(shared.groupKey().equals(same.groupKey()));
        same.slot="";invalid(same::validate);
        check(!shared.additionalVintage(2019).groupKey().equals(shared.groupKey()));
        check(Bottle.volume("750")==750);check(Bottle.volume("")==null);invalid(()->Bottle.volume("0"));invalid(()->Bottle.volume("75.0"));
        check(Bottle.marketDate("2026-12-22").equals("2026-12-22"));invalid(()->Bottle.marketDate("2026-02-30"));
        Bottle pricedBottle=new Bottle();pricedBottle.name="Château d'Armailhac";pricedBottle.marketValueCents=4500L;
        invalid(pricedBottle::validate);pricedBottle.bottleMl=750;invalid(pricedBottle::validate);
        pricedBottle.marketSource="Example";pricedBottle.marketAsOf="2026-12-22";pricedBottle.validate();
        Bottle newVintage=pricedBottle.additionalVintage(2018);check(newVintage.bottleMl==750&&newVintage.marketValueCents==null&&newVintage.marketSource.isEmpty());
        check(MarketSearch.identity("Château d'Armailhac","Château d'Armailhac").equals("Château d'Armailhac"));
        check(MarketSearch.identity("Barolo","Domaine").equals("Domaine Barolo"));
        check(MarketSearch.google("Barolo","Domaine",2018,750).contains("Domaine+Barolo+2018+750+ml"));
        check(MarketSearch.wineSearcher("Barolo","Domaine",2018,true).equals("https://www.wine-searcher.com/find/domaine+barolo/2018/ch/chf"));
        check(MarketSearch.wineSearcher("A/B","",2016,false).contains("a%2Fb/2016/europe/chf"));
        Bottle cellarA=new Bottle();cellarA.name="Wine";cellarA.producer="Domaine";cellarA.vintage=2016;cellarA.bottleMl=750;
        cellarA.rack="A";cellarA.slot="1";cellarA.sharedSlot=true;cellarA.cellar="Home";cellarA.validate();
        Bottle cellarB=cellarA.additionalVintage(2016);cellarB.cellar="Office";cellarB.validate();
        check(!cellarA.groupKey().equals(cellarB.groupKey()));check(ResearchKey.id(cellarA).equals(ResearchKey.id(cellarB)));
        cellarB.vintage=2018;check(!ResearchKey.id(cellarA).equals(ResearchKey.id(cellarB)));
        cellarB.vintage=2016;cellarB.bottleMl=1500;check(!ResearchKey.id(cellarA).equals(ResearchKey.id(cellarB)));
        check(cellarA.matchesSearch("home"));check(cellarA.additionalVintage(2020).cellar.equals("Home"));
        cellarB.cellar="";invalid(cellarB::validate);
        Bottle priority=new Bottle();priority.name="Test";check(priority.drinkingPriority(2026)==4);
        priority.drinkFrom=2020;priority.drinkUntil=2025;check(priority.drinkingPriority(2026)==0&&priority.matchesMaturity(7,2026));
        priority.drinkUntil=2026;check(priority.drinkingPriority(2026)==1&&priority.matchesMaturity(6,2026));
        priority.drinkUntil=2027;check(priority.drinkingPriority(2026)==1&&priority.matchesMaturity(7,2026));
        priority.drinkUntil=2028;check(priority.drinkingPriority(2026)==2&&!priority.matchesMaturity(7,2026));
        priority.drinkFrom=2027;priority.drinkUntil=2027;check(priority.drinkingPriority(2026)==3&&!priority.matchesMaturity(6,2026));
        priority.consumed=true;check(priority.drinkingPriority(2026)==5&&!priority.matchesMaturity(7,2026));
        check(!unknown.matchesMaturity(7,2026));
        RackLayout layout=new RackLayout("Home","A",3,4,"A-",false);
        check(layout.slot(0).equals("A-01")&&layout.slot(11).equals("A-12"));check(layout.index("a-03")==2);
        invalid(()->layout.slot(12));invalid(()->new RackLayout("Home","A",30,20,"",false));
        RackLayout coords=new RackLayout("Home","A",3,4,"A-",true);check(coords.slot(4).equals("A-02-01"));
        RackLayout wall=new RackLayout("Home","Einzelflaschen",12,24,"",RackLayout.LETTER_ROW);
        check(wall.slot(0).equals("A-01")&&wall.slot(23).equals("A-24")&&wall.slot(24).equals("B-01")&&wall.slot(287).equals("L-24"));
        check(java.util.Arrays.equals(wall.batchIndices("A-03",4),new int[]{2,3,24,25}));
        check(java.util.Arrays.equals(wall.batchIndices("K-04",2),new int[]{243,4}));
        invalid(()->wall.batchIndices("K-24",2));
        check(java.util.Arrays.equals(wall.batchIndices("L-04",2),new int[]{267,268}));
        invalid(()->wall.batchIndices("L-24",2));
        check(java.util.Arrays.equals(layout.batchIndices("A-04",2),new int[]{3,4}));
        check(wall.index("l-24")==287&&wall.index("A-25")==-1&&wall.index("M-01")==-1);
        check(wall.startIndex("A-24",2)==23);check(wall.slot(wall.startIndex("A-24",2)+1).equals("B-01"));
        invalid(()->wall.startIndex("L-24",2));invalid(()->new RackLayout("Home","Invalid",27,4,"",RackLayout.LETTER_ROW));
        // Negative labels are distinct from the permanent positive address, even at magnitude 10.
        RackLayout fourLeft=wall.addLeftNegative(0,11,4,false);
        check(fourLeft.cols==28&&fourLeft.columnLabel(0).equals("−4")&&fourLeft.columnLabel(3).equals("−1"));
        check(fourLeft.columnLabel(4).equals("01")&&fourLeft.columnLabel(27).equals("24"));
        check(fourLeft.slot(0).equals("A−4")&&fourLeft.displaySlot(4).equals("A01")&&fourLeft.index("A-24")==27);
        fourLeft.requirePreserves(wall);
        RackLayout negative=wall.addLeftNegative(0,11,2,false);
        check(negative.capacity==310&&negative.cols==26&&negative.rows==12);
        check(negative.slot(0).equals("A−2")&&negative.slot(1).equals("A−1"));
        check(negative.index("A-1")==1&&negative.index("A01")==2&&negative.index("A-01")==2);
        check(negative.displaySlot(2).equals("A01")&&negative.displaySlot(1).equals("A−1"));
        check(negative.columnLabel(0).equals("−2")&&negative.columnLabel(1).equals("−1")&&negative.columnLabel(2).equals("01"));
        check(negative.rowLabel(0).equals("A")&&negative.rowLabel(11).equals("L"));
        check(!negative.available(11*negative.cols)&&negative.reserved(negative.index("L-01")));
        negative.requirePreserves(wall);
        RackLayout negativeMore=negative.addLeftNegative(0,11,8,false);
        check(negativeMore.slot(0).equals("A−10")&&negativeMore.index("A(-10)")==0);
        check(negativeMore.index("A-10")!=negativeMore.index("A−10"));
        check(negativeMore.displaySlot(negativeMore.index("A-10")).equals("A10"));
        negativeMore.requirePreserves(negative);
        RackLayout signedRestore=new RackLayout(negativeMore.cellar,negativeMore.rack,negativeMore.rows,negativeMore.cols,negativeMore.prefix,negativeMore.mode,negativeMore.geometry());
        check(signedRestore.sameLayout(negativeMore)&&signedRestore.index("A-1")==negativeMore.index("A−1"));
        RackLayout topSigned=negative.addAbove(0,4,2,"O");
        check(topSigned.index("O1−1")>=0&&topSigned.index("O1-01")>=0&&topSigned.index("O2-02")>=0);
        check(topSigned.rowLabel(0).equals("O2")&&topSigned.columnLabel(2).equals("01"));
        check(topSigned.firstBaseRow()==2);
        topSigned.requirePreserves(negative);
        // Editable physical layout: a narrower new module, right continuation and irregular upper rows.
        RackLayout left=wall.addSide(true,11,2,"L-",true);
        check(left.capacity==310&&left.rows==12&&left.cols==26);
        check(!left.available(0)&&left.index("A01")==2&&left.index("L-A-01")==26);
        check(left.reserved(left.index("L-24"))&&left.reserved(left.index("L-K-02")));
        left.requirePreserves(wall);
        RackLayout right=left.addSide(false,11,2,"",true);
        check(right.capacity==332&&right.index("B-25")>=0&&right.index("L-26")>=0);
        check(right.reserved(right.index("L-26")));
        RackLayout upper=right.addAbove(2,4,6,"O");
        check(upper.capacity==356&&upper.rows==18&&upper.cols==28);
        check(upper.index("O1-01")>=0&&upper.index("O6-04")>=0);
        RackLayout extraUpper=upper.addAbove(2,4,2,"O");
        check(extraUpper.capacity==upper.capacity+8&&extraUpper.index("O7-01")>=0&&extraUpper.index("O8-04")>=0);
        extraUpper.requirePreserves(upper);
        check(!upper.available(0));
        RackLayout cut=upper.editNew(upper.index("O6-01"),"",false,true,wall)
                            .editNew(upper.index("O6-02"),"",false,true,wall);
        check(cut.capacity==354&&cut.index("O6-01")<0);
        RackLayout renamed=cut.editNew(cut.index("O6-03"),"O-Spezial",true,false,wall);
        check(renamed.reserved(renamed.index("O-Spezial"))&&renamed.index("O6-03")==-1);
        invalid(()->renamed.editNew(renamed.index("A-01"),"NEU",false,false,wall));
        invalid(()->renamed.editNew(renamed.index("O-Spezial"),"A01",true,false,wall));
        invalid(()->renamed.addAbove(0,4,2,"X")); // unequal upper edges
        invalid(()->renamed.addArea(6,2,1,1,"X-",false)); // overlapping occupied geometry
        RackLayout moved=renamed.moveArea(6,2,12,4,6,28);
        moved.requirePreserves(wall);
        check(moved.capacity==renamed.capacity&&moved.index("A01")!=renamed.index("A01"));
        check(moved.reserved(moved.index("L-01")));
        RackLayout restored=new RackLayout(moved.cellar,moved.rack,moved.rows,moved.cols,moved.prefix,moved.mode,moved.geometry());
        check(moved.sameLayout(restored));
        check(restored.slot(restored.batchIndices("A-03",4)[2]).equals("B-01"));
        check(restored.slot(restored.firstFree(java.util.Collections.emptyList())).equals("A-01"));
        Bottle placed=new Bottle();placed.id=900;placed.name="Bestand";placed.cellar="Home";placed.rack="Einzelflaschen";placed.slot="A01";
        check(restored.findBottle(900,java.util.Collections.singletonList(placed))==restored.index("A-01"));
        check(placed.slot.equals("A01"));
        invalid(()->restored.visualMoveTarget(900,restored.index("A01"),0,java.util.Collections.singletonList(placed)));
        invalid(()->new RackLayout(moved.cellar,moved.rack,moved.rows,moved.cols,moved.prefix,moved.mode,"-"));
        // Visual relocation uses fixed coordinates and current stock, not the old screen snapshot.
        Bottle movingBottle=new Bottle();movingBottle.id=42;movingBottle.cellar="Home";movingBottle.rack="Einzelflaschen";movingBottle.slot="A01";movingBottle.bottleMl=750;
        Bottle blocked=new Bottle();blocked.id=43;blocked.cellar="Home";blocked.rack="Einzelflaschen";blocked.slot="B-02";
        java.util.List<Bottle> moveStock=java.util.Arrays.asList(movingBottle,blocked);
        check(wall.visualMoveTarget(42,0,1,moveStock).equals("A-02"));
        invalid(()->wall.visualMoveTarget(42,0,25,moveStock));
        invalid(()->wall.visualMoveTarget(42,0,0,moveStock));
        invalid(()->wall.visualMoveTarget(99,0,1,moveStock));
        invalid(()->wall.visualMoveTarget(42,0,264,moveStock));
        movingBottle.bottleMl=1500;check(wall.visualMoveTarget(42,0,264,moveStock).equals("L-01"));
        movingBottle.bottleMl=null;check(wall.visualMoveTarget(42,0,264,moveStock).equals("L-01"));
        movingBottle.slot="A-03";invalid(()->wall.visualMoveTarget(42,0,1,moveStock));
        // Exact find must use ID (not label text); repeat preserves the reserved section.
        check(wall.findBottle(42,moveStock)==2&&wall.findBottle(43,moveStock)==25&&wall.findBottle(99,moveStock)==-1);
        movingBottle.bottleMl=750;check(wall.repeatPosition(movingBottle,moveStock)==0);
        movingBottle.bottleMl=1500;check(wall.repeatPosition(movingBottle,moveStock)==264);
        movingBottle.bottleMl=null;movingBottle.slot="L-01";check(wall.repeatPosition(movingBottle,moveStock)==265);
        movingBottle.consumed=true;check(wall.findBottle(42,moveStock)==-1);
        movingBottle.consumed=false;
        java.util.HashSet<String> wallSlots=new java.util.HashSet<>();
        for(int k=0;k<288;k++){check(wallSlots.add(wall.slot(k)));check(wall.index(wall.slot(k))==k);}
        Bottle taken=new Bottle();taken.cellar="Home";taken.rack="A";taken.slot="A-01";
        check(layout.firstFree(java.util.Arrays.asList(taken))==1);taken.consumed=true;check(layout.firstFree(java.util.Arrays.asList(taken))==0);
        Bottle stemA=new Bottle();stemA.name="Example";stemA.producer="Domaine Étoile";stemA.country="France";stemA.region="Burgund";stemA.grapes="Pinot Noir, Chardonnay";
        Bottle stemB=new Bottle();stemB.name="Test";stemB.producer="domaine étoile";stemB.country="Schweiz";stemB.region="Wallis";stemB.grapes="Pinot Noir / Merlot";stemB.consumed=true;
        java.util.List<Bottle> stems=java.util.Arrays.asList(stemA,stemB);
        check(StemSuggestions.of(stems,t->t.producer).size()==1);
        check(StemSuggestions.matching(StemSuggestions.of(stems,t->t.producer),"etoile").size()==1);
        check(StemSuggestions.grapes(stems).equals(java.util.Arrays.asList("Chardonnay","Merlot","Pinot Noir")));
        check(StemSuggestions.regions(stems,"Schweiz").get(0).equals("Wallis"));
        check(StemSuggestions.regions(stems,"Frankreich").contains("Burgund"));
        check(StemSuggestions.regions(stems,"Frankreich").contains("Wallis"));
        check(GrapeCatalog.clean("Blauburgunder / Pinot Noir / Weissburgunder").equals("Pinot Noir, Pinot Blanc"));
        check(GrapeCatalog.identity("Spätburgunder, Merlot").equals(GrapeCatalog.identity("Merlot / Pinot Noir")));
        check(!GrapeCatalog.identity("Pinot Gris").equals(GrapeCatalog.identity("Pinot Blanc")));
        check(!GrapeCatalog.identity("Riesling").equals(GrapeCatalog.identity("Riesling-Sylvaner")));
        check(GrapeCatalog.matches("Blauburgunder, Merlot","Pinot Noir"));
        check(!GrapeCatalog.matches("Blauburgunder","Pinot Blanc"));
        check(GrapeCatalog.correction("Pinut Noire").equals("Pinot Noir"));
        check(GrapeCatalog.correction("Chardonay").equals("Chardonnay"));
        check(GrapeCatalog.clean("Eigene Sorte XZ-12345").equals("Eigene Sorte XZ-12345"));
        check(GrapeCatalog.suggestions(java.util.Collections.emptyList(),"weissburgunder").get(0).equals("Pinot Blanc"));
        check(stemA.matchesSearch("Blauburgunder"));
        check(stemA.matchesSearch("Spätburgunder"));
        check(!stemA.matchesSearch("Weissburgunder"));
        check(StemSuggestions.cleanGrapeInput("Pinot Noir, Merlot, ").equals("Pinot Noir, Merlot"));
        Bottle memoryA=new Bottle();memoryA.name="Riesling Reserve";memoryA.producer="Domaine Étoile";memoryA.vintage=2020;memoryA.country="Frankreich";memoryA.region="Elsass";memoryA.grapes="Riesling";memoryA.wineType="Weisswein";
        Bottle memoryB=memoryA.additionalVintage(2021);memoryB.grapes="Pinot Blanc";memoryB.consumed=true;
        Bottle memoryC=new Bottle();memoryC.name="Merlot";memoryC.producer="Zweiter Betrieb";memoryC.grapes="Merlot";
        WineMemory memory=new WineMemory(java.util.Arrays.asList(memoryA,memoryB,memoryC));
        String[] filled=memory.missing(new String[]{"Riesling Reserve","","2020","","","","",""});
        check(filled[1].equals("Domaine Étoile")&&filled[3].equals("Frankreich")&&filled[4].equals("Elsass")&&filled[5].equals("Riesling"));
        check(filled[2].isEmpty()&&filled[7].isEmpty());
        check(memory.missing(new String[]{"Riesling Reserve","Domaine Etoile","2021","","","","",""})[5].equals("Pinot Blanc"));
        check(memory.missing(new String[]{"Riesling Reserve","Domaine Etoile","2022","","","","",""})[5].isEmpty());
        check(memory.missing(new String[]{"Riesling Reserve","Domaine Etoile","2020","Schweiz","","Merlot","",""})[3].isEmpty());
        check(memory.missing(new String[]{"Riesling Reserve","Domaine Etoile","2020","Schweiz","","Merlot","",""})[5].isEmpty());
        check(memory.names("Zweiter Betrieb").get(0).equals("Merlot"));
        check(memory.producers("Riesling Reserve").get(0).equals("Domaine Étoile"));
        Bottle ambiguous=memoryA.additionalVintage(2020);ambiguous.producer="Anderer Betrieb";
        WineMemory ambiguity=new WineMemory(java.util.Arrays.asList(memoryA,ambiguous));
        check(!WineMemory.hasSuggestions(ambiguity.missing(new String[]{"Riesling Reserve","","2020","","","","",""})));
        check(!WineMemory.hasSuggestions(memory.missing(new String[]{"Riesling Reserve","Falscher Betrieb","2020","","","","",""})));
        Bottle dashA=new Bottle();dashA.name="Pinot";dashA.producer="Domaine";dashA.cellar="Privat";dashA.rack="A";dashA.vintage=2020;dashA.bottleMl=750;dashA.country="France";dashA.region="Burgund";dashA.marketValueCents=4500L;dashA.priceCents=3000L;dashA.drinkFrom=2022;dashA.drinkUntil=2035;dashA.grapes="Pinot Noir, Pinot Noir";
        Bottle dashB=dashA.additionalVintage(2020);dashB.bottleMl=1500;dashB.slot="02";dashB.grapes="Blauburgunder, Gamay";
        Bottle dashC=dashA.additionalVintage(2018);dashC.rack="B";dashC.marketValueCents=8000L;
        Bottle dashD=dashA.additionalVintage(2016);dashD.consumed=true;dashD.marketValueCents=100000L;
        java.util.List<Bottle> dashSource=java.util.Arrays.asList(dashA,dashB,dashC,dashD);
        DashboardStats.Summary stats=DashboardStats.summarize(dashSource,"Privat",null,2026);
        check(stats.bottles==3&&stats.wines==2&&stats.valued==2&&stats.marketCents==12500L&&stats.priced==1&&stats.purchaseCents==3000L);
        DashboardStats.Summary scoped=DashboardStats.summarize(dashSource,"Privat","A",2026);
        check(scoped.bottles==2&&scoped.wines==1&&scoped.valued==1&&scoped.marketCents==4500L);
        check(stats.maturity[2]==1&&stats.maturity[4]==2&&dashA.matchesMaturity(8,2026));
        check(DashboardStats.regions(stats.stock,5,true).get(0).value==12500L);
        check(DashboardStats.grapes(scoped.stock,5).get(0).value==2);
        check(DashboardStats.summarize(dashSource,"Other",null,2026).bottles==0);
        java.util.List<Bottle> typeStock=new java.util.ArrayList<>();
        for(String spelling:new String[]{"Rotwei","Weisswwein","Rosé","Sekt","Süsswein","Portwein","Secco",""}){
            Bottle row=new Bottle();row.wineType=spelling;typeStock.add(row);
        }
        Bottle archivedType=new Bottle();archivedType.wineType="Rotwein";archivedType.consumed=true;typeStock.add(archivedType);
        check(java.util.Arrays.equals(DashboardStats.wineTypeCounts(typeStock),new int[]{1,1,1,1,1,1,2}));
        check(java.util.Arrays.equals(DashboardStats.wineTypeCounts(java.util.Collections.emptyList()),new int[7]));
        for(String spelling:new String[]{"Orange wine","Sherry","Madeira","Secco extra","Unklar","Anderes"}){Bottle row=new Bottle();row.wineType=spelling;typeStock.add(row);}
        java.util.List<DashboardStats.Bucket> canonical=DashboardStats.wineTypes(typeStock);
        check(canonical.size()==7&&canonical.stream().mapToLong(x->x.value).sum()==14);
        check(canonical.get(6).raw==null&&canonical.get(6).value==8);
        dashB.marketLowCents=2500L;dashA.marketLowCents=4000L;
        DashboardStats.Summary covered=DashboardStats.summarize(dashSource,"Privat",null,2026);
        check(covered.valued==2&&covered.marketCents==12500L&&covered.referenceOnly==1&&covered.referenceOnlyCents==2500L);
        check(DashboardStats.priceStatus(dashB).equals("Nur Preisreferenz")&&DashboardStats.priceStatus(dashA).equals("Bewertet"));

        Bottle labelA=new Bottle();labelA.name="Amarone";labelA.producer="Domaine";labelA.vintage=2010;labelA.bottleMl=750;
        Bottle labelB=labelA.additionalVintage(2010);check(Bottle.sameLabelWine(labelA,labelB));check(Bottle.sameLabelVintage(labelA,labelB));
        labelB.vintage=2007;check(Bottle.sameLabelWine(labelA,labelB)&&!Bottle.sameLabelVintage(labelA,labelB));
        labelB.vintage=null;check(!Bottle.sameLabelVintage(labelA,labelB));
        labelB.bottleMl=1500;check(!Bottle.sameLabelWine(labelA,labelB));
        labelB.bottleMl=750;labelB.producer="Other";check(!Bottle.sameLabelWine(labelA,labelB));
        labelB.producer=labelA.producer;labelA.country="Italien";labelB.country="Frankreich";check(!Bottle.sameLabelWine(labelA,labelB));
        check(Bottle.removalDate("2026-12-28").equals("2026-12-28"));invalid(()->Bottle.removalDate("2026-02-30"));
        check(Bottle.removalRating("")==null&&Bottle.removalRating("5")==5);invalid(()->Bottle.removalRating("6"));invalid(()->Bottle.removalRating("0"));
        check(Bottle.removalReason("Getrunken").equals("Getrunken"));invalid(()->Bottle.removalReason("anything"));
        labelA.purchaseSource="Händler Luzern";check(labelA.matchesSearch("Händler Luzern"));
        labelA.removedReason="Getrunken";labelA.removedRating=4;labelA.removedOn="2026-12-28";labelA.validate();check(labelA.removedReason.isEmpty()&&labelA.removedRating==null&&labelA.removedOn.isEmpty());
        System.out.println("Bottle domain checks passed: "+checks);
    }
}



