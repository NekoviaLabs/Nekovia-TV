package ru.familynet.tv;

import android.os.*;
import java.util.concurrent.*;

final class OnlineFeatures {
    interface View {
        void onCredential(Pairing.Credential credential);
        void onRelease(ReleaseUpdate.Info release);
        void onAuthExpired();
    }
    private final View view;
    private final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    private int generation;
    private String origin="", refresh="", access="";
    private long refreshAt, retryAt, checkAt;
    private boolean refreshing, checking, closed;
    OnlineFeatures(View view){this.view=view;}

    void configure(String origin, String refresh, String manual, Pairing.Credential credential) {
        generation++;
        this.origin=origin;this.refresh=refresh;
        access=credential==null?manual:credential.access;
        refreshAt=credential==null?0:credential.refreshAt;
        retryAt=checkAt=0;refreshing=checking=false;
        view.onRelease(null);
    }
    String access(){return access;}
    String origin(){return origin;}
    boolean paired(){return !refresh.isEmpty();}
    void unauthorized(){if(paired()&&!refreshing){refreshAt=0;retryAt=0;refreshIfDue();}}
    void refreshIfDue(){
        long now=SystemClock.elapsedRealtime();
        if(closed||refresh.isEmpty()||refreshing||now<refreshAt||now<retryAt)return;
        refreshing=true;int g=generation;String server=origin, token=refresh;
        io.execute(()->{
            Pairing.Credential fresh=null; boolean invalid=false;
            try {fresh=Pairing.refresh(server,token);}
            catch(RemoteHttp.Status e){invalid=e.code==400||e.code==401||e.code==403;}
            catch(Exception ignored){}
            Pairing.Credential result=fresh;boolean expired=invalid;
            ui.post(()->{
                if(closed||g!=generation)return;
                refreshing=false;
                if(expired){view.onAuthExpired();return;}
                if(result==null){retryAt=SystemClock.elapsedRealtime()+60000L;return;}
                refresh=result.refresh;access=result.access;refreshAt=result.refreshAt;
                if(checkAt==Long.MAX_VALUE)checkAt=0;
                view.onCredential(result);
            });
        });
    }
    void check(long installed, boolean force, java.util.function.Consumer<String> message){
        // Public release source is not enabled in the staging snapshot.
        // Never send Home Assistant credentials to GitHub.
        if(force)message.accept("Публичный канал обновлений ещё не подключён");
    }

    void close(){closed=true;generation++;io.shutdownNow();}
}
