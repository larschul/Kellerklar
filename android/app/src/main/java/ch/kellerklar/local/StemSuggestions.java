// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.function.Function;

/** Suggestions are derived from saved wine records, including consumed bottles. */
final class StemSuggestions {
    private static String key(String value){
        return java.text.Normalizer.normalize(value==null?"":value.trim(),java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    static List<String> unique(Collection<String> values){
        Map<String,String> out=new TreeMap<>();
        for(String value:values){
            String v=value==null?"":value.trim();
            if(!v.isEmpty())out.putIfAbsent(key(v),v);
        }
        return new ArrayList<>(out.values());
    }
    static List<String> of(List<Bottle> bottles,Function<Bottle,String> field){
        Map<String,String> labels=new TreeMap<>();Map<String,Integer> counts=new HashMap<>();
        for(Bottle b:bottles){if(b.isPendingLabel())continue;String value=field.apply(b);
            if(value==null||value.trim().isEmpty())continue;String v=value.trim(),k=key(v);
            labels.putIfAbsent(k,v);counts.put(k,counts.getOrDefault(k,0)+1);}
        List<String> keys=new ArrayList<>(labels.keySet());keys.sort(Comparator.<String>comparingInt(k->-counts.get(k)).thenComparing(k->k));
        List<String> out=new ArrayList<>();for(String k:keys)out.add(labels.get(k));return out;
    }
    static List<String> grapes(List<Bottle> bottles){
        ArrayList<String> out=new ArrayList<>();
        for(Bottle b:bottles)out.addAll(GrapeCatalog.varieties(b.grapes));
        return unique(out);
    }
    static List<String> countries(List<Bottle> bottles){
        List<String> stored=of(bottles,b->b.country);
        List<String> common=Arrays.asList("Schweiz","Deutschland","Frankreich","Italien","Österreich","Spanien","Portugal","Luxemburg","Ungarn","Slowenien","Kroatien","Griechenland","Georgien","Türkei","USA","Kanada","Südafrika","Australien","Neuseeland","Argentinien","Chile","Uruguay","Israel","Libanon");
        return preferred(stored,common);
    }
    static List<String> preferred(List<String> first,Collection<String> next){
        List<String> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(String s:first)if(s!=null&&!s.trim().isEmpty()&&seen.add(key(s)))result.add(s);
        for(String s:next)if(s!=null&&!s.trim().isEmpty()&&seen.add(key(s)))result.add(s);
        return result;
    }
    static List<String> regions(List<Bottle> bottles,String country){
        ArrayList<String> preferred=new ArrayList<>(),all=new ArrayList<>();
        String search=key(country);
        for(Bottle b:bottles){
            all.add(b.region);
            if(!search.isEmpty()&&search.equals(key(b.country)))preferred.add(b.region);
        }
        List<String> result=preferred(unique(preferred),commonRegions(search)); Set<String> known=new HashSet<>();
        for(String v:result)known.add(key(v));
        for(String v:unique(all))if(known.add(key(v)))result.add(v);
        return result;
    }
    private static List<String> commonRegions(String country){
        switch(country){
            case "schweiz":case "switzerland":case "suisse":return Arrays.asList("Luzern","Aargau","Zürich","Graubünden","Wallis","Waadt","Tessin","Genf","Neuenburg","Thurgau","Schaffhausen","St. Gallen","Bern","Bündner Herrschaft","Luzerner Seetal","Lavaux");
            case "frankreich":case "france":return Arrays.asList("Bordeaux","Burgund","Champagne","Loire","Rhône","Elsass","Jura","Beaujolais","Languedoc","Roussillon","Provence","Savoie");
            case "italien":case "italy":case "italia":return Arrays.asList("Piemont","Toskana","Veneto","Südtirol","Trentino","Friaul","Sizilien","Apulien","Marken","Umbrien","Lombardei","Emilia-Romagna");
            case "deutschland":case "germany":return Arrays.asList("Mosel","Rheingau","Rheinhessen","Pfalz","Baden","Württemberg","Franken","Nahe","Ahr","Mittelrhein","Saale-Unstrut","Sachsen");
            case "osterreich":case "austria":return Arrays.asList("Wachau","Kamptal","Kremstal","Wagram","Weinviertel","Burgenland","Steiermark","Wien","Carnuntum");
            case "spanien":case "spain":return Arrays.asList("Rioja","Ribera del Duero","Priorat","Rías Baixas","Rueda","Penedès","Toro","Jerez","Navarra");
            case "portugal":return Arrays.asList("Douro","Dão","Alentejo","Vinho Verde","Bairrada","Madeira","Lisboa","Setúbal");
            case "sudafrika":case "south africa":return Arrays.asList("Stellenbosch","Walker Bay","Elgin","Swartland","Hemel-en-Aarde","Paarl","Franschhoek","Constantia","Robertson");
            case "usa":case "united states":return Arrays.asList("Kalifornien","Napa Valley","Sonoma County","Oregon","Willamette Valley","Washington");
            case "australien":case "australia":return Arrays.asList("Barossa Valley","McLaren Vale","Margaret River","Yarra Valley","Hunter Valley","Clare Valley","Eden Valley","Tasmanien");
            case "neuseeland":case "new zealand":return Arrays.asList("Marlborough","Central Otago","Hawke’s Bay","Martinborough","Waipara");
            case "argentinien":case "argentina":return Arrays.asList("Mendoza","Salta","Patagonien","Uco Valley");
            case "chile":return Arrays.asList("Maipo Valley","Colchagua Valley","Casablanca Valley","Aconcagua Valley");
            default:return Collections.emptyList();
        }
    }
    /** Prefixes first, then other substring matches, maintaining contextual order within each group. */
    static List<String> matching(List<String> source,String text){
        String q=key(text);ArrayList<String> starts=new ArrayList<>(),rest=new ArrayList<>();
        for(String s:source){
            String v=key(s);if(v.startsWith(q))starts.add(s);else if(v.contains(q))rest.add(s);
        }
        starts.addAll(rest);
        if(starts.isEmpty()&&q.length()>=5){
            String k=GrapeCatalog.key(q);int max=k.length()>=7?2:1;
            List<String> near=new ArrayList<>();
            for(String v:source){String candidate=GrapeCatalog.key(v);if(Math.abs(k.length()-candidate.length())<=max&&GrapeCatalog.distance(k,candidate)<=max)near.add(v);}
            near.sort(Comparator.comparingInt(v->GrapeCatalog.distance(k,GrapeCatalog.key(v))));starts.addAll(near);
        }
        return starts;
    }
    static String cleanGrapeInput(String text){
        return GrapeCatalog.clean(text);
    }
}
