// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.text.Normalizer;
import java.util.*;

/** Offline varietal vocabulary. Only explicit aliases merge; typos are proposals. */
final class GrapeCatalog {
    private static final Map<String,String> aliasToCanonical=new LinkedHashMap<>();
    private static final Map<String,List<String>> aliases=new LinkedHashMap<>();
    static {
        add("Pinot Noir","Blauburgunder","Spätburgunder","Spaetburgunder","Blauer Burgunder","Pinot Nero");
        add("Pinot Blanc","Weissburgunder","Weißburgunder","Weisser Burgunder","Weißer Burgunder","Pinot Bianco");
        add("Pinot Gris","Grauburgunder","Ruländer","Rulaender","Pinot Grigio");
        add("Pinot Meunier","Schwarzriesling","Müllerrebe","Meunier");
        add("Frühburgunder","Pinot Noir Précoce");
        add("Chardonnay");add("Sauvignon Blanc","Fumé Blanc");add("Riesling","Weisser Riesling","Rheinriesling");
        add("Müller-Thurgau","Riesling-Sylvaner","Riesling-Silvaner","Rivaner","Mueller-Thurgau");
        add("Chasselas","Gutedel","Fendant");add("Silvaner","Sylvaner","Grüner Silvaner");
        add("Gewürztraminer","Gewuerztraminer");add("Traminer");add("Savagnin Blanc","Savagnin","Heida","Païen");
        add("Syrah","Shiraz");add("Grenache Noir","Garnacha Tinta","Cannonau");add("Grenache Blanc","Garnacha Blanca");
        add("Cabernet Sauvignon");add("Cabernet Franc");add("Cabernet Dorsa");add("Cabernet Jura");add("Cabernet Cortis");
        add("Merlot");add("Malbec","Côt");add("Carménère","Carmenere");add("Petit Verdot");
        add("Tempranillo","Tinta Roriz","Aragonez");add("Sangiovese","Brunello","Prugnolo Gentile");add("Nebbiolo","Spanna");
        add("Barbera");add("Dolcetto");add("Montepulciano");add("Corvina");add("Rondinella");add("Nero d’Avola");
        add("Aglianico");add("Primitivo","Zinfandel");add("Mourvèdre","Monastrell","Mataro");add("Carignan","Cariñena","Mazuelo");
        add("Cinsault");add("Gamay","Gamay Noir");add("Gamaret");add("Garanoir");add("Zweigelt","Rotburger");
        add("Blaufränkisch","Lemberger","Kékfrankos");add("St. Laurent","Sankt Laurent");add("Portugieser");
        add("Touriga Nacional");add("Touriga Franca");add("Tinta Barroca");add("Baga");
        add("Grüner Veltliner","Gruener Veltliner");add("Welschriesling");add("Furmint");add("Hárslevelű");
        add("Chenin Blanc");add("Sémillon","Semillon");add("Viognier");add("Marsanne");add("Roussanne");
        add("Aligoté");add("Muscat Blanc à Petits Grains","Gelber Muskateller","Moscato Bianco");
        add("Muscat Ottonel");add("Muscadelle");add("Colombard");add("Ugni Blanc","Trebbiano Toscano");
        add("Albariño","Alvarinho");add("Verdejo");add("Godello");add("Macabeo","Viura");
        add("Xarel·lo");add("Parellada");add("Palomino Fino");add("Pedro Ximénez");
        add("Vermentino","Rolle");add("Garganega");add("Glera");add("Cortese");add("Arneis");add("Fiano");add("Greco");
        add("Verdicchio");add("Pecorino");add("Assyrtiko");add("Moschofilero");
        add("Amigne");add("Petite Arvine");add("Humagne Rouge");add("Humagne Blanche");add("Cornalin");add("Completer");
        add("Solaris");add("Johanniter");add("Muscaris");add("Sauvignac");add("Souvignier Gris");add("Bronner");
        add("Regent");add("Divico");add("Divona");add("Rondo");add("Prior");add("Maréchal Foch");add("CAL1-28");
    }
    private static void add(String canonical,String... variants){
        if(aliasToCanonical.containsKey(key(canonical)))return;
        List<String> names=new ArrayList<>();names.add(canonical);names.addAll(Arrays.asList(variants));
        aliases.put(canonical,Collections.unmodifiableList(names));
        for(String name:names)aliasToCanonical.putIfAbsent(key(name),canonical);
    }
    static String fold(String value){
        return Normalizer.normalize(value==null?"":value.trim(),Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace("ß","ss");
    }
    static String key(String value){return fold(value).replaceAll("[^\\p{L}\\p{N}]","");}
    static String canonical(String value){
        String v=value==null?"":value.trim();return aliasToCanonical.getOrDefault(key(v),v);
    }
    static boolean known(String value){return aliasToCanonical.containsKey(key(value));}
    private static String[] parts(String raw){return (raw==null?"":raw).split("[,;/+&]");}
    static List<String> varieties(String raw){
        Map<String,String> out=new LinkedHashMap<>();
        for(String part:parts(raw)){String v=canonical(part);if(!v.isEmpty())out.putIfAbsent(key(v),v);}
        return new ArrayList<>(out.values());
    }
    static String clean(String raw){return String.join(", ",varieties(raw));}
    static String identity(String raw){
        TreeSet<String> keys=new TreeSet<>();for(String v:varieties(raw))keys.add(key(v));return String.join(",",keys);
    }
    static String searchable(String raw){
        StringBuilder out=new StringBuilder();
        for(String v:varieties(raw)){
            out.append(' ').append(v);
            for(String a:aliases.getOrDefault(v,Collections.emptyList()))out.append(' ').append(a);
        }
        return out.toString();
    }
    static boolean matches(String raw,String filter){
        if(filter==null)return true;
        List<String> values=varieties(raw);if(filter.trim().isEmpty())return values.isEmpty();
        Set<String> keys=new HashSet<>();for(String v:values)keys.add(key(v));
        List<String> wanted=varieties(filter);if(wanted.isEmpty())return false;
        for(String v:wanted)if(!keys.contains(key(v)))return false;
        return true;
    }
    /** Damerau-Levenshtein distance. Adjacent transposition counts as one edit. */
    static int distance(String a,String b){
        int[][] d=new int[a.length()+1][b.length()+1];
        for(int i=0;i<=a.length();i++)d[i][0]=i;
        for(int j=0;j<=b.length();j++)d[0][j]=j;
        for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++){
            d[i][j]=Math.min(Math.min(d[i-1][j]+1,d[i][j-1]+1),d[i-1][j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
            if(i>1&&j>1&&a.charAt(i-1)==b.charAt(j-2)&&a.charAt(i-2)==b.charAt(j-1))d[i][j]=Math.min(d[i][j],d[i-2][j-2]+1);
        }
        return d[a.length()][b.length()];
    }
    private static int maxDistance(String q){return q.length()>=7?2:q.length()>=5?1:0;}
    private static int closest(String q,List<String> names){
        int best=Integer.MAX_VALUE;for(String name:names){
            String v=key(name);if(Math.abs(q.length()-v.length())>maxDistance(q))continue;
            best=Math.min(best,distance(q,v));
        }return best;
    }
    /** Propose, never silently resolve, a unique near match. */
    static String correction(String value){
        String q=key(value);int max=maxDistance(q);
        if(max==0||known(value))return null;
        String winner=null;int best=max+1;boolean tied=false;
        for(Map.Entry<String,List<String>> entry:aliases.entrySet()){
            int n=closest(q,entry.getValue());
            if(n<best){best=n;winner=entry.getKey();tied=false;}
            else if(n==best&&n<=max)tied=true;
        }
        return winner!=null&&!tied&&best<=max?winner:null;
    }
    static Map<String,String> corrections(String raw){
        Map<String,String> out=new LinkedHashMap<>();
        for(String part:parts(raw)){String v=part.trim();String proposal=correction(v);if(proposal!=null)out.put(v,proposal);}
        return out;
    }
    static String corrected(String raw){
        List<String> out=new ArrayList<>();
        for(String part:parts(raw)){String v=part.trim();String proposal=correction(v);out.add(proposal==null?v:proposal);}
        return clean(String.join(", ",out));
    }
    static List<String> suggestions(List<String> stored,String query){
        LinkedHashMap<String,String> all=new LinkedHashMap<>();
        for(String v:stored){String c=canonical(v);if(!c.isEmpty())all.putIfAbsent(key(c),c);}
        ArrayList<String> dictionary=new ArrayList<>(aliases.keySet());dictionary.sort(String.CASE_INSENSITIVE_ORDER);
        for(String c:dictionary)all.putIfAbsent(key(c),c);
        String q=key(query);if(q.isEmpty())return new ArrayList<>(all.values());
        Map<String,Integer> rank=new LinkedHashMap<>();
        for(String c:all.values()){
            List<String> names=aliases.getOrDefault(c,Collections.singletonList(c));
            int score=99;
            for(String n:names){String k=key(n);if(k.equals(q))score=Math.min(score,0);
                else if(k.startsWith(q))score=Math.min(score,10);else if(k.contains(q))score=Math.min(score,20);}
            if(score==99&&maxDistance(q)>0){int n=closest(q,names);if(n<=maxDistance(q))score=30+n;}
            if(score<99)rank.put(c,score);
        }
        String correction=correction(query);
        if(correction!=null)rank.put(correction,-1);
        List<String> out=new ArrayList<>(rank.keySet());out.sort(Comparator.comparingInt(rank::get));
        return out;
    }
}
