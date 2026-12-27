package ch.kellerklar.local;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class WineLabelProposalTest {
    @Test public void labelTitleCase() {
        WineLabelProposal p=new WineLabelProposal(new String[]{"FACE TO FACE","WEINGUT HEIDEGG","2023","USA","NAPA VALLEY","PINOT NOIR, MERLOT","ROTWEIN","750"},"Source","");
        assertArrayEquals(new String[]{"Face To Face","Weingut Heidegg","2023","USA","Napa Valley","Pinot Noir, Merlot","Rotwein","750"},p.fields);
    }
    @Test public void chatGptImportAndUnknowns() throws Exception {
        JSONObject row=new JSONObject().put("format","kellerklar-label-v1").put("name","Barolo").put("producer","Example")
            .put("vintage",2020).put("bottleMl",750).put("country","Italien").put("grapes",JSONObject.NULL);
        WineLabelProposal proposal=WineLabelProposal.parse("```json\n"+row+"\n```");
        assertEquals("2020",proposal.fields[2]);assertEquals("750",proposal.fields[7]);assertEquals("",proposal.fields[5]);
        row.put("vintage",191);
        try{WineLabelProposal.parse(row.toString());fail("Invalid year accepted");}catch(IllegalArgumentException expected){}
    }
    @Test public void catalogUsesOnlyMatchingVintage() throws Exception {
        String id="W123";JSONObject facts=new JSONObject().put("vintage",2020).put("variety_blend","Nebbiolo").put("drinking_window","2025 – 2038");
        JSONObject wine=new JSONObject().put("elid",id).put("wine","Barolo").put("producer_name","Domaine")
            .put("country","Italy").put("region","Piedmont").put("colour","Red").put("facts",new JSONArray().put(facts));
        String json=new JSONObject().put("data",wine).toString();
        WineLabelProposal p=ElidCatalog.parseWine(json,id,"2020");
        assertEquals("Nebbiolo",p.fields[5]);assertEquals("",p.fields[2]);assertEquals("Piemont",p.fields[4]);assertEquals("Rotwein",p.fields[6]);
        assertEquals("",ElidCatalog.parseWine(json,id,"2021").fields[5]);
        assertEquals("",ElidCatalog.parseWine(json,id,"").fields[5]);
        assertTrue(p.source.contains("ELID.wine"));
        assertEquals("2025",p.drinkFrom);assertEquals("2038",p.drinkUntil);
        assertEquals("",ElidCatalog.parseWine(json,id,"2021").drinkFrom);
        assertEquals("",ElidCatalog.explicitWindow("10 years",2020)[0]);
        assertEquals("",ElidCatalog.explicitWindow("2019-2022",2020)[0]);
        JSONObject match=new JSONObject().put("elid",id).put("display_name","Barolo").put("producer_name","Domaine").put("score",0.9);
        assertEquals(id,ElidCatalog.parseMatches(new JSONObject().put("data",new JSONArray().put(match)).toString()).get(0).id);
    }

    @Test public void aiOutputIsProposalNotInventedResearch() throws Exception {
        JSONObject row=new JSONObject().put("format","kellerklar-label-v1").put("name","Example")
            .put("producer","Producer").put("vintage",2021).put("bottleMl",JSONObject.NULL)
            .put("source","https://invented.example").put("drinkFrom",2025);
        WineLabelProposal p=AiLabel.parse(row.toString(),"Gemma");
        assertEquals("Gemma",p.source);assertEquals("",p.fields[7]);assertEquals("",p.drinkFrom);
        WineLabelProposal catalog=new WineLabelProposal(new String[]{"Other","Other","","Frankreich","Burgund","Pinot Noir","Rotwein","1500"},
            "ELID","", "2026","2030");
        WineLabelProposal match=AiLabel.verifiedMerge(p,catalog);
        assertEquals("Example",match.fields[0]);assertEquals("Producer",match.fields[1]);assertEquals("2021",match.fields[2]);
        assertEquals("",match.fields[7]);assertEquals("Burgund",match.fields[4]);assertEquals("2026",match.drinkFrom);
    }
}
