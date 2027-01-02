// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.*;
import android.os.*;
import java.io.*;

/** UI-side connection to the separate inference process. Holds no photo after completion. */
final class LocalVisionClient implements AutoCloseable {
    interface Callback { void done(String raw,String error); }
    private final Context context;
    private Messenger remote;
    private boolean bound;
    private Callback callback;
    private File file;
    private int id;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Messenger replies=new Messenger(new Handler(Looper.getMainLooper(),m->{
        Bundle b=m.getData();if(m.what==2&&b.getInt("id")==id&&callback!=null)complete(b.getString("raw"),b.getString("error"));
        return true;
    }));
    private final Runnable timeout=()->{complete(null,"Lokale Analyse dauerte zu lange. Foto bleibt erhalten.");disconnect();};
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder service){remote=new Messenger(service);send();}
        @Override public void onServiceDisconnected(ComponentName name){remote=null;complete(null,"Lokale KI wurde vom Gerät beendet. Foto bleibt erhalten.");disconnect();}
        @Override public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
        @Override public void onNullBinding(ComponentName name){onServiceDisconnected(name);}
    };
    LocalVisionClient(Context c){context=c.getApplicationContext();}
    void infer(byte[] jpeg,Callback cb){
        if(callback!=null){cb.done(null,"Es läuft bereits eine KI-Analyse.");return;}
        try{
            file=File.createTempFile("ki-label-", ".jpg",context.getCacheDir());
            try(FileOutputStream out=new FileOutputStream(file)){out.write(jpeg);}
            callback=cb;id++;handler.postDelayed(timeout,180000);
            if(remote!=null){send();return;}
            if(!bound){
                bound=context.bindService(new Intent(context,LocalVisionService.class),connection,Context.BIND_AUTO_CREATE);
                if(!bound)complete(null,"Lokale KI konnte nicht gestartet werden.");
            }
        }catch(Exception e){if(callback!=null)complete(null,"Lokale KI konnte nicht gestartet werden.");else{if(file!=null)file.delete();file=null;cb.done(null,"Foto konnte nicht vorbereitet werden.");}}
    }
    private void send(){
        if(remote==null||callback==null||file==null)return;
        try{
            Message msg=Message.obtain(null,1);Bundle data=new Bundle();
            data.putString("path",file.getAbsolutePath());data.putInt("id",id);msg.setData(data);msg.replyTo=replies;remote.send(msg);
        }catch(RemoteException e){complete(null,"Lokale KI nicht erreichbar.");disconnect();}
    }
    private void complete(String raw,String err){
        handler.removeCallbacks(timeout);Callback cb=callback;callback=null;
        if(file!=null)file.delete();file=null;
        if(cb!=null)cb.done(raw,err);
    }
    private void disconnect(){
        if(bound){try{context.unbindService(connection);}catch(Exception ignored){}bound=false;}remote=null;
    }
    void cancel(){
        handler.removeCallbacks(timeout);callback=null;id++;if(file!=null)file.delete();file=null;disconnect();
    }
    @Override public void close(){cancel();}
}
