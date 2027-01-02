// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
import java.util.*;
public final class MarketRankingTest {
    static Bottle b(long id,Long purchase,Long value){
        Bottle b=new Bottle();b.id=id;b.name="Test";b.priceCents=purchase;b.marketValueCents=value;
        b.drinkFrom=2025;b.drinkUntil=2047;b.drinkWindowEvidence="Test source";return b;
    }
    static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    static Double metric(List<Bottle> group,int sort){return MarketRanking.metric(group,sort,2027,b->95d);}
    public static void main(String[] args){
        Bottle a=b(1,1000L,2000L),b=b(2,2000L,3000L),unknown=b(3,2000L,null),c=b(4,1000L,4000L),free=b(5,0L,100L);
        List<Bottle> two=Arrays.asList(a,b), one=Arrays.asList(c), missing=Arrays.asList(unknown),partial=Arrays.asList(a,unknown);
        unknown.marketLowCents=5000L;
        eq(metric(missing,MarketRanking.MARKET_DESC),null);
        eq(metric(missing,MarketRanking.BEST_PRICE_DESC),5000d);
        eq(metric(two,MarketRanking.BEST_PRICE_DESC),2500d);
        eq(MarketRanking.sorted(Arrays.asList(two,missing,one),MarketRanking.BEST_PRICE_ASC,2027,x->95d),Arrays.asList(two,one,missing));
        eq(metric(two,MarketRanking.MARKET_DESC),2500d);eq(metric(two,MarketRanking.TOTAL_DESC),5000d);
        eq(metric(two,MarketRanking.PURCHASE_DESC),1500d);eq(metric(two,MarketRanking.CHANGE_CENTS),2000d);
        eq(metric(two,MarketRanking.CHANGE_PERCENT),100d*2000/3000);
        eq(metric(partial,MarketRanking.TOTAL_DESC),null);eq(metric(Arrays.asList(free),MarketRanking.CHANGE_PERCENT),null);
        List<List<Bottle>> groups=Arrays.asList(missing,two,one);
        eq(MarketRanking.sorted(groups,MarketRanking.MARKET_DESC,2027,x->95d),Arrays.asList(one,two,missing));
        eq(MarketRanking.sorted(groups,MarketRanking.MARKET_ASC,2027,x->95d),Arrays.asList(two,one,missing));
        eq(MarketRanking.sorted(groups,MarketRanking.TOTAL_DESC,2027,x->95d),Arrays.asList(two,one,missing));
        eq(metric(two,MarketRanking.POTENTIAL),97d);eq(metric(missing,MarketRanking.POTENTIAL),97d);
        a.drinkWindowEvidence="";eq(metric(two,MarketRanking.POTENTIAL),null);
        a.drinkWindowEvidence="Test";a.drinkUntil=2026;eq(MarketRanking.potential(a,2027,95d),57d);
        eq(MarketRanking.clamp(14),14);eq(MarketRanking.clamp(200),16);
        for(int sort=0;sort<MarketRanking.LABELS.length;sort++)if(MarketRanking.shortLabel(sort).isEmpty())throw new AssertionError("Missing sort label");
        eq(MarketRanking.shortLabel(MarketRanking.BEST_PRICE_DESC),"Preis ↓");eq(MarketRanking.shortLabel(MarketRanking.POTENTIAL),"Potenzial");
        eq(MarketRanking.shortLabel(-1),"Name A–Z");eq(MarketRanking.shortLabel(200),"Preis ↑");
        System.out.println("Market ranking checks passed: complete group totals, per-bottle means, gains, unknowns last, and transparent potential.");
    }
}
