// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Bottle {
    public long id;
    public String producer = "", name = "", rack = "", slot = "", notes = "";
    public static final String DEFAULT_CELLAR="Mein Keller";
    static final String OPEN_LABEL_NAME="Etikett offen", OPEN_LABEL_SOURCE="Etikett offen – Foto zur Identifikation";
    boolean isPendingLabel(){return OPEN_LABEL_NAME.equals(name)||OPEN_LABEL_SOURCE.equals(wineSource);}
    static Bottle pendingLabel(String cellar,String rack,String slot){
        Bottle b=new Bottle();b.cellar=cellar;b.rack=rack;b.slot=slot;b.name=OPEN_LABEL_NAME;b.wineSource=OPEN_LABEL_SOURCE;
        if(rack.trim().isEmpty()||slot.trim().isEmpty())throw new IllegalArgumentException("Zuerst Regal und freien Platz bestimmen.");
        b.validate();return b;
    }
    public String cellar=DEFAULT_CELLAR;
    public String country = "", region = "", grapes = "", wineType = "";
    // Shared by capture and restore; an exported label must be importable at its original size.
    static final int MAX_PHOTO_BYTES=500000, MAX_PHOTO_SIDE=2000;
    static final int MAX_PHOTO_BASE64=((MAX_PHOTO_BYTES+2)/3)*4;
    static boolean validPhotoBounds(int bytes,int width,int height){
        return bytes>0&&bytes<=MAX_PHOTO_BYTES&&width>0&&height>0&&width<=MAX_PHOTO_SIDE&&height<=MAX_PHOTO_SIDE;
    }
    static final String[] WINE_TYPES={"Rotwein","Weisswein","Schaumwein","Rosé","Süsswein","Portwein"};
    /** Known synonyms only: do not classify a fortified/unknown wine as Port. */
    static String wineTypeSuggestion(String input){
        String value=normalize(input);
        switch(value){
            case "rotwein":case "rotwei":case "rot":case "red":case "red wine":case "vin rouge":case "vino rosso":case "vino tinto":return "Rotwein";
            case "weisswein":case "weisswwein":case "weißwein":case "weiss":case "weiß":case "white":case "white wine":case "vin blanc":case "vino bianco":case "vino blanco":return "Weisswein";
            case "schaumwein":case "sparkling":case "sparkling wine":case "vin mousseux":case "spumante":case "sekt":case "champagne":case "prosecco":case "cava":return "Schaumwein";
            case "rosé":case "rose":case "roséwein":case "rosewein":case "rosé wine":case "rose wine":case "vin rosé":case "rosato":case "rosado":return "Rosé";
            case "süsswein":case "süßwein":case "sweet wine":case "sweet":case "dessert wine":case "dessertwein":case "vin doux":return "Süsswein";
            case "portwein":case "port":case "port wine":case "vin de porto":case "vinho do porto":return "Portwein";
            default:return "";
        }
    }
    static String displayWineType(String raw){
        String suggested=wineTypeSuggestion(raw);
        return suggested.isEmpty()?(raw==null?"":raw):suggested;
    }
    static boolean matchesWineType(String actual,String filter){
        return filter==null||matchesValue(displayWineType(actual),displayWineType(filter));
    }
    /** Only explicit synonyms/typos; never infer wine style from grape, producer or wine name. */
    static java.util.Map<String,java.util.List<Bottle>> wineTypeCorrections(java.util.List<Bottle> stock,String cellar){
        java.util.Map<String,java.util.List<Bottle>> groups=new java.util.TreeMap<>();
        for(Bottle b:stock){
            String suggestion=wineTypeSuggestion(b.wineType);
            if(!b.consumed&&matchesValue(b.cellar,cellar)&&!suggestion.isEmpty()&&!suggestion.equals(b.wineType))
                groups.computeIfAbsent(b.wineType,k->new java.util.ArrayList<>()).add(b);
        }
        return groups;
    }
    /** Clean automatic label text without changing manual entries or established mixed-case names. */
    static String autofillTitle(String raw) {
        if(raw==null||raw.isEmpty())return "";
        Matcher m=Pattern.compile("\\p{L}[\\p{L}\\p{M}]*").matcher(raw);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String word=m.group();
            String upper=word.toUpperCase(Locale.ROOT),lower=word.toLowerCase(Locale.ROOT);
            if(word.equals(upper)||word.equals(lower))word=lower;
            int first=word.offsetByCodePoints(0,1);
            String formatted=word.substring(0,first).toUpperCase(Locale.ROOT)+word.substring(first);
            m.appendReplacement(out,Matcher.quoteReplacement(formatted));
        }
        m.appendTail(out);return out.toString();
    }
    public Integer vintage, drinkFrom, drinkUntil, peakFrom, peakUntil;
    public Long priceCents, marketLowCents, marketValueCents;
    public Integer bottleMl;
    public String marketSource="", marketAsOf="";
    public String criticReviews="[]";
    public String drinkWindowEvidence="";
    public String wineSource="";
    public String purchaseSource="",removedReason="",removedOn="",removedNote="";
    public Integer removedRating;
    static final String[] REMOVAL_REASONS={"","Getrunken","Verschenkt","Verkauft","Defekt","Sonstiges"};
    static boolean sameLabelWine(Bottle a,Bottle b){
        return !a.isPendingLabel()&&!b.isPendingLabel()&&!normalize(a.name).isEmpty()&&!normalize(a.producer).isEmpty()
            &&normalize(a.name).equals(normalize(b.name))&&normalize(a.producer).equals(normalize(b.producer))
            &&a.bottleMl!=null&&a.bottleMl.equals(b.bottleMl)
            &&(a.country.isEmpty()||b.country.isEmpty()||matchesValue(a.country,b.country))
            &&(a.region.isEmpty()||b.region.isEmpty()||matchesValue(a.region,b.region));
    }
    /** Missing or unspecified vintage never counts as an exact match. */
    static boolean sameLabelVintage(Bottle a,Bottle b){
        return sameLabelWine(a,b)&&a.vintage!=null&&a.vintage.equals(b.vintage);
    }
    static String removalDate(String value){
        String v=value==null?"":value.trim();if(v.isEmpty())return "";
        try{if(!v.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();java.time.LocalDate.parse(v);return v;}
        catch(Exception e){throw new IllegalArgumentException("Entnahmedatum als JJJJ-MM-TT eingeben.");}
    }
    static String removalReason(String value){
        String v=clean(value,80);
        for(String reason:REMOVAL_REASONS)if(reason.equals(v))return v;
        throw new IllegalArgumentException("Ungültiger Entnahmegrund.");
    }
    static Integer removalRating(String value){
        if(value==null||value.trim().isEmpty())return null;
        if(!value.trim().matches("[1-5]"))throw new IllegalArgumentException("Bewertung muss 1–5 sein.");
        return Integer.valueOf(value.trim());
    }
    public boolean consumed, sharedSlot;

    public static Integer year(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String v = value.trim();
        if (!v.matches("[0-9]{4}")) throw new IllegalArgumentException("Jahr bitte vierstellig eingeben (1900–2200).");
        int n = Integer.parseInt(v);
        if (n < 1900 || n > 2200) throw new IllegalArgumentException("Jahr muss zwischen 1900 und 2200 liegen.");
        return n;
    }

    public static Long cents(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String v = value.trim().replace(',', '.');
        if (!v.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException("Preis in CHF mit max. zwei Dezimalstellen eingeben.");
        return new BigDecimal(v).movePointRight(2).longValueExact();
    }

    public static String price(Long cents) {
        return cents == null ? "" : String.format(Locale.ROOT, "%d.%02d", cents / 100, cents % 100);
    }

    public static int quantity(String value) {
        if (value == null || !value.trim().matches("[0-9]{1,3}"))
            throw new IllegalArgumentException("Anzahl zwischen 1 und 200 eingeben.");
        int n = Integer.parseInt(value.trim());
        if (n < 1 || n > 200) throw new IllegalArgumentException("Anzahl zwischen 1 und 200 eingeben.");
        return n;
    }

    // The first slot is kept exactly. Increment only its trailing digits.
    public static String batchSlot(String first, int offset) {
        String slot = first.trim();
        if (offset == 0 || slot.isEmpty()) return slot;
        Matcher m = Pattern.compile("^(.*?)([0-9]{1,9})$").matcher(slot);
        if (!m.matches() || (!m.group(1).isEmpty() && Character.isDigit(m.group(1).charAt(m.group(1).length()-1))))
            throw new IllegalArgumentException("Für mehrere Flaschen entweder Regal und Platz leer lassen oder einen nummerierten Startplatz eingeben (z. B. A-01).");
        long number = Long.parseLong(m.group(2)) + offset;
        return m.group(1) + String.format(Locale.ROOT, "%0"+m.group(2).length()+"d", number);
    }

    public String storageSlot(int offset) {
        return sharedSlot ? slot.trim() : batchSlot(slot,offset);
    }

    /** Additional vintages inherit wine identity and location, not vintage-specific data. */
    public static Integer volume(String value) {
        if(value==null||value.trim().isEmpty())return null;
        if(!value.trim().matches("[0-9]{2,5}"))throw new IllegalArgumentException("Flaschengrösse in ml eingeben.");
        int ml=Integer.parseInt(value.trim());if(ml<50||ml>30000)throw new IllegalArgumentException("Flaschengrösse 50–30000 ml eingeben.");
        return ml;
    }
    public static String marketDate(String value) {
        String v=value==null?"":value.trim();
        if(v.isEmpty())return "";
        try {
            if(!v.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();
            java.time.LocalDate.parse(v);return v;
        }catch(Exception e){throw new IllegalArgumentException("Preisdatum als JJJJ-MM-TT eingeben.");}
    }
    public Bottle additionalVintage(Integer year) {
        Bottle b=new Bottle();
        b.name=name;b.producer=producer;b.country=country;b.region=region;b.grapes=grapes;b.wineType=wineType;
        b.cellar=cellar;b.rack=rack;b.slot=slot;b.sharedSlot=sharedSlot;b.vintage=year;b.bottleMl=bottleMl;
        return b;
    }

    /** Physical bottles remain independent; identical contents of a shared bin can be listed together. */
    public java.util.List<Object> groupKey() {
        if (!sharedSlot) return java.util.Collections.singletonList(id);
        return java.util.Arrays.asList(normalize(cellar),normalize(rack),normalize(slot),normalize(name),normalize(producer),
            vintage,normalize(country),normalize(region),GrapeCatalog.identity(grapes),normalize(wineType),
            drinkFrom,drinkUntil,peakFrom,peakUntil,priceCents,bottleMl,marketLowCents,marketValueCents,marketSource,marketAsOf,notes,criticReviews,drinkWindowEvidence,wineSource,purchaseSource,removedReason,removedOn,removedNote,removedRating,consumed);
    }

    public void validate() {
        producer = clean(producer, 250); name = clean(name, 250);cellar=clean(cellar,120);
        if(cellar.isEmpty())throw new IllegalArgumentException("Bitte einen Kellernamen eingeben.");
        country = clean(country, 120); region = clean(region, 180); grapes = clean(grapes, 250); wineType = clean(wineType, 80);
        rack = clean(rack, 120); slot = clean(slot, 120); notes = cleanNotes(notes); wineSource=clean(wineSource,1200);criticReviews=clean(criticReviews,40000); if(criticReviews.isEmpty())criticReviews="[]";
        purchaseSource=clean(purchaseSource,250);removedReason=removalReason(removedReason);removedOn=removalDate(removedOn);removedNote=cleanNotes(removedNote);
        if(removedRating!=null&&(removedRating<1||removedRating>5))throw new IllegalArgumentException("Bewertung muss 1–5 sein.");
        if(!consumed){removedReason="";removedOn="";removedNote="";removedRating=null;}
        if (name.isEmpty()) throw new IllegalArgumentException("Bitte einen Weinnamen eingeben.");
        if (sharedSlot && (rack.isEmpty() || slot.isEmpty())) throw new IllegalArgumentException("Für ein Grossfach Regal und Fach angeben.");
        if (rack.isEmpty() != slot.isEmpty()) throw new IllegalArgumentException("Regal und Flaschenplatz gemeinsam angeben oder beide leer lassen.");
        for (Integer y : new Integer[]{vintage, drinkFrom, drinkUntil, peakFrom, peakUntil})
            if (y != null && (y < 1900 || y > 2200)) throw new IllegalArgumentException("Ungültiges Jahr.");
        if ((drinkFrom == null) != (drinkUntil == null) || drinkFrom != null && drinkFrom > drinkUntil)
            throw new IllegalArgumentException("Trinkfenster: beide Jahre und in richtiger Reihenfolge angeben.");
        drinkWindowEvidence=clean(drinkWindowEvidence,1500);if(drinkFrom==null)drinkWindowEvidence="";
        if ((peakFrom == null) != (peakUntil == null) || peakFrom != null &&
                (drinkFrom == null || peakFrom > peakUntil || peakFrom < drinkFrom || peakUntil > drinkUntil))
            throw new IllegalArgumentException("Persönliches Fenster muss vollständig innerhalb des Trinkfensters liegen.");
        if(bottleMl!=null&&(bottleMl<50||bottleMl>30000))throw new IllegalArgumentException("Ungültige Flaschengrösse.");
        for(Long price:new Long[]{priceCents,marketLowCents,marketValueCents})
            if(price!=null&&(price<0||price>99999999999L))throw new IllegalArgumentException("Ungültiger Preis.");
        marketSource=clean(marketSource,1000);marketAsOf=marketDate(marketAsOf);
        if(marketLowCents!=null||marketValueCents!=null){
            if(bottleMl==null)throw new IllegalArgumentException("Für Marktpreise bitte Flaschengrösse angeben.");
            if(marketSource.isEmpty()||marketAsOf.isEmpty())throw new IllegalArgumentException("Für Marktpreise bitte Quelle und Datum angeben.");
        }else{marketSource="";marketAsOf="";}
    }

    static String cleanNotes(String value) { return clean(value,10000); }

    private static String clean(String value, int max) {
        String v = value == null ? "" : value.trim();
        if (v.length() > max) throw new IllegalArgumentException("Text ist zu lang.");
        return v;
    }

    static String normalize(String s) { return s == null ? "" : s.trim().toLowerCase(Locale.ROOT); }

    public static final String[] MATURITY_FILTERS = {"Alle", "Jetzt trinkbereit", "Persönliches Trinkfenster", "Noch lagern", "Trinkfenster überschritten", "Trinkfenster offen", "Bald trinken", "Dringend / bald trinken", "Trinkbereit (ohne bald fällige)"};
    public boolean matchesMaturity(int filter, int year) {
        if (filter == 0) return true;
        if (consumed) return false;
        if (filter == 6) return drinkingPriority(year)==1;
        if (filter == 7) return drinkingPriority(year)<=1;
        if (filter == 8) return drinkingPriority(year)==2;
        String state = maturity(year);
        if (filter == 1) return state.equals("Trinkbereit") || state.equals("Persönliches Trinkfenster");
        return filter >= 2 && filter < MATURITY_FILTERS.length && state.equals(MATURITY_FILTERS[filter]);
    }
    public boolean matchesSearch(String query) {
        String all = GrapeCatalog.fold(name+" "+producer+" "+(vintage==null?"NV":vintage)+" "+country+" "+region+" "+grapes+" "+GrapeCatalog.searchable(grapes)+" "+wineType+" "+cellar+" "+rack+" "+slot+" "+purchaseSource);
        for(String word:GrapeCatalog.fold(query).split("\\s+")) if(!all.contains(word)) return false;
        return true;
    }

    /** A null filter means all; an empty value is explicitly unknown. */
    public static boolean matchesValue(String actual, String filter) {
        return filter == null || normalize(actual).equals(normalize(filter));
    }

    // Port of frontend/src/utils/personalPeak.mjs, not a maturity forecast.
    public static int[] suggest(int from, int until, int preference) {
        if (from < 1900 || until > 2200 || from > until || preference < 0 || preference > 2)
            throw new IllegalArgumentException("Ungültiges Trinkfenster.");
        int span = until - from;
        return new int[]{from + span * preference / 3, from + (span * (preference + 1) + 2) / 3};
    }

    /** Calendar-year resolution: 0 overdue, 1 ends this/next year, 2 ready,
        3 later, 4 unknown, 5 consumed. Never infer maturity from age alone. */
    public int drinkingPriority(int year) {
        if(consumed)return 5;
        if(drinkFrom==null||drinkUntil==null)return 4;
        if(year>drinkUntil)return 0;
        if(year<drinkFrom)return 3;
        return drinkUntil<=year+1?1:2;
    }
    public String priorityLabel(int year) {
        switch(drinkingPriority(year)){
            case 0:return "Trinkfenster überschritten";
            case 1:return "Bald trinken";
            case 2:return maturity(year);
            case 3:return "Noch lagern";
            case 4:return "Trinkfenster unbekannt";
            default:return "Getrunken";
        }
    }
    public String maturity(int year) {
        if (consumed) return "Getrunken";
        if (drinkFrom == null || drinkUntil == null) return "Trinkfenster offen";
        if (year < drinkFrom) return "Noch lagern";
        if (year > drinkUntil) return "Trinkfenster überschritten";
        if (peakFrom != null && year >= peakFrom && year <= peakUntil) return "Persönliches Trinkfenster";
        return "Trinkbereit";
    }
}


