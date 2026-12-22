package ru.nekovia.tv;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.net.ssl.HttpsURLConnection;

/** Yandex OAuth verification code shown on the phone and exchanged on this TV. */
final class YandexQrLogin {
    static final String CLIENT_ID="b31b8d459d2d4f20b42d0a82eb669aad";
    static final String REDIRECT="https://oauth.yandex.ru/verification_code";
    private static final String OAUTH="https://oauth.yandex.ru";
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final long LIFETIME=TimeUnit.MINUTES.toNanos(10);
    private static final long IO_DEADLINE=TimeUnit.SECONDS.toNanos(16);

    static Session begin(){
        byte[] random=new byte[32];RANDOM.nextBytes(random);
        return new Session(base64(random),System::nanoTime,YandexQrLogin::post);
    }
    private static String base64(byte[] value){
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
    private static String challenge(String verifier){
        try{return base64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException("PKCE unavailable");}
    }
    private static String form(String... pairs){
        StringBuilder text=new StringBuilder();
        try{
            for(int i=0;i<pairs.length;i+=2){
                if(i!=0)text.append('&');
                text.append(pairs[i]).append('=').append(URLEncoder.encode(pairs[i+1],"UTF-8"));
            }
            return text.toString();
        }catch(UnsupportedEncodingException impossible){throw new AssertionError();}
    }

    static boolean acceptsCode(String code){
        // Authorization codes are opaque. Preserve case and accept both the old
        // numeric form and the letter/digit form returned by Yandex.
        return code!=null&&code.length()<=256&&code.matches("[A-Za-z0-9._~+/-]{7,256}={0,2}");
    }

    static final class Credential {
        final String accessToken;
        final long expiresInSeconds,expiresAtMs;
        private Credential(String accessToken,long expiresInSeconds,long issuedAtMs){
            this.accessToken=accessToken;this.expiresInSeconds=expiresInSeconds;
            this.expiresAtMs=Math.addExact(issuedAtMs,Math.multiplyExact(expiresInSeconds,1000L));
        }
        // Encrypt this complete record using Secrets rather than saving expiry separately.
        String stored(){try{return new JSONObject().put("version",1).put("access_token",accessToken).put("expires_at_ms",expiresAtMs).toString();}catch(Exception e){throw new IllegalStateException("Cannot serialize OAuth credential");}}
    }
    static final class Stored {
        final String token;final long expiresAtMs;
        private Stored(String token,long expiresAtMs){this.token=token;this.expiresAtMs=expiresAtMs;}
        boolean expired(long nowMs){return expiresAtMs>0&&nowMs>=expiresAtMs;}
        // Old installations and manually entered tokens have unknown expiry, never assume expired.
        static Stored decode(String raw){
            if(raw==null||raw.isEmpty())return new Stored("",0);
            if(raw.matches("[A-Za-z0-9._~+/-]{16,2048}={0,2}"))return new Stored(raw,0);
            try{
                JSONObject obj=new JSONObject(raw);String token=obj.optString("access_token","");
                long expiry=obj.optLong("expires_at_ms",0);
                if(obj.optInt("version")==1&&token.matches("[A-Za-z0-9._~+/-]{16,2048}={0,2}")&&expiry>0)return new Stored(token,expiry);
            }catch(Exception ignored){}
            return new Stored("",0);
        }
    }
    static final class Failure extends Exception {
        final String userMessage;
        Failure(String userMessage){super(userMessage);this.userMessage=userMessage;}
    }
    interface Transport { Credential exchange(String body) throws Failure; }
    static final class Session {
        final String authorizationUrl;
        private final LongSupplier clock;
        private final Transport transport;
        private final long created;
        private String verifier;
        private boolean running;
        Session(String verifier,LongSupplier clock,Transport transport){
            this.verifier=verifier;this.clock=clock;this.transport=transport;this.created=clock.getAsLong();
            authorizationUrl=OAUTH+"/authorize?"+form("response_type","code","client_id",CLIENT_ID,
                "redirect_uri",REDIRECT,"scope","iot:view iot:control","force_confirm","yes",
                "code_challenge",challenge(verifier),"code_challenge_method","S256");
        }
        synchronized void cancel(){verifier=null;}
        private void requireAvailable() throws Failure {
            if(verifier==null||clock.getAsLong()-created>=LIFETIME){
                verifier=null;throw new Failure("Сеанс входа завершён. Откройте новый QR-код.");
            }
        }
        Credential exchange(String rawCode) throws Failure {
            String code=rawCode==null?"":rawCode.trim();
            String body;
            synchronized(this){
                requireAvailable();
                if(running)throw new Failure("Подождите, код уже проверяется.");
                if(!acceptsCode(code))throw new Failure("Введите код подтверждения целиком, без ссылки и пробелов.");
                running=true;
                body=form("grant_type","authorization_code","client_id",CLIENT_ID,"code",code,"code_verifier",verifier);
            }
            try{
                Credential token=transport.exchange(body);
                synchronized(this){requireAvailable();verifier=null;}
                return token;
            }finally{synchronized(this){running=false;}}
        }
    }

    // Only the official fixed host. Never forward credentials through a redirect.
    private static Credential post(String body) throws Failure {
        HttpsURLConnection c=null;
        try{
            c=(HttpsURLConnection)new URL(OAUTH+"/token").openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);c.setReadTimeout(6000);
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
            c.setRequestProperty("Accept","application/json");
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            long start=System.nanoTime();
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status>=300&&status<400)throw new Failure("Служба входа Яндекса вернула неожиданный ответ.");
            InputStream raw=status>=400?c.getErrorStream():c.getInputStream();
            if(raw==null)return parse(status,"");
            try(InputStream in=raw;ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] buf=new byte[1024];int n;
                while((n=in.read(buf))!=-1){
                    if(System.nanoTime()-start>IO_DEADLINE||data.size()+n>16384)throw new IOException();
                    data.write(buf,0,n);
                }
                return parse(status,data.toString("UTF-8"));
            }
        }catch(IOException e){throw new Failure("Нет связи со службой входа Яндекса. Проверьте интернет на ТВ.");}
        finally{if(c!=null)c.disconnect();}
    }
    static Credential parse(int status,String body) throws Failure {
        JSONObject data=null;
        try{data=new JSONObject(body);}catch(Exception ignored){}
        if(status!=200){
            String error=data==null?"":data.optString("error");
            switch(error){
                case "bad_verification_code":
                case "invalid_grant":throw new Failure("Код не принят или истёк. Проверьте цифры или откройте новый QR-код.");
                case "invalid_client":
                case "unauthorized_client":
                case "invalid_scope":throw new Failure("Яндекс не разрешил вход для Nekovia TV. Сообщите об этом разработчику.");
                case "authorization_pending":throw new Failure("Сначала подтвердите доступ на странице Яндекса.");
                default:throw new Failure(status==429?"Слишком много попыток. Попробуйте позже.":"Служба входа Яндекса временно недоступна.");
            }
        }
        if(data==null||!data.optString("token_type").equalsIgnoreCase("bearer"))
            throw new Failure("Служба входа Яндекса вернула неожиданный ответ.");
        String token=data.optString("access_token","");
        long expiry=data.optLong("expires_in",0);
        if(!token.matches("[A-Za-z0-9._~+/-]{16,2048}={0,2}")||expiry<=0)
            throw new Failure("Служба входа Яндекса не выдала действительный токен.");
        // Per Yandex, scope is optional and appears when the granted set is reduced.
        if(data.has("scope")){
            java.util.List<String> granted=java.util.Arrays.asList(data.optString("scope","").trim().split("\\s+"));
            if(!granted.contains("iot:view")||!granted.contains("iot:control"))
                throw new Failure("Для «Дома с Алисой» разрешите просмотр и управление устройствами.");
        }
        try{return new Credential(token,expiry,System.currentTimeMillis());}
        catch(ArithmeticException e){throw new Failure("Служба входа Яндекса вернула неожиданный срок действия токена.");}
    }
}
