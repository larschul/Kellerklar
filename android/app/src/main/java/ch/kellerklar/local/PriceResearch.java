// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import org.json.*;

/** Explicit opt-in exchange with the user's research assistant. Does not send network requests. */
final class PriceResearch {
    // Export remains a small research assignment; the result import can contain a complete cellar.
    static final int MAX_IMPORT_CHARS=4_000_000, MAX_IMPORT_ITEMS=2_000;

    static final class Coverage {
        int total, any, complete, critics, windows, references, estimates, anyPrice;
        static Coverage of(LinkedHashMap<String,List<Bottle>> groups) {
            Coverage c=new Coverage();c.total=groups.size();
            for(List<Bottle> group:groups.values()){
                boolean critic=true,window=true,reference=true,estimate=true,price=true,any=false;
                for(Bottle b:group){
                    boolean bc=b.criticReviews!=null&&!b.criticReviews.trim().isEmpty()&&!"[]".equals(b.criticReviews);
                    boolean bw=b.drinkFrom!=null&&b.drinkUntil!=null;
                    boolean br=b.marketLowCents!=null;
                    boolean be=b.marketValueCents!=null;
                    critic&=bc;window&=bw;reference&=br;estimate&=be;price&=br||be;any|=bc||bw||br||be;
                }
                if(critic)c.critics++;if(window)c.windows++;if(reference)c.references++;if(estimate)c.estimates++;if(price)c.anyPrice++;
                if(critic&&window&&estimate)c.complete++;if(any)c.any++;
            }
            return c;
        }
    }

