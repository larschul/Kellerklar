// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;

final class ResearchQueueTest {
    static Bottle bottle(long id,String name,int vintage){
        Bottle b=new Bottle();b.id=id;b.name=name;b.producer="Test";b.vintage=vintage;b.bottleMl=750;return b;
    }
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        long now=1000L*24*60*60*1000;
        Bottle old=bottle(1,"Old unknown",1998),newer=bottle(2,"New unknown",2020),urgent=bottle(3,"Urgent",2016);
        urgent.drinkFrom=2019;urgent.drinkUntil=2025;
        Bottle duplicate=bottle(4,old.name,old.vintage);
        Map<String,List<Bottle>> groups=new LinkedHashMap<>();
        groups.put("new",List.of(newer));groups.put("old",List.of(old,duplicate));groups.put("urgent",List.of(urgent));
        Map<String,Long> done=new HashMap<>();
        java.util.function.ToLongFunction<Bottle> last=b->done.getOrDefault(ResearchQueue.attemptKey(b),0L);
        check(new ArrayList<>(ResearchQueue.ordered(groups,last,now,2026,true).keySet()).equals(List.of("urgent","old","new")),"urgent then oldest unknown");
        done.put(ResearchQueue.attemptKey(old),now);
        check(ResearchQueue.ordered(groups,last,now,2026,true).containsKey("old"),"unresearched new bottle stays eligible");
        done.put(ResearchQueue.attemptKey(duplicate),now);
        check(!ResearchQueue.ordered(groups,last,now,2026,true).containsKey("old"),"confirmed group deferred");
        check(ResearchQueue.ordered(groups,last,now,2026,false).containsKey("old"),"manual revisit possible");
        check(ResearchQueue.ordered(groups,last,now+ResearchQueue.RETRY_MILLIS,2026,true).containsKey("old"),"90 day retry");
        old.vintage=1999;
        check(ResearchQueue.ordered(groups,last,now,2026,true).containsKey("old"),"corrected identity eligible");
        check(!ResearchQueue.recent(now+1,now),"future timestamp not deferred");
        // Separate price attempt prevents a critic-only import from blocking price research.
        Map<String,List<Bottle>> price=new LinkedHashMap<>();price.put("old",List.of(old,duplicate));price.put("new",List.of(newer));
        old.marketLowCents=10000L;duplicate.marketLowCents=10000L;
        check(new ArrayList<>(ResearchQueue.orderedPrices(price,b->done.getOrDefault(ResearchQueue.priceAttemptKey(b),0L),now,true).keySet()).equals(List.of("new","old")),"no-price first");
        done.put(ResearchQueue.priceAttemptKey(newer),now);
        check(!ResearchQueue.orderedPrices(price,b->done.getOrDefault(ResearchQueue.priceAttemptKey(b),0L),now,true).containsKey("new"),"price attempts independently deferred");
        System.out.println("Research queue checks passed.");
    }
}
