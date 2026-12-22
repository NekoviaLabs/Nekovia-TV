package ru.nekovia.tv;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import org.json.JSONObject;

final class Pairing {
    private static final String FORM="application/x-www-form-urlencoded";
    // Independent of the Activity's executor. Idle workers exit; queue and concurrency are bounded.
    private static final java.util.concurrent.ThreadPoolExecutor CLEANUP=new java.util.concurrent.ThreadPoolExecutor(
        0,2,20L,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(16),
        r->{Thread t=new Thread(r,"ha-revoke");t.setDaemon(true);return t;},new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
    static void cleanup(String origin,String refresh){
        if(refresh==null||refresh.isEmpty())return;
        CLEANUP.execute(()->{try{revoke(origin,refresh);}catch(Exception ignored){}});
    }
    static final class Credential {
        final String access, refresh, client;
        final long refreshAt;
        Credential(JSONObject response,String oldRefresh,String client)throws Exception{
            access=response.getString("access_token");refresh=response.optString("refresh_token",oldRefresh);this.client=client;
            long lifetime=response.getLong("expires_in");
            if(access.isEmpty()||refresh.isEmpty()||lifetime<1||lifetime>86400)throw new IllegalArgumentException();
            refreshAt=SystemClock.elapsedRealtime()+Math.max(1,lifetime-Math.min(120,lifetime/4))*1000L;
        }
    }
    static final class Session{
        final String origin;
        final long deadline;
        private final HaPairCallback callback;
        private Credential pending;
        private volatile boolean cancelled;
        Session(String raw)throws Exception{
            origin=HaOrigin.wire(raw);deadline=SystemClock.elapsedRealtime()+300000L;callback=new HaPairCallback(origin,HaPairCallback.localAddress(origin));
        }
        String phoneUrl(){return callback.link;}
        Bitmap qr(int size)throws Exception{
            com.google.zxing.common.BitMatrix m=new QRCodeWriter().encode(phoneUrl(),BarcodeFormat.QR_CODE,size,size);
            int w=m.getWidth(),h=m.getHeight();int[] pixels=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
            return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        }
        Credential pollVerified()throws Exception{
            Credential p;
            synchronized(this){if(expired()){cancel();return null;}p=pending;}
            if(p==null){
                // Only one polling worker enters this path; the code is consumed before exchange.
                String exchanged=callback.takeCode();
                if(exchanged==null)return null;
                try{p=new Credential(RemoteHttp.json(origin,"/auth/token","","grant_type=authorization_code&client_id="+Uri.encode(callback.client)+"&code="+Uri.encode(exchanged)+"&code_verifier="+Uri.encode(callback.verifier),FORM),"",callback.client);}
                catch(Exception e){cancel();throw e;}
                synchronized(this){
                    if(expired()){cleanup(origin,p.refresh);return null;}
                    pending=p;
                }
            }
            try{RemoteHttp.json(origin,"/api/",p.access,null,null);}
            catch(RemoteHttp.Status e){if(e.code>=400&&e.code<500&&e.code!=429)cancel();throw e;}
            synchronized(this){if(expired()){cancel();return null;}return p==pending?p:null;}
        }
        // Keep ownership until durable commit. Cancel cannot revoke a committed grant.
        synchronized boolean commit(Credential credential,java.util.function.BooleanSupplier persistence){
            if(expired()||pending!=credential){cancel();return false;}
            boolean saved;
            try{saved=persistence.getAsBoolean();}catch(RuntimeException e){saved=false;}
            if(saved){pending=null;callback.close();cancelled=true;return true;}
            cancel();return false;
        }
        boolean expired(){return cancelled||SystemClock.elapsedRealtime()>=deadline;}
        synchronized void cancel(){
            cancelled=true;callback.close();
            Credential p=pending;pending=null;
            if(p!=null)cleanup(origin,p.refresh);
        }
        void discardPending(){cancel();}

    }
    static Credential refresh(String origin,String token,String client)throws Exception{
        if(client.isEmpty())throw new IllegalArgumentException("Unbound refresh");String id=client;
        return new Credential(RemoteHttp.json(origin,"/auth/token","","grant_type=refresh_token&client_id="+Uri.encode(id)+"&refresh_token="+Uri.encode(token),FORM),token,id);
    }
    static void revoke(String origin,String token)throws Exception{
        java.net.HttpURLConnection c=RemoteHttp.open(origin,"/auth/revoke","");
        java.util.concurrent.ScheduledFuture<?> limit=RemoteHttp.limit(c,18000);
        try{byte[] data=("token="+Uri.encode(token)).getBytes(java.nio.charset.StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type",FORM);c.setFixedLengthStreamingMode(data.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(data);}
            if(c.getResponseCode()!=200)throw new java.io.IOException();
        }finally{limit.cancel(false);c.disconnect();}
    }
}
