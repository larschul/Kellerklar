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
}
