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
        private String code;
        private volatile boolean cancelled;
        Session(String raw)throws Exception{
            origin=RemoteHttp.origin(raw);callback=new HaPairCallback(origin,HaPairCallback.localAddress(origin));
            deadline=SystemClock.elapsedRealtime()+300000L;
        }
        String phoneUrl(){return callback.link;}
        Bitmap qr(int size)throws Exception{
            com.google.zxing.common.BitMatrix m=new QRCodeWriter().encode(phoneUrl(),BarcodeFormat.QR_CODE,size,size);
            int w=m.getWidth(),h=m.getHeight();int[] pixels=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
            return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        }
        Credential pollVerified()throws Exception{
            if(cancelled)return null;
            if(pending==null){
                if(code==null)code=callback.takeCode();
                if(code==null)return null;
                pending=new Credential(RemoteHttp.json(origin,"/auth/token","","grant_type=authorization_code&client_id="+Uri.encode(callback.client)+"&code="+Uri.encode(code)+"&code_verifier="+Uri.encode(callback.verifier),FORM),"",callback.client);
                code=null;
            }
            try{
                RemoteHttp.json(origin,"/api/",pending.access,null,null);
            }catch(RemoteHttp.Status e){if(e.code>=400&&e.code<500&&e.code!=429)discardPending();throw e;}
            if(cancelled){discardPending();return null;}
            Credential out=pending;pending=null;return out;
        }
        void cancel(){cancelled=true;callback.close();}
        void discardPending(){cancel();if(pending!=null){Credential p=pending;pending=null;try{revoke(origin,p.refresh);}catch(Exception ignored){}}}
    }
    static Credential refresh(String origin,String token,String client)throws Exception{
        String id=client.isEmpty()?origin+"/api/familynet_tv/pair/phone":client;
        return new Credential(RemoteHttp.json(origin,"/auth/token","","grant_type=refresh_token&client_id="+Uri.encode(id)+"&refresh_token="+Uri.encode(token),FORM),token,id);
    }
    static void revoke(String origin,String token)throws Exception{
        java.net.HttpURLConnection c=RemoteHttp.open(origin,"/auth/revoke","");
        try{byte[] data=("token="+Uri.encode(token)).getBytes(java.nio.charset.StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type",FORM);c.setFixedLengthStreamingMode(data.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(data);}
            if(c.getResponseCode()!=200)throw new java.io.IOException();
        }finally{c.disconnect();}
    }
}
