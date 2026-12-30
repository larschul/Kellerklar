// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import org.json.*;

/** Explicit opt-in exchange with the user's research assistant. Does not send network requests. */
final class PriceResearch {
    static LinkedHashMap<String,List<Bottle>> groups(List<Bottle> source,String cellar,boolean missingOnly){
        LinkedHashMap<String,List<Bottle>> result=new LinkedHashMap<>();
        for(Bottle b:source)if(!b.consumed&&!b.isPendingLabel()&&b.vintage!=null&&!Bottle.normalize(b.name).isEmpty()&&!Bottle.normalize(b.producer).isEmpty()&&Bottle.matchesValue(b.cellar,cellar))
            result.computeIfAbsent(ResearchKey.id(b),k->new ArrayList<>()).add(b);
        if(missingOnly)result.entrySet().removeIf(e->e.getValue().stream().allMatch(b->b.bottleMl!=null&&b.marketValueCents!=null&&!"[]".equals(b.criticReviews)&&b.drinkFrom!=null&&b.drinkUntil!=null));
        return result;
    }
    static String prompt(LinkedHashMap<String,List<Bottle>> groups,int limit) throws JSONException {
        JSONArray wines=new JSONArray();int count=0;
        for(Map.Entry<String,List<Bottle>> e:groups.entrySet()){
            if(count++>=limit)break;
            Bottle b=e.getValue().get(0);JSONObject item=new JSONObject();
            item.put("id",e.getKey()).put("name",b.name).put("producer",b.producer).put("country",b.country)
                .put("region",b.region).put("vintage",b.vintage==null?JSONObject.NULL:b.vintage).put("bottleMl",b.bottleMl==null?JSONObject.NULL:b.bottleMl);
            wines.put(item);
        }
        return "Recherchiere die folgenden genau bezeichneten Weine im Web. Prüfe Produzent, Cuvée, Jahrgang und bei Preis und Trinkfenster die Flaschengrösse. Kein anderer Jahrgang, keine Hochrechnung zwischen Formaten. Unklare Identität: Daten null/leer lassen. "
            +"Preise: CHF pro Flasche bei aktuell verfügbaren Schweizer Händlern, gleiches Format, ohne Versand. low = günstigstes belegtes Angebot, estimate = Median von mindestens zwei unabhängigen vergleichbaren Angeboten, sonst null. Bei unbekanntem Format beide null. source = Händler, Angebotsanzahl, vollständige URLs; date = Recherchedatum JJJJ-MM-TT. Keine Auktionen oder vergriffenen Angebote als vergleichbare Händlerpreise. "
            +"Kritiker: originaler Punktwert mit Originalskala (z. B. /100 oder /20), ohne Umrechnung. Nur exakt belegte Bewertung dieses Weins und Jahrgangs, kurze eigene Zusammenfassung statt übernommener Texte. url = genaue öffentliche Belegseite; from/until nur explizit veröffentlichte Trinkfenster. Keine Bezahlschranke umgehen. "
            +"Trinkfenster: window = möglichst eine veröffentlichte Empfehlung des Produzenten oder anerkannten Kritikers für exakt diesen Wein/Jahrgang/Format; kind=published. Falls keine konkrete Spanne publiziert wurde, nur bei substantiellen weinspezifischen, belegten Angaben zur Reife eine konservative Schätzung begründen und als kind=estimate kennzeichnen. Kein Fenster bloss aus Alter, Rebsorte oder Region ableiten. Bei unbekanntem Format keine formatspezifische Prognose erfinden. Wenn kein belastbarer Anhaltspunkt vorhanden ist, window=null. from/until sind die empfohlenen Jahre, nicht ein Verfallsdatum; keine unbelegte künstliche Präzision. "
            +"Jede Angabe benötigt echte Belege. Ungeklärtes bleibt null, keine erfundenen Bewertungen oder URLs. Gib für jede angefragte ID genau einen Eintrag zurück, auch wenn keine belastbaren Quellen auffindbar sind (low=null, estimate=null, critics=[], window=null). Liefere nur das JSON im Format:\n"
            +"{\"format\":\"kellerklar-price-research\",\"items\":[{\"id\":\"unveränderte ID\",\"low\":null,\"estimate\":null,\"source\":\"belegte Händler mit URL(s)\",\"date\":\"JJJJ-MM-TT\",\"critics\":[{\"critic\":\"Name/Publikation\",\"score\":\"Originalskala\",\"note\":\"kurze eigene Zusammenfassung\",\"from\":null,\"until\":null,\"published\":\"Datum/Jahr\",\"url\":\"exakte Beleg-URL\"}],\"window\":{\"from\":2027,\"until\":2035,\"kind\":\"published oder estimate\",\"source\":\"Quelle und Begründung\",\"url\":\"exakte Beleg-URL\"}}]}\n"
            +"Beispieljahre sind Platzhalter, nur recherchierte Daten ausgeben. Ohne Kritiker critics=[]; ohne Trinkfenster window=null.\n\nWeine:\n"+wines.toString(2);
    }
    static final class Proposal{
        final List<Bottle> group;final Bottle value;
        Proposal(List<Bottle> g,Bottle v){group=g;value=v;}
        String title(){
            Bottle b=group.get(0);StringBuilder out=new StringBuilder(b.name+" · "+b.producer+" · "+b.vintage+" · "+(b.bottleMl==null?"Format offen":b.bottleMl+" ml")+" ("+group.size()+" Fl.)");
            if(value.marketLowCents!=null||value.marketValueCents!=null)out.append("\nAngebot CHF ").append(value.marketLowCents==null?"—":Bottle.price(value.marketLowCents)).append(" | Schätzung CHF ").append(value.marketValueCents==null?"—":Bottle.price(value.marketValueCents)).append("\n").append(value.marketSource).append(" · ").append(value.marketAsOf);
            if(value.drinkFrom!=null)out.append("\nEmpfohlenes Trinkfenster: ").append(value.drinkFrom).append("–").append(value.drinkUntil).append("\n").append(value.drinkWindowEvidence);
            String reviews=CriticReviews.display(value.criticReviews,true);if(!reviews.isEmpty())out.append("\n").append(reviews);return out.toString();
        }
    }