    /** The same non-destructive merge is used for preview and transaction; reimports are idempotent. */
    static final class Change {
        final boolean market,window;final String reviews;
        Change(boolean m,boolean w,String r){market=m;window=w;reviews=r;}
        boolean any(){return market||window||reviews!=null;}
    }
    static Change changes(Bottle old,Bottle incoming) throws JSONException {
        boolean hasIncomingMarket=incoming.marketValueCents!=null||incoming.marketLowCents!=null;
        boolean newerOrSame=old.marketAsOf==null||old.marketAsOf.isEmpty()||incoming.marketAsOf.compareTo(old.marketAsOf)>=0;
        boolean market=hasIncomingMarket&&newerOrSame
            &&(incoming.marketValueCents!=null||old.marketValueCents==null)
            &&(!Objects.equals(old.marketLowCents,incoming.marketLowCents)||!Objects.equals(old.marketValueCents,incoming.marketValueCents)
                ||!Objects.equals(old.marketSource,incoming.marketSource)||!Objects.equals(old.marketAsOf,incoming.marketAsOf));
        boolean window=incoming.drinkFrom!=null&&incoming.drinkUntil!=null&&!incoming.drinkWindowEvidence.isEmpty()
            &&old.drinkFrom==null&&old.drinkUntil==null;
        String reviews=null;
        if(!"[]".equals(incoming.criticReviews)){
            String cleaned=CriticReviews.clean(old.criticReviews);
            String merged=CriticReviews.merge(cleaned,incoming.criticReviews);
            if(!cleaned.equals(merged))reviews=merged;
        }
        return new Change(market,window,reviews);
    }
    static LinkedHashMap<String,List<Bottle>> groups(List<Bottle> source,String cellar,boolean missingOnly){
        LinkedHashMap<String,List<Bottle>> result=new LinkedHashMap<>();
        for(Bottle b:source)if(!b.consumed&&!b.isPendingLabel()&&b.vintage!=null&&!Bottle.normalize(b.name).isEmpty()&&!Bottle.normalize(b.producer).isEmpty()&&Bottle.matchesValue(b.cellar,cellar))
            result.computeIfAbsent(ResearchKey.id(b),k->new ArrayList<>()).add(b);
        if(missingOnly)result.entrySet().removeIf(e->e.getValue().stream().allMatch(b->b.bottleMl!=null&&b.marketValueCents!=null&&!"[]".equals(b.criticReviews)&&b.drinkFrom!=null&&b.drinkUntil!=null));
        return result;
    }
    static LinkedHashMap<String,List<Bottle>> priceGroups(List<Bottle> source,String cellar){
        LinkedHashMap<String,List<Bottle>> result=groups(source,cellar,false);
        result.entrySet().removeIf(e->e.getValue().get(0).bottleMl==null||e.getValue().stream().allMatch(b->b.marketValueCents!=null));
        return result;
    }
    static String prompt(LinkedHashMap<String,List<Bottle>> groups,int limit) throws JSONException {return prompt(groups,limit,false);}
    static String prompt(LinkedHashMap<String,List<Bottle>> groups,int limit,boolean priceFocus) throws JSONException {
        JSONArray wines=new JSONArray();int count=0;
        for(Map.Entry<String,List<Bottle>> e:groups.entrySet()){
            if(count++>=limit)break;
            Bottle b=e.getValue().get(0);JSONObject item=new JSONObject();
            item.put("id",e.getKey()).put("name",b.name).put("producer",b.producer).put("country",b.country)
                .put("region",b.region).put("vintage",b.vintage==null?JSONObject.NULL:b.vintage).put("bottleMl",b.bottleMl==null?JSONObject.NULL:b.bottleMl);
            wines.put(item);
        }
        String instructions="Recherchiere die folgenden genau bezeichneten Weine im Web. Prüfe Produzent, Cuvée, Jahrgang und bei Preis und Trinkfenster die Flaschengrösse. Kein anderer Jahrgang, keine Hochrechnung zwischen Formaten. Unklare Identität: Daten null/leer lassen. "
            +"Preise: CHF pro Flasche beim exakt gleichen Jahrgang und Format, aktuell verfügbar, ohne Versand. Schweizer Händler bevorzugen; falls nicht ausreichend, auch seriöse internationale Händler suchen. Angebote verschiedener Währungen nur mit belegtem CHF-Wechselkurs samt Datum und Quelle umrechnen; Inland/Import, Steuerbasis und Originalwährung dokumentieren, nur vergleichbare Preise gemeinsam auswerten. low = günstigstes belegtes vergleichbares Angebot (auch bei nur einem Treffer), estimate = Median von mindestens zwei unabhängigen vergleichbaren Angeboten, sonst null. Bei unbekanntem Format beide null. source = Händler, Angebotsanzahl, Preise, Region/Währung und vollständige URLs; date = Recherchedatum JJJJ-MM-TT. Auktionen, alte oder vergriffene Angebote nicht als aktuelle Händlerpreise verwenden. "
            +"Kritiker: originaler Punktwert mit Originalskala (z. B. /100 oder /20), ohne Umrechnung. Nur exakt belegte Bewertung dieses Weins und Jahrgangs, kurze eigene Zusammenfassung statt übernommener Texte. url = genaue öffentliche Belegseite; from/until nur explizit veröffentlichte Trinkfenster. Keine Bezahlschranke umgehen. "
            +"Trinkfenster: window = möglichst eine veröffentlichte Empfehlung des Produzenten oder anerkannten Kritikers für exakt diesen Wein/Jahrgang/Format; kind=published. Falls keine konkrete Spanne publiziert wurde, nur bei substantiellen weinspezifischen, belegten Angaben zur Reife eine konservative Schätzung begründen und als kind=estimate kennzeichnen. Kein Fenster bloss aus Alter, Rebsorte oder Region ableiten. Bei unbekanntem Format keine formatspezifische Prognose erfinden. Wenn kein belastbarer Anhaltspunkt vorhanden ist, window=null. from/until sind die empfohlenen Jahre, nicht ein Verfallsdatum; keine unbelegte künstliche Präzision. "
            +"Jede Angabe benötigt echte Belege. Ungeklärtes bleibt null, keine erfundenen Bewertungen oder URLs. Gib für jede angefragte ID genau einen Eintrag zurück, auch wenn keine belastbaren Quellen auffindbar sind (low=null, estimate=null, critics=[], window=null). Liefere nur das JSON im Format:\n"
            +"{\"format\":\"kellerklar-price-research\",\"items\":[{\"id\":\"unveränderte ID\",\"low\":null,\"estimate\":null,\"source\":\"belegte Händler mit URL(s)\",\"date\":\"JJJJ-MM-TT\",\"critics\":[{\"critic\":\"Name/Publikation\",\"score\":\"Originalskala\",\"note\":\"kurze eigene Zusammenfassung\",\"from\":null,\"until\":null,\"published\":\"Datum/Jahr\",\"url\":\"exakte Beleg-URL\"}],\"window\":{\"from\":2027,\"until\":2035,\"kind\":\"published oder estimate\",\"source\":\"Quelle und Begründung\",\"url\":\"exakte Beleg-URL\"}}]}\n"
            +"Beispieljahre sind Platzhalter, nur recherchierte Daten ausgeben. Ohne Kritiker critics=[]; ohne Trinkfenster window=null.\n\nWeine:\n"+wines.toString(2);
        if(priceFocus)instructions="FOKUS: Ausschliesslich aktuelle Preisrecherche. Suche mindestens zwei genaue Händlerangebote, falls vorhanden; unnötige Kritiker- und Trinkfensterrecherche auslassen (critics=[], window=null). Ergänze im Wurzelobjekt focus=price als JSON-String. "+instructions;
        return instructions;
    }
    static final class Proposal{
        final List<Bottle> group;final Bottle value;
        Proposal(List<Bottle> g,Bottle v){group=g;value=v;}
        String identity(){
            Bottle b=group.get(0);return b.name+" · "+b.producer+" · "+b.vintage+" · "+(b.bottleMl==null?"Format offen":b.bottleMl+" ml")+" ("+group.size()+" Fl.)";
        }
        String title(){
            StringBuilder out=new StringBuilder(identity());
            if(value.marketLowCents!=null||value.marketValueCents!=null)out.append("\nPreisreferenz CHF ").append(value.marketLowCents==null?"—":Bottle.price(value.marketLowCents)).append(" | Schätzung CHF ").append(value.marketValueCents==null?"—":Bottle.price(value.marketValueCents)).append("\n").append(value.marketSource).append(" · ").append(value.marketAsOf);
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
        final int total, unmatched;final boolean priceFocus;
        Batch(List<Proposal> proposals,List<List<Bottle>> noResults,int total,int unmatched,boolean priceFocus){
            this.proposals=proposals;this.noResults=noResults;this.total=total;this.unmatched=unmatched;this.priceFocus=priceFocus;
        }
    }
    static final class ImportTarget {
        final String cellar;final Batch batch;
        ImportTarget(String cellar,Batch batch){this.cellar=cellar;this.batch=batch;}
    }
    /** Only suggest a different scope when the preferred cellar has no matches and all matches
        belong to exactly one other cellar. An explicit confirmation is still required. */
    static ImportTarget resolveImportTarget(String raw,List<Bottle> stock,String preferred) throws JSONException {
        Batch batch=parseBatch(raw,groups(stock,preferred,false));
        if(preferred==null||batch.total==0||batch.unmatched<batch.total)return new ImportTarget(preferred,batch);
        Batch all=parseBatch(raw,groups(stock,null,false));
        TreeSet<String> scopes=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Proposal p:all.proposals)for(Bottle b:p.group)scopes.add(b.cellar);
        for(List<Bottle> group:all.noResults)for(Bottle b:group)scopes.add(b.cellar);
        if(scopes.size()==1){
            String target=scopes.first();return new ImportTarget(target,parseBatch(raw,groups(stock,target,false)));
        }
        return new ImportTarget(preferred,batch);
    }
    static List<Proposal> parse(String raw,LinkedHashMap<String,List<Bottle>> groups) throws JSONException {
        return parseBatch(raw,groups).proposals;
    }
    static Batch parseBatch(String raw,LinkedHashMap<String,List<Bottle>> groups) throws JSONException {
        if(raw==null||raw.length()>MAX_IMPORT_CHARS)throw new IllegalArgumentException("Recherchedatei zu gross (max. 4 Mio. Zeichen).");
        String s=raw.trim();
        if(s.startsWith("\uFEFF"))s=s.substring(1).trim();
        if(s.startsWith("```")){int a=s.indexOf('\n'),z=s.lastIndexOf("```");if(a<0||z<=a)throw new IllegalArgumentException("Unvollständiger JSON-Codeblock.");s=s.substring(a+1,z).trim();}

        JSONObject root=new JSONObject(s);
        if(!"kellerklar-price-research".equals(root.optString("format")))throw new IllegalArgumentException("Kein Kellerklar-Rechercheformat.");
        JSONArray items=root.getJSONArray("items");if(items.length()>MAX_IMPORT_ITEMS)throw new IllegalArgumentException("Maximal "+MAX_IMPORT_ITEMS+" Weinpositionen pro Import.");
        int unmatched=0;
        HashSet<String> seen=new HashSet<>();ArrayList<Proposal> result=new ArrayList<>();ArrayList<List<Bottle>> noResults=new ArrayList<>();
        for(int i=0;i<items.length();i++){
            JSONObject row=items.getJSONObject(i);String key=row.getString("id");
            if(!key.matches("[0-9a-f]{32}"))throw new IllegalArgumentException("Ungültige Recherche-ID in Position "+(i+1)+".");
            if(!seen.add(key))throw new IllegalArgumentException("Doppelte Recherche-ID.");
            List<Bottle> group=groups.get(key);
            if(group==null){unmatched++;continue;}
            try {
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
            }catch(IllegalArgumentException|JSONException ex){
                Bottle exemplar=group.get(0);
                throw new IllegalArgumentException("Position "+(i+1)+" · "+exemplar.name+" "+exemplar.vintage+": "+ex.getMessage(),ex);
            }
        }
        return new Batch(result,noResults,items.length(),unmatched,"price".equals(root.optString("focus")));
    }
}
