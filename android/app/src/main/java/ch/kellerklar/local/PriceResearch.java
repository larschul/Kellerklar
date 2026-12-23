// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import org.json.*;

/** Explicit opt-in exchange with the user's research assistant. Does not send network requests. */
final class PriceResearch {
    static LinkedHashMap<String,List<Bottle>> groups(List<Bottle> source,String cellar,boolean missingOnly){
        LinkedHashMap<String,List<Bottle>> result=new LinkedHashMap<>();
        for(Bottle b:source)if(!b.consumed&&b.bottleMl!=null&&Bottle.matchesValue(b.cellar,cellar))
            result.computeIfAbsent(ResearchKey.id(b),k->new ArrayList<>()).add(b);
        if(missingOnly)result.entrySet().removeIf(e->e.getValue().stream().allMatch(b->b.marketValueCents!=null&&b.marketLowCents!=null&&!"[]".equals(b.criticReviews)));
        return result;
    }
    static String prompt(LinkedHashMap<String,List<Bottle>> groups,int limit) throws JSONException {
        JSONArray wines=new JSONArray();int count=0;
        for(Map.Entry<String,List<Bottle>> e:groups.entrySet()){
            if(count++>=limit)break;
            Bottle b=e.getValue().get(0);JSONObject item=new JSONObject();
            item.put("id",e.getKey()).put("name",b.name).put("producer",b.producer).put("country",b.country)
                .put("region",b.region).put("vintage",b.vintage==null?JSONObject.NULL:b.vintage).put("bottleMl",b.bottleMl);
            wines.put(item);
        }
        return "Recherchiere die folgenden Weine und konkreten Jahrgänge im Web. Bevorzuge aktuell verfügbare Schweizer Händlerangebote in CHF; gleiche Flaschengrösse, gleiche Weinidentität, gleicher Jahrgang. Keine anderen Jahrgänge, Auktionen, Gebinde oder vergriffene Angebote als gleichwertig behandeln. Wenn keine belastbaren CHF-Angebote vorhanden sind, null zurückgeben, nicht raten. low = günstigster tatsächlich verifizierter Angebotspreis pro Flasche (CHF); estimate = Median aus mindestens zwei vergleichbaren CHF-Händlerangeboten, sonst null. Versand nicht einrechnen. source = kurze Begründung mit vollständigen http(s)-URLs und Anzahl passender Angebote; date = Recherchedatum JJJJ-MM-TT. Prüfe die Identität und kennzeichne unsichere Treffer als null. Antworte als JSON-Codeblock ohne zusätzliche Erläuterung im JSON. Schema: {\"format\":\"kellerklar-price-research\",\"items\":[{\"id\":\"unveränderte ID\",\"low\":null,\"estimate\":null,\"source\":\"Belege mit URL(s)\",\"date\":\"JJJJ-MM-TT\"}]}. Ergänze je Wein optional ein Array critics mit überprüfbaren, zum exakt gleichen Wein und Jahrgang gehörenden Bewertungen anerkannter Kritiker (z. B. Wine Advocate, Vinous, James Suckling, Decanter, Jancis Robinson). Je Objekt: critic (Name/Publikation), score (Originalskala samt /100 oder /20, keine Umrechnung), note (kurze eigene deutsche Zusammenfassung statt kopiertem Verkostungstext), from und until (nur explizite Trinkfenster, sonst beide null), published (Datum/Jahr, wenn bekannt), url (exakte öffentlich belegende Quellen-URL). Keine erfundenen Bewertungen, Notizen, Links oder Fenster, keine Umgehung von Bezahlschranken. Kann eine Angabe nicht verifiziert werden, leer lassen; unbekannte Kritikerliste = []. Ergänze critics als Feld direkt im jeweiligen items-Objekt. Keine erfundenen Preise oder Links.\n\nWeine:\n"+wines.toString(2);
    }
    static final class Proposal{
        final List<Bottle> group;final Bottle value;
        Proposal(List<Bottle> g,Bottle v){group=g;value=v;}
        String title(){
            Bottle b=group.get(0);return b.name+" · "+(b.vintage==null?"NV":b.vintage)+" · "+b.bottleMl+" ml ("+group.size()+" Fl.)\nAngebot CHF "+(value.marketLowCents==null?"—":Bottle.price(value.marketLowCents))+" | Schätzung CHF "+(value.marketValueCents==null?"—":Bottle.price(value.marketValueCents))+"\n"+value.marketSource+" · "+value.marketAsOf+(CriticReviews.display(value.criticReviews,true).isEmpty()?"":"\n"+CriticReviews.display(value.criticReviews,true));
        }
    }
    private static Long price(JSONObject o,String k) throws JSONException {
        if(!o.has(k))throw new IllegalArgumentException("Preisfeld fehlt: "+k);
        return o.isNull(k)?null:Bottle.cents(o.get(k).toString());
    }
    static List<Proposal> parse(String raw,LinkedHashMap<String,List<Bottle>> groups) throws JSONException {
        String s=raw.trim();
        if(s.startsWith("```")){int a=s.indexOf('\n'),z=s.lastIndexOf("```");if(a<0||z<=a)throw new IllegalArgumentException("Unvollständiger JSON-Codeblock.");s=s.substring(a+1,z).trim();}
        if(s.length()>150000)throw new IllegalArgumentException("Zu viele Vorschläge; in kleineren Gruppen importieren.");
        JSONObject root=new JSONObject(s);
        if(!"kellerklar-price-research".equals(root.optString("format")))throw new IllegalArgumentException("Kein Kellerklar-Rechercheformat.");
        JSONArray items=root.getJSONArray("items");if(items.length()>40)throw new IllegalArgumentException("Maximal 40 Vorschläge pro Import.");
        HashSet<String> seen=new HashSet<>();ArrayList<Proposal> result=new ArrayList<>();
        for(int i=0;i<items.length();i++){
            JSONObject row=items.getJSONObject(i);String key=row.getString("id");
            if(!seen.add(key))throw new IllegalArgumentException("Doppelte Recherche-ID.");
            List<Bottle> group=groups.get(key);
            if(group==null)continue;
            Bottle b=group.get(0).additionalVintage(group.get(0).vintage);
            b.marketLowCents=price(row,"low");b.marketValueCents=price(row,"estimate");
            b.criticReviews=row.has("critics")&&!row.isNull("critics")?CriticReviews.clean(row.getJSONArray("critics").toString()):"[]";
            if(b.marketLowCents==null&&b.marketValueCents==null&&"[]".equals(b.criticReviews))continue;
            if(b.marketLowCents!=null||b.marketValueCents!=null){
                b.marketSource=row.getString("source");b.marketAsOf=row.getString("date");
                if(!b.marketSource.matches("(?s).*https?://[^\\s]+.*"))throw new IllegalArgumentException("Mindestens eine Beleg-URL fehlt.");
            }
            b.validate();result.add(new Proposal(group,b));
        }
        return result;
    }
}
