// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.Function;

/** All amounts are integer CHF cents; only explicitly recorded market estimates count. */
final class DashboardStats {
    static final class Bucket {
        final String label, raw, extra;
        long value;
        Bucket(String label,String raw,String extra,long value){this.label=label;this.raw=raw;this.extra=extra;this.value=value;}
    }
    static final class Summary {
        final List<Bottle> stock=new ArrayList<>();
        int bottles,wines,valued,referenceOnly,priced,critics,located;
        long marketCents,referenceOnlyCents,purchaseCents;
        final int[] maturity=new int[5];
    }
    static String wineKey(Bottle b){
        return String.join("\u001f",Bottle.normalize(b.name),Bottle.normalize(b.producer),Bottle.normalize(b.country),
            Bottle.normalize(b.region),String.valueOf(b.vintage));
    }
    static Summary summarize(List<Bottle> source,String cellar,String rack,int year){
        Summary s=new Summary();Set<String> wines=new HashSet<>();
        for(Bottle b:source)if(!b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack)){
            s.stock.add(b);s.bottles++;if(!b.isPendingLabel())wines.add(wineKey(b));s.maturity[b.drinkingPriority(year)]++;
            if(b.marketValueCents!=null){s.marketCents+=b.marketValueCents;s.valued++;}
            else if(b.marketLowCents!=null){s.referenceOnlyCents+=b.marketLowCents;s.referenceOnly++;}
            if(b.priceCents!=null){s.purchaseCents+=b.priceCents;s.priced++;}
            if(b.criticReviews!=null&&!b.criticReviews.trim().isEmpty()&&!"[]".equals(b.criticReviews))s.critics++;
            if(!b.rack.isEmpty()&&!b.slot.isEmpty())s.located++;
        }
        s.wines=wines.size();return s;
    }
    /** Dashboard order mirrors the rack palette; each active bottle belongs to exactly one bucket. */
    static int[] wineTypeCounts(List<Bottle> stock){
        int[] result=new int[7];
        for(Bottle bottle:stock)if(!bottle.consumed){
            int index;
            switch(Bottle.wineTypeSuggestion(bottle.wineType)){
                case "Rotwein":index=0;break;
                case "Weisswein":index=1;break;
                case "Rosé":index=2;break;
                case "Schaumwein":index=3;break;
                case "Süsswein":index=4;break;
                case "Portwein":index=5;break;
                default:index=6;
            }
            result[index]++;
        }
        return result;
    }
    /** One canonical slice per known type, and a single unclassified bucket. */
    static List<Bucket> wineTypes(List<Bottle> stock){
        int[] counts=wineTypeCounts(stock);
        String[] types={"Rotwein","Weisswein","Rosé","Schaumwein","Süsswein","Portwein",null};
        List<Bucket> result=new ArrayList<>();
        for(int i=0;i<counts.length;i++)if(counts[i]>0)result.add(new Bucket(types[i]==null?"Unklar / nicht erfasst":types[i],types[i],"",counts[i]));
        return result;
    }
    static String priceStatus(Bottle b){
        return b.marketValueCents!=null?"Bewertet":b.marketLowCents!=null?"Nur Preisreferenz":"Ohne Preis";
    }
    private static void add(Map<String,Bucket> out,String label,String raw,String extra,long value){
        String key=Bottle.normalize(raw)+"\u001f"+Bottle.normalize(extra);
        Bucket bucket=out.get(key);
        if(bucket==null){bucket=new Bucket(label,raw,extra,0);out.put(key,bucket);}
        bucket.value+=value;
    }
    private static String known(String value){return value==null||value.trim().isEmpty()?"Nicht erfasst":value;}
    private static List<Bucket> top(Map<String,Bucket> map,int limit,boolean other){
        ArrayList<Bucket> values=new ArrayList<>(map.values());
        values.sort(Comparator.<Bucket>comparingLong(b->b.value).reversed().thenComparing(b->b.label,String.CASE_INSENSITIVE_ORDER));
        if(values.size()>limit){
            long remaining=0;for(int i=limit;i<values.size();i++)remaining+=values.get(i).value;
            values=new ArrayList<>(values.subList(0,limit));if(other)values.add(new Bucket("Weitere",null,null,remaining));
        }
        return values;
    }
    static List<Bucket> categories(List<Bottle> stock,Function<Bottle,String> field,int limit){
        Map<String,Bucket> map=new LinkedHashMap<>();
        for(Bottle b:stock){String value=field.apply(b);if(value==null)value="";add(map,known(value),value,"",1);}
        return top(map,limit,true);
    }
    static List<Bucket> regions(List<Bottle> stock,int limit,boolean byValue){
        Map<String,Bucket> map=new LinkedHashMap<>();
        for(Bottle b:stock){
            if(byValue&&b.marketValueCents==null)continue;
            String region=known(b.region)+(b.country.isEmpty()?"":" · "+b.country);
            add(map,region,b.region,b.country,byValue?b.marketValueCents:1);
        }
        return top(map,limit,true);
    }
    static List<Bucket> racks(List<Bottle> stock,int limit,boolean inOneCellar){
        Map<String,Bucket> map=new LinkedHashMap<>();
        for(Bottle b:stock)add(map,known(b.rack)+(inOneCellar?"":" · "+b.cellar),b.rack,b.cellar,1);
        return top(map,limit,true);
    }
    static List<Bucket> grapes(List<Bottle> stock,int limit){
        Map<String,Bucket> map=new LinkedHashMap<>();
        for(Bottle b:stock){
            List<String> varieties=GrapeCatalog.varieties(b.grapes);
            for(String grape:varieties)add(map,grape,grape,"",1);
            if(varieties.isEmpty())add(map,"Nicht erfasst","","",1);
        }
        // A bottle can contribute to several varietals, so no summed "other" category.
        return top(map,limit,false);
    }
    static String money(long cents){
        java.text.NumberFormat number=java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("de-CH"));
        number.setMinimumFractionDigits(2);number.setMaximumFractionDigits(2);
        return "CHF "+number.format(java.math.BigDecimal.valueOf(cents,2));
    }
}
