// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.ToLongFunction;

/** Local, resumable research rounds; never exports ownership, location or attempts. */
final class ResearchQueue {
    static final int BATCH_SIZE=12;
    static final long RETRY_MILLIS=90L*24*60*60*1000;

    // Include the bottle ID so a newly added bottle with the same identity is eligible.
    // A corrected identity is also eligible again. Restore clears these UI-only attempts.
    static String attemptKey(Bottle b){return ResearchKey.id(b)+":"+b.id;}
    static String priceAttemptKey(Bottle b){return "price:"+attemptKey(b);}
    static boolean recent(long last,long now){return last>0&&last<=now&&now-last<RETRY_MILLIS;}
    static boolean deferred(List<Bottle> group,ToLongFunction<Bottle> last,long now){
        return !group.isEmpty()&&group.stream().allMatch(b->recent(last.applyAsLong(b),now));
    }
    /** Price work is independent of previously confirmed critic/drinking-window research. */
    static LinkedHashMap<String,List<Bottle>> orderedPrices(Map<String,List<Bottle>> groups,ToLongFunction<Bottle> last,long now,boolean onlyOpen){
        List<Map.Entry<String,List<Bottle>>> rows=new ArrayList<>(groups.entrySet());
        rows.removeIf(e->e.getValue().isEmpty()||(onlyOpen&&deferred(e.getValue(),last,now)));
        rows.sort(Comparator.<Map.Entry<String,List<Bottle>>>comparingInt(e->e.getValue().stream().anyMatch(b->b.marketLowCents==null&&b.marketValueCents==null)?0:1)
            .thenComparingInt(e->-e.getValue().size()).thenComparing(e->Bottle.normalize(e.getValue().get(0).name)).thenComparing(Map.Entry::getKey));
        LinkedHashMap<String,List<Bottle>> result=new LinkedHashMap<>();
        for(Map.Entry<String,List<Bottle>> e:rows)result.put(e.getKey(),e.getValue());return result;
    }
    private static int priority(Bottle b,int year){
        int p=b.drinkingPriority(year);
        // Unknown maturity is not a guess at readiness; oldest unknown vintages are researched first.
        return p==0?0:p==1?1:p==4?2:p==2?3:4;
    }
    static LinkedHashMap<String,List<Bottle>> ordered(Map<String,List<Bottle>> groups,ToLongFunction<Bottle> last,long now,int year,boolean onlyOpen){
        List<Map.Entry<String,List<Bottle>>> rows=new ArrayList<>(groups.entrySet());
        rows.removeIf(e->e.getValue().isEmpty()||(onlyOpen&&deferred(e.getValue(),last,now)));
        rows.sort(Comparator.<Map.Entry<String,List<Bottle>>>comparingInt(e->e.getValue().stream().mapToInt(b->priority(b,year)).min().orElse(5))
            .thenComparingInt(e->e.getValue().get(0).vintage==null?Integer.MAX_VALUE:e.getValue().get(0).vintage)
            .thenComparingInt(e->-e.getValue().size())
            .thenComparing(e->Bottle.normalize(e.getValue().get(0).name))
            .thenComparing(Map.Entry::getKey));
        LinkedHashMap<String,List<Bottle>> result=new LinkedHashMap<>();
        for(Map.Entry<String,List<Bottle>> row:rows)result.put(row.getKey(),row.getValue());
        return result;
    }
}
