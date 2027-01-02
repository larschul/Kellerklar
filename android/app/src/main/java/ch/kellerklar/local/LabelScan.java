// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.regex.*;

/** Conservative, local suggestions from OCR. All values require user confirmation. */
final class LabelScan {
    final List<String> lines;
    final String year, country, region, grapes, wineType, bottleMl, query, raw;
    private static final Pattern YEAR = Pattern.compile("(?<![0-9])(?:19[0-9]{2}|20[0-9]{2})(?![0-9])");
    private static final String[][] COUNTRIES = {
        {"Schweiz","Schweiz","Suisse","Svizzera","Switzerland"},
        {"Frankreich","Frankreich","France","Francia"},
        {"Italien","Italien","Italy","Italia","Italie"},
        {"Deutschland","Deutschland","Germany","Allemagne"},
        {"Österreich","Österreich","Austria","Autriche"},
        {"Spanien","Spanien","España","Spain","Espagne"},
        {"Portugal","Portugal"}, {"Südafrika","South Africa","Südafrika","Afrique du Sud"},
        {"USA","USA","United States","United States of America"},
        {"Australien","Australia","Australien"}, {"Neuseeland","New Zealand","Neuseeland"},
        {"Chile","Chile"}, {"Argentinien","Argentina","Argentinien","Argentine"},
        {"Griechenland","Greece","Griechenland"}, {"Ungarn","Hungary","Ungarn"}
    };
    private static final String[][] REGIONS = {
        {"Burgund","Bourgogne","Burgundy","Burgund"},
        {"Bordeaux","Bordeaux"}, {"Champagne","Champagne"}, {"Elsass","Alsace","Elsass"},
        {"Loire","Val de Loire","Loire Valley","Loire"}, {"Rhône","Vallée du Rhône","Rhône Valley","Rhône"},
        {"Languedoc","Languedoc"}, {"Provence","Provence"},
        {"Piemont","Piemonte","Piedmont","Piemont"}, {"Toskana","Toscana","Tuscany","Toskana"},
        {"Südtirol","Alto Adige","Südtirol","South Tyrol"}, {"Venetien","Veneto","Venetien"},
        {"Sizilien","Sicilia","Sicily","Sizilien"}, {"Rioja","Rioja"}, {"Ribera del Duero","Ribera del Duero"},
        {"Mosel","Mosel"}, {"Rheingau","Rheingau"}, {"Rheinhessen","Rheinhessen"}, {"Pfalz","Pfalz"},
        {"Wachau","Wachau"}, {"Burgenland","Burgenland"}, {"Kamptal","Kamptal"},
        {"Wallis","Valais","Wallis"}, {"Tessin","Ticino","Tessin"}, {"Waadt","Vaud","Waadt"},
        {"Graubünden","Graubünden","Grisons"}, {"Luzern","Luzern","Lucerne"}, {"Genf","Genève","Geneva","Genf"},
        {"Douro","Douro"}, {"Dão","Dão"}, {"Stellenbosch","Stellenbosch"},
        {"Swartland","Swartland"}, {"Walker Bay","Walker Bay"}, {"Napa Valley","Napa Valley"},
        {"Sonoma","Sonoma"}, {"Marlborough","Marlborough"}, {"Barossa Valley","Barossa Valley"},
        {"Mendoza","Mendoza"}
    };
    private static String uniqueMatch(String text,String[][] options) {
        Set<String> found=new LinkedHashSet<>();
        for(String[] aliases:options) for(int i=1;i<aliases.length;i++) {
            if(Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(aliases[i])+"(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(text).find()) {
                found.add(aliases[0]); break;
            }
        }
        return found.size()==1?found.iterator().next():"";
    }
    static String countryName(String raw){return uniqueMatch(raw,COUNTRIES);}
    static String regionName(String raw){return uniqueMatch(raw,REGIONS);}
    private static final String[][] GRAPES={
        {"Pinot Noir","Pinot Noir","Blauburgunder","Spätburgunder"},{"Chardonnay","Chardonnay"},{"Merlot","Merlot"},{"Cabernet Sauvignon","Cabernet Sauvignon"},{"Cabernet Franc","Cabernet Franc"},{"Sauvignon Blanc","Sauvignon Blanc"},{"Riesling","Riesling"},{"Pinot Gris","Pinot Gris","Grauburgunder","Pinot Grigio"},{"Pinot Blanc","Pinot Blanc","Weissburgunder"},{"Syrah","Syrah","Shiraz"},{"Sangiovese","Sangiovese"},{"Nebbiolo","Nebbiolo"},{"Tempranillo","Tempranillo"},{"Grenache","Grenache","Garnacha"},{"Malbec","Malbec"},{"Gamay","Gamay"},{"Viognier","Viognier"},{"Chenin Blanc","Chenin Blanc"},{"Petite Arvine","Petite Arvine"},{"Chasselas","Chasselas","Gutedel"},{"Zweigelt","Zweigelt"},{"Gamaret","Gamaret"},{"Garanoir","Garanoir"},{"Johanniter","Johanniter"},{"Solaris","Solaris"},{"Riesling-Sylvaner","Riesling-Sylvaner","Müller-Thurgau"}
    };
    LabelScan(String raw,int currentYear) {
        this.raw=raw;
        Set<String> found=new LinkedHashSet<>(), years=new LinkedHashSet<>();
        for(String line:raw.split("\\R")) {
            String clean=line.trim();
            if(!clean.isEmpty() && clean.length()<=250 && found.size()<80)found.add(clean);
            // Avoid obvious founding dates and legal/volume text.
            String lower=Bottle.normalize(clean);
            if(lower.matches(".*\\b(seit|since|established|fondé|depuis|founded|dal)\\b.*"))continue;
            Matcher m=YEAR.matcher(clean);
            while(m.find()) {
                int y=Integer.parseInt(m.group());
                if(y<=currentYear)years.add(m.group());
            }
        }
        lines=new ArrayList<>(found);
        year=years.size()==1?years.iterator().next():"";
        country=countryName(raw);region=regionName(raw);
        ArrayList<String> varieties=new ArrayList<>();for(String[] options:GRAPES)if(!uniqueMatch(raw,new String[][]{options}).isEmpty())varieties.add(options[0]);
        if(varieties.contains("Riesling-Sylvaner"))varieties.remove("Riesling");
        grapes=String.join(", ",varieties);
        String[][] types={{"Rotwein","Rotwein","Red Wine","Vin Rouge","Vino Rosso","Vino Tinto"},{"Weisswein","Weisswein","Weißwein","White Wine","Vin Blanc","Vino Bianco","Vino Blanco"},{"Rosé","Rosé Wine","Roséwein","Vin Rosé","Rosato","Rosado"},{"Schaumwein","Sparkling Wine","Schaumwein","Vin Mousseux","Spumante"},{"Süsswein","Süsswein","Süßwein","Sweet Wine","Dessert Wine","Vin doux"},{"Portwein","Portwein","Port Wine","Vinho do Porto","Vin de Porto"}};
        wineType=uniqueMatch(raw,types);
        Set<String> volumes=new HashSet<>();Matcher vm=Pattern.compile("(?i)(?<![0-9])([0-9]{1,4}(?:[.,][0-9]{1,3})?)\\s*(ml|cl|l)(?![\\p{L}])").matcher(raw);
        while(vm.find())try{
            java.math.BigDecimal n=new java.math.BigDecimal(vm.group(1).replace(',','.'));String unit=vm.group(2).toLowerCase(Locale.ROOT);
            int ml=n.multiply(java.math.BigDecimal.valueOf(unit.equals("l")?1000:unit.equals("cl")?10:1)).intValueExact();
            if(ml>=50&&ml<=30000)volumes.add(Integer.toString(ml));
        }catch(Exception ignored){}
        bottleMl=volumes.size()==1?volumes.iterator().next():"";
        StringBuilder q=new StringBuilder();for(String line:lines){
            String lower=Bottle.normalize(line);if(lower.matches(".*(%|vol\\.|\\b(contains|sulfites|sulfite|abgefüllt|bottled|importer|importateur)\\b|[0-9]{8,}).*"))continue;
            if(line.length()>90)continue;if(q.length()+line.length()+1>400)break;if(q.length()>0)q.append(' ');q.append(line);
        }
        query=q.toString();
    }
    private static String folded(String s){
        return " "+java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim()+" ";
    }
    private static boolean found(String text,String phrase){
        return phrase!=null&&phrase.trim().length()>=3&&text.contains(folded(phrase));
    }
    List<Bottle> localCandidates(List<Bottle> stock){
        String text=folded(raw);Map<String,Bottle> unique=new LinkedHashMap<>();Map<String,Integer> rank=new HashMap<>();
        for(Bottle b:stock){
            if(b.isPendingLabel())continue;
            boolean name=found(text,b.name),producer=found(text,b.producer);int score=(name?3:0)+(producer?2:0);
            if(score==0)continue;String k=folded(b.name)+"|"+folded(b.producer);
            if(!year.isEmpty()&&year.equals(String.valueOf(b.vintage)))score++;
            if(!rank.containsKey(k)||score>rank.get(k)){rank.put(k,score);unique.put(k,b);}
        }
        ArrayList<String> keys=new ArrayList<>(unique.keySet());keys.sort(Comparator.<String>comparingInt(rank::get).reversed());
        ArrayList<Bottle> result=new ArrayList<>();for(String k:keys){if(result.size()>=5)break;result.add(unique.get(k));}return result;
    }
}
