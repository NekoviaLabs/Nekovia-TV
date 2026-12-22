package ru.nekovia.tv;

import android.os.*;
import java.util.concurrent.*;

final class OnlineFeatures {
    interface View {
        void onCredential(Pairing.Credential credential);
        void onRelease(ReleaseUpdate.Info release);
        void onAuthExpired();
        default void onOnlineScheduleChanged(){}
    }
    private final View view;
    private final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    final ExecutorService updateIo=Executors.newSingleThreadExecutor();
    final ExecutorService downloadIo=Executors.newSingleThreadExecutor();
    private int generation;
    private String origin="", refresh="", access="", client="";
    private long refreshAt, retryAt, checkAt, blockedUntil, lastRefreshSuccess;
    private int refreshFailures;
    private boolean refreshing, checking, closed, beta;
    private int channelGeneration;
    void setBeta(boolean value){
        if(value==beta)return;
        beta=value;channelGeneration++;checkAt=0;checking=false;view.onRelease(null);view.onOnlineScheduleChanged();
    }
    OnlineFeatures(View view){this.view=view;}

    void configure(String origin, String refresh, String manual, Pairing.Credential credential,String client) {
        generation++;
        this.origin=origin;this.refresh=refresh;this.client=credential==null?client:credential.client;
        access=credential==null?manual:credential.access;
        refreshAt=credential==null?0:credential.refreshAt;
        retryAt=0;refreshing=false;refreshFailures=0;lastRefreshSuccess=credential==null?0:SystemClock.elapsedRealtime();view.onOnlineScheduleChanged();
    }
    String access(){return access;}
    String origin(){return origin;}
    boolean paired(){return !refresh.isEmpty();}
    long nextRefreshDue(){return closed||refresh.isEmpty()||refreshing?Long.MAX_VALUE:Math.max(refreshAt,retryAt);}
    void unauthorized(){
        if(!paired()||refreshing)return;
        long now=SystemClock.elapsedRealtime();
        if(lastRefreshSuccess>0&&now-lastRefreshSuccess<10000L){view.onAuthExpired();return;}
        refreshAt=0;refreshIfDue();
    }
    void refreshIfDue(){
        long now=SystemClock.elapsedRealtime();
        if(closed||refresh.isEmpty()||refreshing||now<refreshAt||now<retryAt)return;
        refreshing=true;view.onOnlineScheduleChanged();int g=generation;String server=origin, token=refresh, clientId=client;
        io.execute(()->{
            Pairing.Credential fresh=null; boolean invalid=false;
            try {fresh=Pairing.refresh(server,token,clientId);}
            catch(RemoteHttp.Status e){invalid=e.code==400||e.code==401;}
            catch(Exception ignored){}
            Pairing.Credential result=fresh;boolean expired=invalid;
            ui.post(()->{
                if(closed||g!=generation)return;
                refreshing=false;
                if(expired){view.onAuthExpired();view.onOnlineScheduleChanged();return;}
                if(result==null){retryAt=SystemClock.elapsedRealtime()+Math.min(900000L,60000L*(1L<<Math.min(4,refreshFailures++)));view.onOnlineScheduleChanged();return;}
                refresh=result.refresh;access=result.access;refreshAt=result.refreshAt;client=result.client;refreshFailures=0;retryAt=0;lastRefreshSuccess=SystemClock.elapsedRealtime();
                view.onCredential(result);view.onOnlineScheduleChanged();
            });
        });
    }
    long nextCheckDue(){return closed||checking?Long.MAX_VALUE:Math.max(checkAt,blockedUntil);}
    void check(long installed,boolean force,java.util.function.Consumer<String> message){
        long now=SystemClock.elapsedRealtime();
        if(closed||checking||(!force&&now<checkAt))return;
        if(now<blockedUntil){if(force)message.accept("GitHub ограничил запросы. Попробуйте позже.");return;}
        checking=true;
        final boolean selectedBeta=beta;
        final int requestGeneration=channelGeneration;
        checkAt=now+3600000L;
        updateIo.execute(()->{
            ReleaseUpdate.Info next=null;
            boolean usable=true,limited=false;
            String status;
            try{
                next=ReleaseUpdate.check(installed,selectedBeta);
                status=next==null?"Установлена актуальная версия":"Доступна версия "+next.name;
            }catch(RemoteHttp.Status e){
                usable=e.code==404;
                limited=e.code==403||e.code==429;
                status=usable?"Публичных релизов пока нет":
                    limited?"GitHub ограничил запросы. Попробуйте позже.":"GitHub недоступен (HTTP "+e.code+")";
            }catch(Exception e){usable=false;status="Не удалось проверить релиз GitHub";}
            final ReleaseUpdate.Info result=next;
            final boolean publish=usable,rateLimited=limited;
            final String reply=status;
            ui.post(()->{if(closed||requestGeneration!=channelGeneration)return;checking=false;
                if(rateLimited)blockedUntil=SystemClock.elapsedRealtime()+3600000L;
                else if(!publish)checkAt=SystemClock.elapsedRealtime()+300000L;
                if(publish)view.onRelease(result);
                if(force)message.accept(reply);
                view.onOnlineScheduleChanged();
            });
        });
    }

    void close(){closed=true;generation++;io.shutdownNow();updateIo.shutdownNow();downloadIo.shutdownNow();}
}
