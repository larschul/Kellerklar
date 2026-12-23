// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.Context;
import android.os.StatFs;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

/** Explicit, pinned one-time model download; never uploads photos. */
final class VisionModelStore {
    static final long SIZE=2588147712L;
    static final String SHA="181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c";
    static final String URL="https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm";
    static File model(Context c){return new File(c.getFilesDir(),"gemma-4-E2B-it.litertlm");}
    static boolean ready(Context c){return model(c).isFile()&&model(c).length()==SIZE;}
    interface Progress {void update(int percent);}
    static void download(Context c,AtomicBoolean cancel,Progress progress)throws Exception{
        File target=model(c),part=new File(c.getFilesDir(),"gemma-4-E2B-it.part");
        if(ready(c))return;
        if(part.exists()&&!part.delete())throw new IOException("Alter Teil-Download kann nicht entfernt werden.");
        if(new StatFs(c.getFilesDir().getAbsolutePath()).getAvailableBytes()<SIZE+600000000L)
            throw new IOException("Mindestens 3,2 GB freier interner Speicher erforderlich.");
        HttpsURLConnection con=null;
        try{
            java.net.URL url=new java.net.URL(URL);
            for(int redirects=0;;redirects++){
                if(!"https".equals(url.getProtocol()))throw new IOException("Unsichere Modelladresse.");
                con=(HttpsURLConnection)url.openConnection();con.setConnectTimeout(20000);con.setReadTimeout(30000);
                con.setInstanceFollowRedirects(false);
                int status=con.getResponseCode();
                if(status>=300&&status<400&&redirects<8){
                    String location=con.getHeaderField("Location");con.disconnect();con=null;
                    if(location==null)throw new IOException("Download-Weiterleitung ungültig.");
                    url=new java.net.URL(url,location);continue;
                }
                if(status!=200)throw new IOException("Modell-Download nicht verfügbar (HTTP "+status+").");
                break;
            }
            MessageDigest md=MessageDigest.getInstance("SHA-256");long length=0;int prev=-1;
            try(InputStream in=new BufferedInputStream(con.getInputStream());FileOutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[256*1024];int n;
                while((n=in.read(buf))!=-1){
                    if(cancel.get())throw new InterruptedIOException("Download abgebrochen.");
                    length+=n;if(length>SIZE)throw new IOException("Unerwartete Modellgrösse.");
                    md.update(buf,0,n);out.write(buf,0,n);
                    int percent=(int)(100L*length/SIZE);if(percent!=prev){progress.update(percent);prev=percent;}
                }
                out.getFD().sync();
            }
            StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(cancel.get())throw new InterruptedIOException("Download abgebrochen.");
            if(length!=SIZE||!SHA.equals(hex.toString()))throw new IOException("Modell-Prüfsumme stimmt nicht.");
            if(!part.renameTo(target))throw new IOException("Modell konnte nicht aktiviert werden.");
        }finally{if(con!=null)con.disconnect();if(part.exists())part.delete();}
    }
}
