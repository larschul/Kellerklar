package ch.kellerklar.local;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class CriticReviewsTest {
    private String data(String... scores)throws Exception{
        JSONArray rows=new JSONArray();
        for(String score:scores)rows.put(new JSONObject().put("critic","Test").put("score",score).put("url","https://example.com/review"));
        return rows.toString();
    }
    @Test public void explicitHundredPointScores()throws Exception{
        assertEquals(93d,CriticReviews.averageHundred(data("96/100","89–91/100","93 Punkte","18/20")),0.0001);
        assertEquals(96d,CriticReviews.averageHundred(data("96+/100")),0.0001);
        assertNull(CriticReviews.averageHundred(data("18/20","5 Sterne","101/100","90–88/100")));
    }
}
