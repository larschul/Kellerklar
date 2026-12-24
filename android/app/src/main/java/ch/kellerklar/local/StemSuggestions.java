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
        ArrayList<String> out=new ArrayList<>();
        for(Bottle b:bottles)out.add(field.apply(b));
        return unique(out);
    }
    static List<String> grapes(List<Bottle> bottles){
        ArrayList<String> out=new ArrayList<>();
        for(Bottle b:bottles)for(String part:b.grapes.split("[,;/+&]"))out.add(part);
        return unique(out);
    }
    static List<String> regions(List<Bottle> bottles,String country){
        ArrayList<String> preferred=new ArrayList<>(),all=new ArrayList<>();
        String search=key(country);
        for(Bottle b:bottles){
            all.add(b.region);
            if(!search.isEmpty()&&search.equals(key(b.country)))preferred.add(b.region);
        }
        List<String> result=unique(preferred); Set<String> known=new HashSet<>();
        for(String v:result)known.add(key(v));
        for(String v:unique(all))if(known.add(key(v)))result.add(v);
        return result;
    }
    /** Prefixes first, then other substring matches, maintaining contextual order within each group. */
    static List<String> matching(List<String> source,String text){
        String q=key(text);ArrayList<String> starts=new ArrayList<>(),rest=new ArrayList<>();
        for(String s:source){
            String v=key(s);if(v.startsWith(q))starts.add(s);else if(v.contains(q))rest.add(s);
        }
        starts.addAll(rest); return starts;
    }
    static String cleanGrapeInput(String text){
        return text.trim().replaceFirst("[,;]+\\s*$","").trim();
    }
}
