// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Public search links, not a scraper or an automated pricing service. */
final class MarketSearch {
    private static String encode(String value) {
        try { return URLEncoder.encode(value,"UTF-8"); }
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    static String identity(String wine,String producer) {
        String n=wine.trim(), p=producer.trim();
        if(n.isEmpty())throw new IllegalArgumentException("Zuerst den Weinnamen eingeben.");
        if(p.isEmpty()||Bottle.normalize(n).contains(Bottle.normalize(p)))return n;
        if(Bottle.normalize(p).contains(Bottle.normalize(n)))return p;
        return p+" "+n;
    }
    static String google(String wine,String producer,Integer vintage,Integer ml) {
        String q=identity(wine,producer)+" "+(vintage==null?"NV":vintage)+" "+(ml==null?"":ml+" ml")+" Schweiz CHF Preis";
        return "https://www.google.ch/search?q="+encode(q);
    }
    static String wineSearcher(String wine,String producer,Integer vintage,boolean swiss) {
        return "https://www.wine-searcher.com/find/"+encode(identity(wine,producer).toLowerCase(Locale.ROOT))+
            "/"+(vintage==null?"NV":vintage)+"/"+(swiss?"ch":"europe")+"/chf";
    }
}
