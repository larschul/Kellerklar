// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.Arrays;

/** Derive non-grid storage from physical, active bottle records without new persistence. */
final class StorageAreas {
    static final class Bin {
        final String slot;
        final boolean shared;
        int count;
        Bin(String slot,boolean shared){this.slot=slot;this.shared=shared;}
    }
    static final class Area {
        final String cellar,rack;
        int count;
        final List<Bin> bins=new ArrayList<>();
        private final Map<String,Bin> bySlot=new LinkedHashMap<>();
        Area(String cellar,String rack){this.cellar=cellar;this.rack=rack;}
        void add(Bottle b){
            count++;
            if(rack.isEmpty())return;
            Bin bin=bySlot.computeIfAbsent(Bottle.normalize(b.slot),key->{
                Bin item=new Bin(b.slot,b.sharedSlot);bins.add(item);return item;
            });
            bin.count++;
        }
    }
    static List<Area> unconfigured(List<Bottle> stock,List<RackLayout> layouts,String scope){
        Map<List<String>,Area> areas=new LinkedHashMap<>();
        for(Bottle b:stock){
            if(b.consumed||!Bottle.matchesValue(b.cellar,scope))continue;
            boolean configured=false;
            for(RackLayout r:layouts)if(r.contains(b)){configured=true;break;}
            if(configured)continue;
            List<String> key=Arrays.asList(Bottle.normalize(b.cellar),Bottle.normalize(b.rack));
            areas.computeIfAbsent(key,k->new Area(b.cellar,b.rack)).add(b);
        }
        List<Area> result=new ArrayList<>(areas.values());
        result.sort(Comparator.comparing((Area a)->Bottle.normalize(a.cellar)).thenComparing(a->Bottle.normalize(a.rack)));
        for(Area area:result)area.bins.sort(Comparator.comparing(bin->Bottle.normalize(bin.slot)));
        return result;
    }
    static int withdrawalQuantity(String text,int available){
        int count;
        try{count=Integer.parseInt(text.trim());}catch(Exception e){throw new IllegalArgumentException("Bitte eine ganze Flaschenanzahl eingeben.");}
        if(count<1||count>available)throw new IllegalArgumentException("Anzahl muss zwischen 1 und "+available+" liegen.");
        return count;
    }
    static final class Destination {
        final String cellar,rack,slot;
        final boolean shared;
        Destination(String cellar,String rack,String slot,boolean shared){
            this.cellar=cellar;this.rack=rack;this.slot=slot;this.shared=shared;
        }
    }
    static boolean sameLocation(Bottle b,String cellar,String rack,String slot){
        return Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack)&&Bottle.matchesValue(b.slot,slot);
    }
    /** Snapshot the active physical bottles of a shared compartment, never its archive. */
    static List<Long> binBottleIds(String cellar,String rack,String slot,List<Bottle> stock){
        if(Bottle.normalize(cellar).isEmpty()||Bottle.normalize(rack).isEmpty()||Bottle.normalize(slot).isEmpty())
            throw new IllegalArgumentException("Keller, Regal und Grossfach müssen angegeben sein.");
        List<Long> ids=new ArrayList<>();
        for(Bottle b:stock)if(!b.consumed&&sameLocation(b,cellar,rack,slot)){
            if(!b.sharedSlot)throw new IllegalArgumentException("Dieser Lagerort ist ein Einzelplatz, kein Grossfach.");
            ids.add(b.id);
        }
        ids.sort(Long::compare);return ids;
    }
    static final class BinMove {
        final String sourceCellar,sourceRack,sourceSlot;
        final Destination target;
        final List<Long> sourceIds,targetIds;
        BinMove(String cellar,String rack,String slot,Destination target,List<Long> source,List<Long> existing){
            this.sourceCellar=cellar;this.sourceRack=rack;this.sourceSlot=slot;this.target=target;
            sourceIds=java.util.Collections.unmodifiableList(new ArrayList<>(source));
            targetIds=java.util.Collections.unmodifiableList(new ArrayList<>(existing));
        }
    }
    /** Preview the entire move. A merge is explicit; a single-slot destination is rejected. */
    static BinMove planBinMove(String sourceCellar,String sourceRack,String sourceSlot,
                               String cellar,String rack,String slot,List<RackLayout> layouts,List<Bottle> stock){
        List<Long> source=binBottleIds(sourceCellar,sourceRack,sourceSlot,stock);
        if(source.isEmpty())throw new IllegalArgumentException("Dieses Grossfach ist leer.");
        Destination target=destination(-1,cellar,rack,slot,true,layouts,stock);
        if(Bottle.matchesValue(sourceCellar,target.cellar)&&Bottle.matchesValue(sourceRack,target.rack)&&Bottle.matchesValue(sourceSlot,target.slot))
            throw new IllegalArgumentException("Bitte einen anderen Lagerort wählen.");
        List<Long> existing=binBottleIds(target.cellar,target.rack,target.slot,stock);
        return new BinMove(sourceCellar,sourceRack,sourceSlot,target,source,existing);
    }
    /** Recheck both snapshots before committing the location-only update. */
    static void requireSameBinMove(BinMove approved,BinMove current){
        if(!approved.sourceIds.equals(current.sourceIds)||!approved.targetIds.equals(current.targetIds))
            throw new IllegalArgumentException("Der Inhalt des Quell- oder Zielfachs hat sich geändert. Bitte Verschiebung erneut prüfen.");
    }
    /** Canonicalize configured aliases, check occupation and leave the original bottle untouched. */
    static Destination destination(long id,String cellar,String rack,String slot,boolean shared,List<RackLayout> layouts,List<Bottle> stock){
        Bottle tmp=new Bottle();tmp.name="Lagerort";tmp.cellar=cellar;tmp.rack=rack;tmp.slot=slot;tmp.sharedSlot=shared;tmp.validate();
        for(RackLayout layout:layouts){
            if(!Bottle.matchesValue(tmp.cellar,layout.cellar)||!Bottle.matchesValue(tmp.rack,layout.rack))continue;
            if(shared)throw new IllegalArgumentException("Dieses Regal hat nur Einzelplätze.");
            int pos=layout.index(tmp.slot);
            if(pos<0)throw new IllegalArgumentException("Ungültiger Platz in diesem Regal.");
            for(Bottle b:stock)if(b.id!=id&&layout.contains(b)&&layout.index(b.slot)==pos)
                throw new IllegalArgumentException("Dieser Platz ist bereits belegt.");
            return new Destination(layout.cellar,layout.rack,layout.slot(pos),false);
        }
        if(!tmp.rack.isEmpty())for(Bottle b:stock)if(b.id!=id&&!b.consumed&&Bottle.matchesValue(b.cellar,tmp.cellar)&&
                Bottle.matchesValue(b.rack,tmp.rack)&&Bottle.matchesValue(b.slot,tmp.slot)&&(!shared||!b.sharedSlot))
            throw new IllegalArgumentException("Zielplatz ist belegt oder wird als anderer Platztyp genutzt.");
        return new Destination(tmp.cellar,tmp.rack,tmp.slot,shared);
    }
}
