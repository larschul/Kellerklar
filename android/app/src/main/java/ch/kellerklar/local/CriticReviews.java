// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.LinkedHashMap;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/** Review metadata is separate from personal notes and drinking windows. */
final class CriticReviews {
    static String clean(String raw) throws JSONException {
        if(raw==null||raw.trim().isEmpty())return "[]";
        if(raw.length()>40000)throw new IllegalArgumentException("Zu viele Kritikerangaben.");
        JSONArray input=new JSONArray(raw),out=new JSONArray();
        if(input.length()>20)throw new IllegalArgumentException("Maximal 20 Kritikerbewertungen pro Wein.");
        for(int i=0;i<input.length();i++){
            JSONObject r=input.getJSONObject(i);
            String reviewer=field(r,"critic",160),score=field(r,"score",60),note=field(r,"note",600),url=field(r,"url",1500);
            String published=field(r,"published",60);
            if(reviewer.isEmpty()||!url.matches("https?://[^\\s]+"))throw new IllegalArgumentException("Kritikername und vollständige Quellen-URL erforderlich.");
            Integer from=year(r,"from"),until=year(r,"until");
            if((from==null)!=(until==null)||from!=null&&from>until)throw new IllegalArgumentException("Kritiker-Trinkfenster ungültig.");
            if(score.isEmpty()&&note.isEmpty()&&from==null)throw new IllegalArgumentException("Kritikerbewertung ohne Angaben.");
            out.put(new JSONObject().put("critic",reviewer).put("score",score).put("note",note).put("url",url).put("published",published)
                .put("from",from==null?JSONObject.NULL:from).put("until",until==null?JSONObject.NULL:until));
        }
        return out.toString();
    }
    private static String field(JSONObject r,String key,int max) throws JSONException{
        String s=r.isNull(key)?"":r.optString(key,"").trim();
        if(s.length()>max)throw new IllegalArgumentException("Kritikerangabe zu lang: "+key);return s;
    }
    private static Integer year(JSONObject r,String field) throws JSONException{
        if(r.isNull(field)||!r.has(field))return null;return Bottle.year(r.get(field).toString());
    }
    static String merge(String old,String incoming) throws JSONException {
        LinkedHashMap<String,JSONObject> unique=new LinkedHashMap<>();
        for(String raw:new String[]{old,incoming}){
            JSONArray reviews=new JSONArray(clean(raw));
            for(int i=0;i<reviews.length();i++){
                JSONObject r=reviews.getJSONObject(i);
                String k=r.getString("critic").toLowerCase(Locale.ROOT)+"|"+r.getString("url")+"|"+r.getString("published");
                unique.put(k,r);
            }
        }
        return clean(new JSONArray(unique.values()).toString());
    }
    /** Average of explicit 100-point scores; range midpoints, plus signs ignored.
     * Other rating scales and awards are intentionally not converted. */
    static Double averageHundred(String raw) {
        try {
            JSONArray reviews=new JSONArray(clean(raw));double sum=0;int count=0;
            java.util.regex.Pattern pattern=java.util.regex.Pattern.compile(
                "^([0-9]{1,3}(?:[.,][0-9]+)?)(?:\\s*[-–—]\\s*([0-9]{1,3}(?:[.,][0-9]+)?))?\\+?\\s*(?:/\\s*100|Punkte|points)$",
                java.util.regex.Pattern.CASE_INSENSITIVE);
            for(int i=0;i<reviews.length();i++){
                String score=reviews.getJSONObject(i).getString("score").trim();
                java.util.regex.Matcher m=pattern.matcher(score);if(!m.matches())continue;
                double a=Double.parseDouble(m.group(1).replace(',','.'));
                double b=m.group(2)==null?a:Double.parseDouble(m.group(2).replace(',','.'));
                if(a<0||b<a||b>100)continue;sum+=(a+b)/2;count++;
            }
            return count==0?null:sum/count;
        }catch(Exception ignored){return null;}
    }
    static String firstScore(String raw) {
        try{JSONArray reviews=new JSONArray(clean(raw));for(int i=0;i<reviews.length();i++){String score=reviews.getJSONObject(i).getString("score");if(!score.isEmpty())return score;}}catch(Exception ignored){}
        return "";
    }
    static String compactScore(String raw) {
        try{
            JSONArray reviews=new JSONArray(clean(raw));
            for(int i=0;i<reviews.length();i++){
                JSONObject r=reviews.getJSONObject(i);String score=r.getString("score");
                if(!score.isEmpty())return r.getString("critic")+" "+score+(reviews.length()>1?" +"+(reviews.length()-1):"");
            }
        }catch(Exception ignored){}
        return "";
    }
    static String display(String raw,boolean detail) {
        try {
            JSONArray reviews=new JSONArray(clean(raw));StringBuilder b=new StringBuilder();
            for(int i=0;i<reviews.length();i++){
                JSONObject r=reviews.getJSONObject(i);if(i>0)b.append(detail?"\n\n":" · ");
                b.append(r.getString("critic"));
                if(!r.getString("score").isEmpty())b.append(" ").append(r.getString("score"));
                if(detail){
                    if(!r.isNull("from"))b.append("\nTrinkfenster: ").append(r.getInt("from")).append("–").append(r.getInt("until"));
                    if(!r.getString("note").isEmpty())b.append("\n").append(r.getString("note"));
                    if(!r.getString("published").isEmpty())b.append("\n").append(r.getString("published"));
                    b.append("\n").append(r.getString("url"));
                }
            }
            return b.toString();
        }catch(Exception e){return "Kritikerangaben nicht lesbar";}
    }
}
