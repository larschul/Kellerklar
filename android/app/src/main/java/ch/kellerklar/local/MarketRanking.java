// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.Function;

/** Display-only rankings, calculated from the filtered physical bottles. Missing data never equals zero. */
final class MarketRanking {
    static final int MARKET_DESC=7, MARKET_ASC=8, PURCHASE_DESC=9, PURCHASE_ASC=10,
        TOTAL_DESC=11, CHANGE_CENTS=12, CHANGE_PERCENT=13, POTENTIAL=14, BEST_PRICE_DESC=15, BEST_PRICE_ASC=16;
    static final String[] LABELS={"Weinname A–Z","Trinkpriorität (Ende zuerst)","Jahrgang (älteste zuerst)",
        "Land / Region","Produzent A–Z","Keller / Regal / Platz","Entnahmedatum (neueste zuerst)",
        "Marktwert / Fl. ↓","Marktwert / Fl. ↑","Kaufpreis / Fl. ↓","Kaufpreis / Fl. ↑",
        "Gesamtmarktwert ↓","Wertdifferenz CHF ↓","Wertdifferenz % ↓","Marktpotenzial (Indikator) ↓","Bekannter Preis / Fl. ↓","Bekannter Preis / Fl. ↑"};
    static final String EXPLANATION="Orientierungsindikator aus belegten 100-Punkte-Wertungen (60 %) und verbleibendem Trinkfenster (40 %; max. 20 Jahre). Benötigt einen Marktwert oder eine Preisreferenz sowie eine belegte Reifeangabe. Keine Preisprognose: historische Marktpreise, Nachfrage und Seltenheit sind nicht enthalten.";
    private static final String[] SHORT_LABELS={"Name A–Z","Trinkreife","Jahrgang","Herkunft","Produzent","Lagerort","Entnahme",
        "Marktwert ↓","Marktwert ↑","Kaufpreis ↓","Kaufpreis ↑","Gesamtwert","Differenz CHF","Differenz %","Potenzial","Preis ↓","Preis ↑"};
    static String shortLabel(int sort){return SHORT_LABELS[clamp(sort)];}
    static boolean isMarket(int sort){return sort>=MARKET_DESC&&sort<LABELS.length;}
    static int clamp(int sort){return Math.max(0,Math.min(LABELS.length-1,sort));}
    static Long total(List<Bottle> group,Function<Bottle,Long> field){
        if(group.isEmpty())return null;long sum=0;
        for(Bottle b:group){Long n=field.apply(b);if(n==null)return null;sum+=n;}
        return sum;
    }
    static Long bestPrice(Bottle b){return b.marketValueCents!=null?b.marketValueCents:b.marketLowCents;}
    static Double potential(Bottle b,int year,Double critic){
        if(critic==null||!Double.isFinite(critic)||critic<0||critic>100||bestPrice(b)==null||bestPrice(b)<=0
            ||b.drinkFrom==null||b.drinkUntil==null||b.drinkWindowEvidence.trim().isEmpty())return null;
        double years=Math.max(0,Math.min(20,b.drinkUntil-year));
        return 0.60*critic+0.40*(years*5);
    }
    static Double metric(List<Bottle> group,int sort,int year,Function<Bottle,Double> critic){
        if(group.isEmpty())return null;
        if(sort==POTENTIAL){
            double sum=0;for(Bottle b:group){Double score=potential(b,year,critic.apply(b));if(score==null)return null;sum+=score;}
            return sum/group.size();
        }
        Long market=total(group,b->b.marketValueCents),paid=total(group,b->b.priceCents);
        switch(sort){
            case BEST_PRICE_DESC:case BEST_PRICE_ASC:Long price=total(group,MarketRanking::bestPrice);return price==null?null:price.doubleValue()/group.size();
            case MARKET_DESC:case MARKET_ASC:return market==null?null:market.doubleValue()/group.size();
            case PURCHASE_DESC:case PURCHASE_ASC:return paid==null?null:paid.doubleValue()/group.size();
            case TOTAL_DESC:return market==null?null:market.doubleValue();
            case CHANGE_CENTS:return market==null||paid==null?null:(double)(market-paid);
            case CHANGE_PERCENT:return market==null||paid==null||paid<=0?null:100.0*(market-paid)/paid;
            default:return null;
        }
    }
    static List<List<Bottle>> sorted(List<List<Bottle>> groups,int sort,int year,Function<Bottle,Double> critic){
        Map<List<Bottle>,Double> values=new IdentityHashMap<>();
        for(List<Bottle> g:groups)values.put(g,metric(g,sort,year,critic));
        Comparator<Double> direction=sort==MARKET_ASC||sort==PURCHASE_ASC||sort==BEST_PRICE_ASC?Comparator.naturalOrder():Comparator.reverseOrder();
        List<List<Bottle>> result=new ArrayList<>(groups);
        result.sort(Comparator.comparing((List<Bottle> g)->values.get(g),Comparator.nullsLast(direction)));
        return result;
    }
}
