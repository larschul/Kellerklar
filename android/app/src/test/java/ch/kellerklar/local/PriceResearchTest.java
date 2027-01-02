package ch.kellerklar.local;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import org.json.*;

public class PriceResearchTest {
    private Bottle bottle(int year,int size,String cellar){
        Bottle b=new Bottle();b.name="Barolo";b.producer="Producer";b.vintage=year;b.bottleMl=size;b.cellar=cellar;return b;
    }
    @Test public void differentVintageVolumeAndCellarScopes() throws Exception {
        Bottle a=bottle(2016,750,"House"),b=bottle(2018,750,"House"),c=bottle(2016,1500,"House"),d=bottle(2016,750,"Office");
        List<Bottle> source=Arrays.asList(a,b,c,d);
        assertEquals(3,PriceResearch.groups(source,null,false).size());
        assertEquals(1,PriceResearch.groups(source,"Office",false).size());
        assertEquals(2,PriceResearch.groups(source,null,false).get(ResearchKey.id(a)).size());
        String prompt=PriceResearch.prompt(PriceResearch.groups(source,null,false),12);
        assertTrue(prompt.contains("2016"));assertTrue(prompt.contains("1500"));assertFalse(prompt.contains("\"cellar\""));
        JSONObject row=new JSONObject().put("id",ResearchKey.id(a)).put("low","39.50").put("estimate",42)
            .put("source","Example https://example.com/offer").put("date","2026-12-22");
        JSONObject root=new JSONObject().put("format","kellerklar-price-research").put("items",new JSONArray().put(row));
        List<PriceResearch.Proposal> out=PriceResearch.parse(root.toString(),PriceResearch.groups(source,null,false));
        assertEquals(1,out.size());assertEquals(2,out.get(0).group.size());assertEquals(Long.valueOf(3950),out.get(0).value.marketLowCents);
        assertEquals(Long.valueOf(4200),out.get(0).value.marketValueCents);assertEquals(Integer.valueOf(2016),out.get(0).value.vintage);
        assertNull(a.marketValueCents);
        row.put("source","Unknown");
        try{PriceResearch.parse(root.toString(),PriceResearch.groups(source,null,false));fail("Missing link accepted");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void criticOnlyAndRangedWindows() throws Exception {
        Bottle b=bottle(2016,750,"Home");JSONObject review=new JSONObject().put("critic","Example Critic").put("score","18/20")
            .put("note","Frische und Länge").put("url","https://example.com/review").put("from",2026).put("until",2030);
        JSONObject row=new JSONObject().put("id",ResearchKey.id(b)).put("low",JSONObject.NULL).put("estimate",JSONObject.NULL).put("critics",new JSONArray().put(review));
        JSONObject root=new JSONObject().put("format","kellerklar-price-research").put("items",new JSONArray().put(row));
        List<PriceResearch.Proposal> results=PriceResearch.parse(root.toString(),PriceResearch.groups(Arrays.asList(b),null,false));
        assertEquals(1,results.size());assertNull(results.get(0).value.marketValueCents);assertTrue(CriticReviews.display(results.get(0).value.criticReviews,true).contains("2026–2030"));
        assertEquals("[]",b.criticReviews);assertNull(b.drinkFrom);
        assertEquals(1,new JSONArray(CriticReviews.merge(results.get(0).value.criticReviews,results.get(0).value.criticReviews)).length());
        review.put("until",2020);
        try{PriceResearch.parse(root.toString(),PriceResearch.groups(Arrays.asList(b),null,false));fail("Invalid window accepted");}
        catch(IllegalArgumentException expected){}
    }

    @Test public void sourceBackedWindowWithoutPriceOrRating() throws Exception {
        Bottle b=bottle(2016,750,"Privatkeller");Bottle other=bottle(2016,750,"Other");
        JSONObject row=new JSONObject().put("id",ResearchKey.id(b)).put("low",JSONObject.NULL).put("estimate",JSONObject.NULL)
            .put("window",new JSONObject().put("from",2027).put("until",2035).put("kind","estimate")
                .put("source","Example ageing note").put("url","https://example.test/wine"));
        JSONObject root=new JSONObject().put("format","kellerklar-price-research").put("items",new JSONArray().put(row));
        List<PriceResearch.Proposal> proposals=PriceResearch.parse(root.toString(),PriceResearch.groups(Arrays.asList(b,other),"Privatkeller",true));
        assertEquals(1,proposals.size());assertEquals(1,proposals.get(0).group.size());
        Bottle value=proposals.get(0).value;assertEquals(Integer.valueOf(2027),value.drinkFrom);assertEquals(Integer.valueOf(2035),value.drinkUntil);
        assertTrue(value.drinkWindowEvidence.startsWith("Schätzung"));assertNull(value.marketValueCents);assertNull(value.peakFrom);assertNull(b.drinkFrom);
        row.getJSONObject("window").put("url","not a url");
        try{PriceResearch.parse(root.toString(),PriceResearch.groups(Arrays.asList(b,other),"Privatkeller",false));fail("Unsupported window accepted");}
        catch(IllegalArgumentException expected){}
        row.getJSONObject("window").put("url","https://example.test/wine").put("from",2014);
        try{PriceResearch.parse(root.toString(),PriceResearch.groups(Arrays.asList(b,other),"Privatkeller",false));fail("Pre-vintage window accepted");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void completeResearchExcludesArchivedAndUnknownIdentity() throws Exception {
        Bottle complete=bottle(2016,750,"Privatkeller");complete.marketValueCents=3000L;complete.drinkFrom=2024;complete.drinkUntil=2034;complete.criticReviews="[1]";
        Bottle unknown=new Bottle();unknown.name="Unknown";unknown.cellar="Privatkeller";unknown.bottleMl=750;
        Bottle archived=bottle(2018,750,"Privatkeller");archived.consumed=true;
        Bottle missing=bottle(2020,750,"Privatkeller");missing.marketValueCents=4000L;missing.criticReviews="[1]";
        List<Bottle> samples=Arrays.asList(complete,unknown,archived,missing);
        assertEquals(2,PriceResearch.groups(samples,"Privatkeller",false).size());
        assertEquals(1,PriceResearch.groups(samples,"Privatkeller",true).size());
    }
    @Test public void explicitNoResultsDoNotChangeBottlesAndUnmatchedAreIgnored() throws Exception {
        Bottle b=bottle(2006,750,"Privatkeller"),other=bottle(2007,750,"Other");
        JSONObject noHit=new JSONObject().put("id",ResearchKey.id(b)).put("low",JSONObject.NULL).put("estimate",JSONObject.NULL)
            .put("critics",new JSONArray()).put("window",JSONObject.NULL);
        JSONObject foreign=new JSONObject().put("id",ResearchKey.id(other)).put("low",JSONObject.NULL).put("estimate",JSONObject.NULL)
            .put("critics",new JSONArray()).put("window",JSONObject.NULL);
        JSONObject raw=new JSONObject().put("format","kellerklar-price-research").put("items",new JSONArray().put(noHit).put(foreign));
        PriceResearch.Batch result=PriceResearch.parseBatch(raw.toString(),PriceResearch.groups(List.of(b,other),"Privatkeller",false));
        assertTrue(result.proposals.isEmpty());assertEquals(1,result.noResults.size());assertEquals(2,result.total);assertEquals(1,result.unmatched);
        assertSame(b,result.noResults.get(0).get(0));assertNull(b.drinkFrom);assertNull(b.marketValueCents);
        assertEquals("[]",b.criticReviews);
    }

    @Test public void fullCellarImportExceedsFormerLimits() throws Exception {
        List<Bottle> stock=new ArrayList<>();JSONArray rows=new JSONArray();
        for(int i=0;i<178;i++){
            Bottle b=bottle(2016,750,"Privatkeller");b.name="Wine "+i;stock.add(b);
            Bottle second=bottle(2016,750,"Privatkeller");second.name=b.name;stock.add(second);
            rows.put(new JSONObject().put("id",ResearchKey.id(b)).put("low",45).put("estimate",JSONObject.NULL)
                .put("source","https://example.test/offer "+ "x".repeat(850)).put("date","2027-01-02"));
        }
        String raw=new JSONObject().put("format","kellerklar-price-research").put("items",rows).toString();
        assertTrue(raw.length()>150000);
        PriceResearch.Batch batch=PriceResearch.parseBatch("\uFEFF"+raw,PriceResearch.groups(stock,"Privatkeller",false));
        assertEquals(178,batch.total);assertEquals(178,batch.proposals.size());assertEquals(0,batch.unmatched);
        assertEquals(356,batch.proposals.stream().mapToInt(p->p.group.size()).sum());
        assertTrue(PriceResearch.changes(stock.get(0),batch.proposals.get(0).value).market);
        rows.put(rows.getJSONObject(0));
        try{PriceResearch.parseBatch(new JSONObject().put("format","kellerklar-price-research").put("items",rows).toString(),PriceResearch.groups(stock,null,false));fail("Duplicate ID accepted");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void mergePreservesManualWindowAndExistingEstimateAndIsIdempotent() throws Exception {
        Bottle old=bottle(2016,750,"Privatkeller"),incoming=bottle(2016,750,"Privatkeller");
        old.marketValueCents=5000L;old.marketLowCents=4500L;old.marketAsOf="2027-01-01";old.marketSource="https://example.test/old";old.drinkFrom=2025;old.drinkUntil=2032;
        incoming.marketLowCents=4000L;incoming.marketAsOf="2027-01-02";incoming.marketSource="https://example.test/new";incoming.drinkFrom=2027;incoming.drinkUntil=2037;incoming.drinkWindowEvidence="Example";
        assertFalse(PriceResearch.changes(old,incoming).any());
        incoming.marketValueCents=5500L;incoming.marketAsOf="2026-12-31";
        assertFalse(PriceResearch.changes(old,incoming).any());
        incoming.marketAsOf="2027-01-02";
        assertTrue(PriceResearch.changes(old,incoming).market);
        assertFalse(PriceResearch.changes(old,incoming).window);
        assertFalse(PriceResearch.changes(incoming,incoming).any());
        PriceResearch.Coverage c=PriceResearch.Coverage.of(PriceResearch.groups(Arrays.asList(old,incoming),null,false));
        assertEquals(1,c.total);assertEquals(1,c.references);assertEquals(1,c.estimates);assertEquals(1,c.windows);assertEquals(0,c.complete);
    }
    @Test public void priceFocusAndCoverage() throws Exception {
        Bottle a=bottle(2016,750,"Privatkeller"), b=bottle(2017,750,"Privatkeller"), c=bottle(2018,750,"Privatkeller");c.bottleMl=null;
        a.marketLowCents=2000L;b.marketValueCents=5000L;b.marketLowCents=4000L;
        java.util.List<Bottle> stock=java.util.Arrays.asList(a,b,c);
        PriceResearch.Coverage cover=PriceResearch.Coverage.of(PriceResearch.groups(stock,null,false));
        assertEquals(2,cover.anyPrice);assertEquals(1,cover.estimates);
        assertEquals(1,PriceResearch.priceGroups(stock,null).size());
        String prompt=PriceResearch.prompt(PriceResearch.priceGroups(stock,null),12,true);
        assertTrue(prompt.contains("FOKUS: Ausschliesslich aktuelle Preisrecherche"));
        assertTrue(prompt.contains("internationale Händler"));
        String raw=new JSONObject().put("format","kellerklar-price-research").put("focus","price").put("items",new JSONArray()).toString();
        assertTrue(PriceResearch.parseBatch(raw,PriceResearch.groups(stock,null,false)).priceFocus);
    }

    @Test public void selectsOnlyAnUnambiguousOtherCellarForPreview() throws Exception {
        Bottle a=bottle(2016,750,"Privat");
        Bottle b=bottle(2018,750,"Jahrgang");
        JSONObject root=new JSONObject().put("format","kellerklar-price-research").put("items",new JSONArray()
            .put(new JSONObject().put("id",ResearchKey.id(a)).put("low",35).put("estimate",JSONObject.NULL)
                .put("source","https://example.test/offer").put("date","2027-01-02")));
        String raw=root.toString();
        PriceResearch.ImportTarget found=PriceResearch.resolveImportTarget(raw,Arrays.asList(a,b),"Jahrgang");
        assertEquals("Privat",found.cellar);assertEquals(1,found.batch.proposals.size());
        assertSame(a,found.batch.proposals.get(0).group.get(0));assertNull(a.marketLowCents);
        Bottle same=bottle(2016,750,"Degustation");
        PriceResearch.ImportTarget ambiguous=PriceResearch.resolveImportTarget(raw,Arrays.asList(a,b,same),"Jahrgang");
        assertEquals("Jahrgang",ambiguous.cellar);assertEquals(1,ambiguous.batch.unmatched);
        PriceResearch.ImportTarget chosen=PriceResearch.resolveImportTarget(raw,Arrays.asList(a,b,same),"Degustation");
        assertEquals("Degustation",chosen.cellar);assertSame(same,chosen.batch.proposals.get(0).group.get(0));
        PriceResearch.ImportTarget all=PriceResearch.resolveImportTarget(raw,Arrays.asList(a,b,same),null);
        assertNull(all.cellar);assertEquals(2,all.batch.proposals.get(0).group.size());
    }
}
