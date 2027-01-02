// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import org.json.JSONObject;
import org.json.JSONException;

/** Import format for explicit, user-reviewed label analysis. Never guesses a vintage. */
final class WineLabelProposal {
    final String[] fields;
    final String source,uncertainty,drinkFrom,drinkUntil;
    WineLabelProposal(String[] fields,String source,String uncertainty){
        this(fields,source,uncertainty,"","");
    }
    WineLabelProposal(String[] fields,String source,String uncertainty,String drinkFrom,String drinkUntil){
        this.fields=fields.clone();
        for(int i:new int[]{0,1,3,4,5})this.fields[i]=i==3&&"USA".equalsIgnoreCase(this.fields[i])?"USA":Bottle.autofillTitle(this.fields[i]);
        this.fields[6]=Bottle.wineTypeSuggestion(this.fields[6]);this.source=source;this.uncertainty=uncertainty;this.drinkFrom=drinkFrom;this.drinkUntil=drinkUntil;
    }
    static String prompt(){
        return "Analysiere das Foto eines Weinetiketts für Kellerklar. Lies Weinname/Cuvée, Produzent, Jahrgang, Flaschengrösse, Land, Region, Rebsorten und Weintyp. "
            +"Unterscheide Produzent und Weinname. Jahrgang nur wenn aus dem Bild eindeutig (keine Gründungs- oder Abfülldaten). "
            +"Wenn nötig, recherchiere beim Produzenten oder in seriösen Weinquellen; verwende ausschliesslich bestätigte Angaben zum exakt identifizierten Wein und Jahrgang. "
            +"Rebsorten oder Herkunft nicht raten. Jahrgang und Flaschengrösse nicht aus einem anderen Wein ableiten. Land/Region/Weintyp deutsch, Namen original. Weintyp ausschliesslich Rotwein, Weisswein, Schaumwein, Rosé, Süsswein oder Portwein; ansonsten leer. "
            +"Bei unleserlichen/unsicheren Angaben leer lassen; Unsicherheit kurz nennen. Quellen-URL nur wenn wirklich verifiziert. "
            +"Antworte ausschliesslich in einem JSON-Codeblock nach diesem Schema: "
            +"{\"format\":\"kellerklar-label-v1\",\"name\":\"\",\"producer\":\"\",\"vintage\":null,\"bottleMl\":null,\"country\":\"\",\"region\":\"\",\"grapes\":\"\",\"wineType\":\"\",\"source\":\"\",\"uncertainty\":\"\"}.";
    }
    static String text(JSONObject o,String key,int max)throws JSONException{
        if(!o.has(key)||o.isNull(key))return "";
        Object v=o.get(key);if(!(v instanceof String))throw new IllegalArgumentException("Textfeld ungültig: "+key);
        String s=((String)v).trim();if(s.length()>max)throw new IllegalArgumentException("Feld zu lang: "+key);return s;
    }
    static String number(JSONObject o,String key)throws JSONException{
        if(!o.has(key)||o.isNull(key))return "";Object value=o.get(key);
        if(!(value instanceof Number)&&!(value instanceof String))throw new IllegalArgumentException("Zahl ungültig: "+key);
        return value.toString().trim();
    }
    static WineLabelProposal parse(String raw)throws JSONException{
        String s=raw.trim();if(s.startsWith("```")){int a=s.indexOf('\n'),z=s.lastIndexOf("```");if(a<0||z<=a)throw new IllegalArgumentException("Unvollständiger JSON-Codeblock.");s=s.substring(a+1,z).trim();}
        if(s.length()>16000)throw new IllegalArgumentException("Etikettenantwort zu lang.");
        JSONObject o=new JSONObject(s);if(!"kellerklar-label-v1".equals(o.optString("format")))throw new IllegalArgumentException("Kein Kellerklar-Etikettenformat.");
        String year=number(o,"vintage"),size=number(o,"bottleMl");Bottle.year(year);Bottle.volume(size);
        String[] fields={text(o,"name",250),text(o,"producer",250),year,text(o,"country",120),text(o,"region",180),
            text(o,"grapes",250),Bottle.wineTypeSuggestion(text(o,"wineType",80)),size};
        boolean any=false;for(String field:fields)any|=!field.isEmpty();if(!any)throw new IllegalArgumentException("Keine erkannten Weindaten vorhanden.");
        String source=text(o,"source",900);
        return new WineLabelProposal(fields,"ChatGPT-Fotoanalyse"+(source.isEmpty()?" (nicht extern belegt)":" · "+source),text(o,"uncertainty",800));
    }
}
