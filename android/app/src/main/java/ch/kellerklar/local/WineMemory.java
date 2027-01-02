// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.Function;

/** Derived local memory: no new database or external model. Only saved, identified wines are evidence. */
final class WineMemory {
    private final List<Bottle> stock=new ArrayList<>();
    private final Map<String,List<Bottle>> byName=new HashMap<>(),byProducer=new HashMap<>();
    private final List<String> allNames,allProducers;
    WineMemory(List<Bottle> bottles){
        for(Bottle b:bottles)if(!b.isPendingLabel()&&!key(b.name).isEmpty()){
            stock.add(b);byName.computeIfAbsent(key(b.name),k->new ArrayList<>()).add(b);byProducer.computeIfAbsent(key(b.producer),k->new ArrayList<>()).add(b);
        }
        allNames=StemSuggestions.of(stock,b->b.name);allProducers=StemSuggestions.of(stock,b->b.producer);
    }
    private static String key(String s){return GrapeCatalog.fold(s).trim().replaceAll("\\s+"," ");}
    private static boolean same(String a,String b){return key(a).equals(key(b));}
    private static boolean empty(String s){return s==null||s.trim().isEmpty();}
    List<String> names(String producer){
        List<Bottle> matching=empty(producer)?null:byProducer.get(key(producer));
        return matching==null?allNames:StemSuggestions.preferred(StemSuggestions.of(matching,b->b.name),allNames);
    }
    List<String> producers(String name){
        List<Bottle> matching=empty(name)?null:byName.get(key(name));
        return matching==null?allProducers:StemSuggestions.preferred(StemSuggestions.of(matching,b->b.producer),allProducers);
    }
    private static String consensus(List<Bottle> source,Function<Bottle,String> value,Function<String,String> identity){
        String result="",known="";
        for(Bottle b:source){
            String v=value.apply(b);if(empty(v))continue;
            String k=identity.apply(v);if(k.isEmpty())continue;
            if(known.isEmpty()){known=k;result=v.trim();}
            else if(!known.equals(k))return "";
        }
        return result;
    }
    /** Matching a name alone is safe only when exactly one known producer uses that name. */
    String[] missing(String[] current){
        String[] out=new String[8];Arrays.fill(out,"");
        if(current.length!=8||empty(current[0]))return out;
        ArrayList<Bottle> matching=new ArrayList<>();Set<String> producers=new HashSet<>();
        for(Bottle b:byName.getOrDefault(key(current[0]),Collections.emptyList()))if(!empty(b.producer)&&(empty(current[1])||same(b.producer,current[1]))){
            matching.add(b);producers.add(key(b.producer));
        }
        if(matching.isEmpty()||producers.size()!=1)return out;
        String producer=consensus(matching,b->b.producer,WineMemory::key);
        if(empty(current[1]))out[1]=producer;
        // Country & region are offered only if consistent across the identity.
        if(empty(current[3]))out[3]=consensus(matching,b->b.country,WineMemory::key);
        if(empty(current[4]))out[4]=consensus(matching,b->b.region,WineMemory::key);
        // Composition and type can vary by vintage, so prefer exact known year when available.
        ArrayList<Bottle> year=new ArrayList<>();
        if(!empty(current[2]))for(Bottle b:matching)if(b.vintage!=null&&current[2].trim().equals(b.vintage.toString()))year.add(b);
        List<Bottle> evidence=year.isEmpty()?matching:year;
        if(empty(current[5]))out[5]=GrapeCatalog.clean(consensus(evidence,b->b.grapes,GrapeCatalog::identity));
        if(empty(current[6]))out[6]=consensus(evidence,b->b.wineType,s->{String type=Bottle.wineTypeSuggestion(s);return key(type.isEmpty()?s:type);});
        // Never infer a vintage, quantity, volume, price, maturity, or physical position.
        return out;
    }
    static boolean hasSuggestions(String[] values){
        for(String v:values)if(!empty(v))return true;return false;
    }
}
