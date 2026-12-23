// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import org.json.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** User-initiated, keyless search. Only the text query or selected ELID is sent. */
final class ElidCatalog {
    static final String BASE="https://elid.wine/api/v1";
    static final String ATTRIBUTION="Wine data powered by ELID.wine · CC BY 4.0";
    static final class Candidate {
        final String id,name,producer;
        final double score,producerScore,nameScore;
        Candidate(String id,String name,String producer,double score,double producerScore,double nameScore){this.id=id;this.name=name;this.producer=producer;this.score=score;this.producerScore=producerScore;this.nameScore=nameScore;}
        String label(){return name+(producer.isEmpty()||name.contains(producer)?"":" · "+producer)+"\nTrefferwert "+String.format(Locale.ROOT,"%.2f",score)+(score<0.75?" · unsicher":"");}
    }
    private static String limited(JSONObject o,String key,int limit)throws JSONException{
        String value=o.isNull(key)?"":o.optString(key,"").trim();return value.length()<=limit?value:"";
    }
    static List<Candidate> parseMatches(String json)throws JSONException{
        JSONArray rows=new JSONObject(json).getJSONArray("data");ArrayList<Candidate> result=new ArrayList<>();
        for(int i=0;i<rows.length()&&result.size()<5;i++){
            JSONObject o=rows.getJSONObject(i);String id=limited(o,"elid",80);
            if(!id.matches("[A-Za-z0-9-]+"))continue;
            String name=limited(o,"display_name",250),producer=limited(o,"producer_name",250);
            if(name.isEmpty())name=limited(o,"wine",250);if(name.isEmpty())continue;
            result.add(new Candidate(id,name,producer,o.optDouble("score",0),o.optDouble("producer_score",0),o.optDouble("name_score",0)));
        }return result;
    }
    static WineLabelProposal parseWine(String json,String id,String knownYear)throws JSONException{
        JSONObject o=new JSONObject(json).getJSONObject("data");
        if(!id.equals(o.optString("elid"))||!id.matches("[A-Za-z0-9-]+"))throw new IllegalArgumentException("Falsche Weinidentität in der Antwort.");
        String name=limited(o,"wine",250),producer=limited(o,"producer_name",250);
        if(name.isEmpty())name=limited(o,"display_name",250);
        String country=limited(o,"country",120),region=limited(o,"region",180);
        String countryDE=LabelScan.countryName(country);if(!countryDE.isEmpty())country=countryDE;
        if(region.isEmpty())region=limited(o,"sub_region",180);
        String regionDE=LabelScan.regionName(region);if(!regionDE.isEmpty())region=regionDE;
        String colour=limited(o,"colour",80),type=limited(o,"type",80),sub=limited(o,"sub_type",80);
        String style=wineType(type,colour,sub);
        String grapes="";String[] window={"",""};if(!knownYear.trim().isEmpty()){
            Integer year=Bottle.year(knownYear);JSONArray facts=o.optJSONArray("facts");if(year!=null&&facts!=null)for(int i=0;i<facts.length();i++){
                JSONObject f=facts.optJSONObject(i);if(f!=null&&year.toString().equals(f.optString("vintage"))){grapes=limited(f,"variety_blend",250);window=explicitWindow(limited(f,"drinking_window",120),year);break;}
            }
        }
        return new WineLabelProposal(new String[]{name,producer,"",country,region,grapes,style,""},
            ATTRIBUTION+" · "+BASE+"/wines/"+id,
            "Der Katalog ordnet die Weinidentität zu. Jahrgang und Flaschengrösse bitte am Etikett prüfen. Rebsorten werden nur übernommen, wenn Fakten zum eingegebenen Jahrgang vorliegen.",window[0],window[1]);
    }
    static String[] explicitWindow(String text,int vintage){
        // Only an explicit two-year range; no inferred duration or ambiguous prose.
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^\\s*(19[0-9]{2}|20[0-9]{2}|21[0-9]{2})\\s*(?:[-–—]|bis|to)\\s*(19[0-9]{2}|20[0-9]{2}|21[0-9]{2})\\s*$").matcher(text);
        if(m.matches()){
            int a=Integer.parseInt(m.group(1)),b=Integer.parseInt(m.group(2));
            if(a>=vintage&&b>=a)return new String[]{m.group(1),m.group(2)};
        }
        return new String[]{"",""};
    }
    private static String wineType(String type,String colour,String sub){
        String all=(type+" "+colour+" "+sub).toLowerCase(Locale.ROOT);
        if(all.matches(".*\\b(port|porto|portwein)\\b.*"))return "Portwein";if(all.contains("sparkling"))return "Schaumwein";if(all.contains("fortified"))return "";
        if(all.contains("sweet"))return "Süsswein";if(all.contains("rosé")||all.contains("rose"))return "Rosé";
        if(all.contains("orange"))return "";if(all.contains("red"))return "Rotwein";if(all.contains("white"))return "Weisswein";
        return "";
    }
    static List<Candidate> search(String query)throws Exception{
        String q=query.trim();if(q.isEmpty()||q.length()>500)throw new IllegalArgumentException("Weinbezeichnung (1–500 Zeichen) eingeben.");
        return parseMatches(request("/match",new JSONObject().put("raw",q).put("top_n",5)));
    }
    static WineLabelProposal wine(String id,String knownYear)throws Exception{
        if(id==null||!id.matches("[A-Za-z0-9-]{1,80}"))throw new IllegalArgumentException("Ungültige Wein-ID.");
        return parseWine(request("/wines/"+id,null),id,knownYear);
    }
    private static String request(String path,JSONObject payload)throws Exception{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(BASE+path).openConnection();
        connection.setConnectTimeout(10000);connection.setReadTimeout(12000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("User-Agent","Kellerklar/0.15 (+https://github.com/larschul/Kellerklar)");
        try{
            if(payload!=null){byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);connection.setRequestMethod("POST");
                connection.setDoOutput(true);connection.setRequestProperty("Content-Type","application/json");connection.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=connection.getOutputStream()){out.write(bytes);}}
            int status=connection.getResponseCode();
            if(status==429)throw new IOException("ELID-Fair-Use-Limit erreicht. Später nochmals versuchen.");
            if(status!=200)throw new IOException("ELID-Weindatenbank derzeit nicht verfügbar (HTTP "+status+").");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>2000000)throw new IOException("Antwort der Weindatenbank zu gross.");out.write(buffer,0,n);}
                return out.toString("UTF-8");
            }
        }finally{connection.disconnect();}
    }
}
