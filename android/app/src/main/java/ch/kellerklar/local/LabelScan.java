// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.regex.*;

/** Conservative, local suggestions from OCR. All values require user confirmation. */
final class LabelScan {
    final List<String> lines;
    final String year, country, region;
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
    LabelScan(String raw,int currentYear) {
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
        country=uniqueMatch(raw,COUNTRIES);
        region=uniqueMatch(raw,REGIONS);
    }
}
