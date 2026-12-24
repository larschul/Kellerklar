// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.File;
import java.util.Collections;
import java.util.concurrent.*;
import com.google.ai.edge.litertlm.Backend;
import com.google.ai.edge.litertlm.Engine;
import com.google.ai.edge.litertlm.EngineConfig;
import com.google.ai.edge.litertlm.Conversation;
import com.google.ai.edge.litertlm.ConversationConfig;
import com.google.ai.edge.litertlm.SamplerConfig;
import com.google.ai.edge.litertlm.Contents;
import com.google.ai.edge.litertlm.Content;

/** Native VLM runs in its own app process, so a driver failure cannot corrupt the cellar UI/database. */
public final class LocalVisionService extends Service {
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private Engine engine;
    private Messenger messenger;
    @Override public void onCreate(){
        super.onCreate();
        messenger=new Messenger(new Handler(Looper.getMainLooper(),m->{
            if(m.what!=1||m.replyTo==null)return false;
            Bundle args=m.getData();String path=args.getString("path","");int id=args.getInt("id");
            Messenger receiver=m.replyTo;
            work.execute(()->{
                Bundle result=new Bundle();result.putInt("id",id);
                try {
                    File picture=new File(path);
                    if(!picture.getCanonicalPath().startsWith(getCacheDir().getCanonicalPath()+File.separator)||!picture.isFile())
                        throw new IllegalArgumentException("Foto nicht verfügbar.");
                    if(!VisionModelStore.ready(this))throw new IllegalStateException("Lokales Modell nicht installiert.");
                    if(engine==null){
                        Engine candidate=new Engine(new EngineConfig(VisionModelStore.model(this).getAbsolutePath(),
                            new Backend.CPU(4,null),new Backend.GPU(),null,4096,1,getCacheDir().getAbsolutePath()));
                        try{candidate.initialize();engine=candidate;}
                        catch(Exception ex){try{candidate.close();}catch(Exception ignored){}throw ex;}
                    }
                    ConversationConfig cfg=new ConversationConfig(null,Collections.emptyList(),Collections.emptyList(),
                        new SamplerConfig(1,1.0,0.0,0),false,null,Collections.emptyMap(),null,false,700,null,false);
                    try(Conversation conv=engine.createConversation(cfg)){
                        Contents contents=Contents.Companion.of(new Content.ImageFile(picture.getAbsolutePath()),new Content.Text(AiLabel.PROMPT));
                        String raw=conv.sendMessage(com.google.ai.edge.litertlm.Message.Companion.user(contents)).toString();
                        result.putString("raw",raw);
                    }
                }catch(Throwable e){
                    result.putString("error","Lokale Bildanalyse fehlgeschlagen. Prüfe Speicher oder wähle Cloud ausdrücklich.");
                    if(engine!=null){try{engine.close();}catch(Throwable ignored){}engine=null;}
                }
                android.os.Message response=android.os.Message.obtain(null,2);response.setData(result);
                try{receiver.send(response);}catch(RemoteException ignored){}
            });
            return true;
        }));
    }
    @Override public IBinder onBind(Intent i){return messenger.getBinder();}
    @Override public void onDestroy(){
        work.execute(()->{if(engine!=null){try{engine.close();}catch(Throwable ignored){}engine=null;}});
        work.shutdown();super.onDestroy();
    }
}
