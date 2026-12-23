// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.Context;
import android.net.Uri;
import android.os.StatFs;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

/** Pinned download, resumable across failures and app restarts; never uploads photos. */
final class VisionModelStore {
    static final long SIZE=2588147712L;
    static final String SHA="181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c";
    static final String URL="https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm";
    static File model(Context c){return new File(c.getFilesDir(),"gemma-4-E2B-it.litertlm");}
    static File partial(Context c){return new File(c.getFilesDir(),"gemma-4-E2B-it.part");}
    static boolean ready(Context c){return model(c).isFile()&&model(c).length()==SIZE;}
    static int partialPercent(Context c){return (int)(100L*Math.min(SIZE,partial(c).length())/SIZE);}
    interface Progress {void update(int percent);}
    private static void checkCancel(AtomicBoolean cancel)throws InterruptedIOException{
        if(cancel.get())throw new InterruptedIOException("Vorgang abgebrochen.");
    }
    private static void space(Context c,long needed)throws IOException{
        if(new StatFs(c.getFilesDir().getAbsolutePath()).getAvailableBytes()<needed+600000000L)
            throw new IOException("Nicht genug freier interner Speicher für das Modell (noch ca. "+String.format(Locale.ROOT,"%.1f",(needed+600000000L)/1e9)+" GB benötigt).");
    }
    // Reject mismatched offsets and model sizes before appending to an existing file.
    static boolean validRange(String header,long offset,long total){
        if(header==null)return false;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matcher(header.trim());
        if(!m.matches())return false;
        try{
            long start=Long.parseLong(m.group(1)),end=Long.parseLong(m.group(2)),size=Long.parseLong(m.group(3));
            return start==offset&&end>=start&&end<total&&size==total;
        }catch(NumberFormatException e){return false;}
    }
    private static void copy(InputStream source,File dest,long offset,AtomicBoolean cancel,Progress progress)throws IOException{
        long length=offset;int prev=(int)(100L*length/SIZE);
        progress.update(prev);
        try(InputStream in=new BufferedInputStream(source);FileOutputStream out=new FileOutputStream(dest,offset>0)){
            byte[] buf=new byte[256*1024];int n;
            while((n=in.read(buf))!=-1){
                checkCancel(cancel);
                if(length+n>SIZE)throw new IOException("Unerwartete Modellgrösse.");
                out.write(buf,0,n);length+=n;
                int percent=(int)(100L*length/SIZE);if(percent!=prev){progress.update(percent);prev=percent;}
            }
            out.getFD().sync();
        }
        checkCancel(cancel);
        if(length!=SIZE)throw new EOFException("Modellübertragung unvollständig.");
    }
    private static void verifyAndInstall(Context c,File part,AtomicBoolean cancel,Progress progress)throws Exception{
        checkCancel(cancel);
        if(part.length()!=SIZE)throw new IOException("Modellübertragung unvollständig.");
        progress.update(100);
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new BufferedInputStream(new FileInputStream(part))){
            byte[] buf=new byte[256*1024];int n;
            while((n=in.read(buf))!=-1){checkCancel(cancel);md.update(buf,0,n);}
        }
        StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
        checkCancel(cancel);
        if(!SHA.equals(hex.toString())){
            part.delete();
            throw new IOException("Modell-Prüfsumme stimmt nicht. Bitte erneut herunterladen oder die richtige Datei auswählen.");
        }
        if(!part.renameTo(model(c)))throw new IOException("Geprüftes Modell konnte nicht aktiviert werden.");
    }
    static synchronized void download(Context c,AtomicBoolean cancel,Progress progress)throws Exception{
        if(ready(c))return;
        File part=partial(c);
        if(part.length()>SIZE&&!part.delete())throw new IOException("Ungültiger Teildownload kann nicht entfernt werden.");
        space(c,SIZE-part.length());
        IOException last=null;
        for(int attempt=0;part.length()<SIZE&&attempt<4;attempt++){
            checkCancel(cancel);
            try{
                downloadOnce(c,part,cancel,progress);
            }catch(IOException e){
                checkCancel(cancel);last=e;
                if(part.length()==SIZE)break;
                if(attempt<3){
                    for(int wait=0;wait<(attempt+1)*10;wait++){checkCancel(cancel);Thread.sleep(200);}
                }
            }
        }
        if(part.length()!=SIZE)throw new IOException("Download unterbrochen. "+partialPercent(c)+" % gespeichert. Erneut starten zum Fortsetzen oder Modelldatei importieren. "+(last==null?"":last.getMessage()),last);
        verifyAndInstall(c,part,cancel,progress);
    }
    private static void downloadOnce(Context c,File part,AtomicBoolean cancel,Progress progress)throws Exception{
        long offset=part.length();
        HttpsURLConnection con=null;
        try{
            java.net.URL url=new java.net.URL(URL);
            for(int redirects=0;;redirects++){
                checkCancel(cancel);
                if(!"https".equals(url.getProtocol()))throw new IOException("Unsichere Modelladresse.");
                con=(HttpsURLConnection)url.openConnection();con.setConnectTimeout(20000);con.setReadTimeout(45000);
                con.setRequestProperty("Accept-Encoding","identity");
                if(offset>0)con.setRequestProperty("Range","bytes="+offset+"-");
                con.setInstanceFollowRedirects(false);
                int status=con.getResponseCode();
                if(status>=300&&status<400&&redirects<8){
                    String location=con.getHeaderField("Location");con.disconnect();con=null;
                    if(location==null)throw new IOException("Download-Weiterleitung ungültig.");
                    url=new java.net.URL(url,location);continue;
                }
                if(status==206){
                    if(!validRange(con.getHeaderField("Content-Range"),offset,SIZE))throw new IOException("Server liefert einen falschen Downloadbereich.");
                }else if(status==200){
                    // Endpoint ignored Range. Overwrite, never append a full response.
                    if(offset>0){space(c,SIZE-offset);offset=0;}
                }else throw new IOException("Modell-Download nicht verfügbar (HTTP "+status+").");
                break;
            }
            copy(con.getInputStream(),part,offset,cancel,progress);
        }finally{if(con!=null)con.disconnect();}
    }
    static synchronized void importModel(Context c,Uri uri,AtomicBoolean cancel,Progress progress)throws Exception{
        if(ready(c))return;
        File part=partial(c),temp=new File(c.getFilesDir(),"gemma-4-E2B-it.import");
        // A user-selected import replaces any incomplete download, never the wine database.
        if(temp.exists()&&!temp.delete())throw new IOException("Alter Import kann nicht entfernt werden.");
        if(part.exists()&&!part.delete())throw new IOException("Teildownload kann nicht freigegeben werden.");
        space(c,SIZE);
        try{
            InputStream in=c.getContentResolver().openInputStream(uri);
            if(in==null)throw new IOException("Modelldatei konnte nicht geöffnet werden.");
            copy(in,temp,0,cancel,progress);
            verifyAndInstall(c,temp,cancel,progress);
        }finally{if(temp.exists())temp.delete();}
    }
}
