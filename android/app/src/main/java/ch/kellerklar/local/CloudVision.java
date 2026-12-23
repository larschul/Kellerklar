// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.Context;
import android.util.Base64;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Optional free-only cloud router. API key stays on the device, stored using Android Keystore. */
final class CloudVision {
    private static final String ALIAS="kellerklar-cloud-vision";
    private static SecretKey secret()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        java.security.Key key=store.getKey(ALIAS,null);if(key instanceof SecretKey)return (SecretKey)key;
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    static void setKey(Context c,String raw)throws Exception{
        String key=raw.trim();
        if(key.isEmpty()){c.getSharedPreferences("ai_secret",0).edit().clear().apply();return;}
        if(!key.startsWith("sk-or-")||key.length()>250||key.contains(" "))throw new IllegalArgumentException("OpenRouter-Schlüssel ungültig.");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,secret());
        String iv=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP);
        String enc=Base64.encodeToString(cipher.doFinal(key.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        c.getSharedPreferences("ai_secret",0).edit().putString("iv",iv).putString("key",enc).apply();
    }
    static String key(Context c){
        try{
            android.content.SharedPreferences prefs=c.getSharedPreferences("ai_secret",0);
            String enc=prefs.getString("key",""),iv=prefs.getString("iv","");if(enc.isEmpty()||iv.isEmpty())return "";
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(enc,Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception e){return "";}
    }
    static WineLabelProposal analyze(byte[] jpeg,String key)throws Exception{
        if(key.isEmpty())throw new IllegalArgumentException("Cloud-Schlüssel fehlt.");
        JSONObject image=new JSONObject().put("type","image_url").put("image_url",new JSONObject()
            .put("url","data:image/jpeg;base64,"+Base64.encodeToString(jpeg,Base64.NO_WRAP)));
        JSONArray parts=new JSONArray().put(new JSONObject().put("type","text").put("text",AiLabel.PROMPT)).put(image);
        JSONObject payload=new JSONObject().put("model","openrouter/free").put("max_tokens",700).put("temperature",0)
            .put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",parts)));
        HttpsURLConnection con=(HttpsURLConnection)new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
        con.setInstanceFollowRedirects(false);con.setConnectTimeout(15000);con.setReadTimeout(90000);
        con.setRequestMethod("POST");con.setDoOutput(true);con.setRequestProperty("Authorization","Bearer "+key);
        con.setRequestProperty("Content-Type","application/json");con.setRequestProperty("X-Title","Kellerklar");
        try{
            byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);con.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=con.getOutputStream()){out.write(bytes);}
            int status=con.getResponseCode();
            if(status==429)throw new IOException("Cloud-Freikontingent oder Rate-Limit erreicht. Lokal weiterscannen.");
            if(status==401||status==403)throw new IOException("Cloud-Zugang nicht autorisiert; API-Schlüssel prüfen.");
            if(status!=200)throw new IOException("Kostenlose Cloud-Analyse derzeit nicht verfügbar (HTTP "+status+").");
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=con.getInputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>250000)throw new IOException("KI-Antwort zu gross.");out.write(b,0,n);}
            }
            JSONObject result=new JSONObject(out.toString("UTF-8"));
            String answer=result.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
            return AiLabel.parse(answer,"OpenRouter – kostenlose Cloud-Fotoanalyse");
        }finally{con.disconnect();}
    }
}
