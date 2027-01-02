// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.Function;

/** Display-only grouping. Physical entries and their independent metadata are never merged. */
final class InventoryGroups {
    static List<Object> identity(Bottle b) {
        if(b.consumed||b.isPendingLabel()||Bottle.normalize(b.name).isEmpty()||Bottle.normalize(b.producer).isEmpty()||b.vintage==null||b.bottleMl==null)
            return Arrays.asList("physical",b.groupKey());
        String type=Bottle.wineTypeSuggestion(b.wineType);
        if(type.isEmpty())type=Bottle.normalize(b.wineType);
        return Arrays.asList("wine",Bottle.normalize(b.producer),Bottle.normalize(b.name),
            b.vintage,b.bottleMl,Bottle.normalize(b.country),Bottle.normalize(b.region),type);
    }
    static List<List<Bottle>> cards(List<Bottle> sortedFiltered,boolean grouped) {
        return partition(sortedFiltered,grouped?InventoryGroups::identity:Bottle::groupKey);
    }
    static List<List<Bottle>> physicalLots(List<Bottle> group) {
        return partition(group,Bottle::groupKey);
    }
    static List<List<Bottle>> locations(List<Bottle> group) {
        return partition(group,b->Arrays.asList(Bottle.normalize(b.cellar),Bottle.normalize(b.rack),Bottle.normalize(b.slot),b.sharedSlot));
    }
    static <T> List<List<Bottle>> partition(List<Bottle> stock,Function<Bottle,T> key) {
        LinkedHashMap<T,List<Bottle>> result=new LinkedHashMap<>();
        for(Bottle b:stock)result.computeIfAbsent(key.apply(b),k->new ArrayList<>()).add(b);
        return new ArrayList<>(result.values());
    }
    static boolean indistinguishableLot(List<Bottle> group){
        return !group.isEmpty()&&physicalLots(group).size()==1;
    }
    static <T> boolean same(List<Bottle> group,Function<Bottle,T> value) {
        if(group.isEmpty())return false;
        T first=value.apply(group.get(0));
        for(Bottle b:group)if(!Objects.equals(first,value.apply(b)))return false;
        return true;
    }
    static boolean sameResearch(List<Bottle> g) {
        return same(g,b->Arrays.asList(b.drinkFrom,b.drinkUntil,b.peakFrom,b.peakUntil,b.drinkWindowEvidence,
            b.marketLowCents,b.marketValueCents,b.marketSource,b.marketAsOf,b.criticReviews));
    }
    static boolean sameMarket(List<Bottle> g) {
        return same(g,b->Arrays.asList(b.bottleMl,b.marketLowCents,b.marketValueCents,b.marketSource,b.marketAsOf));
    }
    static boolean sameDrinkingWindow(List<Bottle> g) {
        return same(g,b->Arrays.asList(b.drinkFrom,b.drinkUntil,b.peakFrom,b.peakUntil,b.drinkWindowEvidence));
    }
    static List<List<Bottle>> forPhysicalEdits(List<List<Bottle>> groups){
        List<List<Bottle>> result=new ArrayList<>();
        for(List<Bottle> g:groups)result.addAll(physicalLots(g));
        return result;
    }
}