    private static Long price(JSONObject o,String k) throws JSONException {
        if(!o.has(k))throw new IllegalArgumentException("Preisfeld fehlt: "+k);
        return o.isNull(k)?null:Bottle.cents(o.get(k).toString());
    }
    static final class Batch {
        final List<Proposal> proposals;
        final List<List<Bottle>> noResults;
        Batch(List<Proposal> proposals,List<List<Bottle>> noResults){this.proposals=proposals;this.noResults=noResults;}
    }
    static List<Proposal> parse(String raw,LinkedHashMap<String,List<Bottle>> groups) throws JSONException {
        return parseBatch(raw,groups).proposals;
    }
    static Batch parseBatch(String raw,LinkedHashMap<String,List<Bottle>> groups) throws JSONException {
        String s=raw.trim();
        if(s.startsWith("```")){int a=s.indexOf('\n'),z=s.lastIndexOf("```");if(a<0||z<=a)throw new IllegalArgumentException("Unvollständiger JSON-Codeblock.");s=s.substring(a+1,z).trim();}
        if(s.length()>150000)throw new IllegalArgumentException("Zu viele Vorschläge; in kleineren Gruppen importieren.");
        JSONObject root=new JSONObject(s);
        if(!"kellerklar-price-research".equals(root.optString("format")))throw new IllegalArgumentException("Kein Kellerklar-Rechercheformat.");
        JSONArray items=root.getJSONArray("items");if(items.length()>40)throw new IllegalArgumentException("Maximal 40 Vorschläge pro Import.");
        HashSet<String> seen=new HashSet<>();ArrayList<Proposal> result=new ArrayList<>();ArrayList<List<Bottle>> noResults=new ArrayList<>();
        for(int i=0;i<items.length();i++){
            JSONObject row=items.getJSONObject(i);String key=row.getString("id");
            if(!seen.add(key))throw new IllegalArgumentException("Doppelte Recherche-ID.");
            List<Bottle> group=groups.get(key);
            if(group==null)continue;
            Bottle b=group.get(0).additionalVintage(group.get(0).vintage);
            b.marketLowCents=price(row,"low");b.marketValueCents=price(row,"estimate");
            b.criticReviews=row.has("critics")&&!row.isNull("critics")?CriticReviews.clean(row.getJSONArray("critics").toString()):"[]";
            if(b.marketValueCents!=null&&(b.marketLowCents==null||b.marketLowCents>b.marketValueCents))
                throw new IllegalArgumentException("Marktschätzung benötigt einen plausiblen, belegten Angebotspreis.");
            if(b.marketLowCents!=null||b.marketValueCents!=null){
                b.marketSource=row.getString("source");b.marketAsOf=row.getString("date");
                if(!b.marketSource.matches("(?s).*https?://[^\\s]+.*"))throw new IllegalArgumentException("Mindestens eine Beleg-URL fehlt.");
            }
            if(row.has("window")&&!row.isNull("window")){
                JSONObject w=row.getJSONObject("window");
                if(b.bottleMl==null)throw new IllegalArgumentException("Trinkfenster erst nach Klärung des Flaschenformats übernehmen.");
                b.drinkFrom=Bottle.year(w.get("from").toString());b.drinkUntil=Bottle.year(w.get("until").toString());
                String kind=w.getString("kind"),source=w.getString("source").trim(),url=w.getString("url").trim();
                if(!("published".equals(kind)||"estimate".equals(kind))||source.isEmpty()||!url.matches("https?://[^\\s]+")||b.drinkFrom==null||b.drinkUntil==null||b.drinkFrom<b.vintage||b.drinkFrom>b.drinkUntil)
                    throw new IllegalArgumentException("Trinkfenster oder Beleg ungültig.");
                b.drinkWindowEvidence=("estimate".equals(kind)?"Schätzung (begründet): ":"Veröffentlichte Empfehlung: ")+source+" · "+url;
            }
            if(b.marketLowCents==null&&b.marketValueCents==null&&"[]".equals(b.criticReviews)&&b.drinkFrom==null){noResults.add(group);continue;}
            b.validate();result.add(new Proposal(group,b));
        }
        return new Batch(result,noResults);
    }
}
