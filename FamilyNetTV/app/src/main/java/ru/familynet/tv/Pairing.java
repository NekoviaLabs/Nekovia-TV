package ru.familynet.tv;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Base64;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import java.security.*;
import org.json.JSONObject;

final class Pairing {
    private static final String API = "/api/familynet_tv/pair";
    private static final String FORM = "application/x-www-form-urlencoded";

    static final class Credential {
        final String access, refresh;
        final long refreshAt;
        Credential(JSONObject response, String oldRefresh) throws Exception {
            access = response.getString("access_token");
            refresh = response.optString("refresh_token", oldRefresh);
            long lifetime = response.getLong("expires_in");
            if (access.isEmpty() || refresh.isEmpty() || lifetime < 1 || lifetime > 86400) throw new IllegalArgumentException();
            refreshAt = SystemClock.elapsedRealtime() + Math.max(1, lifetime - Math.min(120, lifetime / 4)) * 1000L;
        }
    }

    static final class Session {
        final String origin, id, phone, tv, verifier;
        final long deadline;
        private String code;
        private Credential pending;
        Session(String raw) throws Exception {
            origin = RemoteHttp.origin(raw);
            String challenge;
            verifier = random();
            challenge = encoded(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
            tv = random();
            long start = SystemClock.elapsedRealtime();
            JSONObject answer = RemoteHttp.json(origin, API + "/begin", "", new JSONObject()
                .put("tv", tv).put("challenge", challenge).put("origin",origin).toString(), "application/json");
            id = answer.getString("id");
            phone = answer.getString("phone");
            if (!id.matches("[A-Za-z0-9_-]{43}") || !phone.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException();
            deadline = start + 5 * 60 * 1000L;
        }
        String phoneUrl(){return origin + API + "/phone#id=" + id + "&key=" + phone;}
        Bitmap qr(int size) throws Exception {
            com.google.zxing.common.BitMatrix m = new QRCodeWriter().encode(phoneUrl(), BarcodeFormat.QR_CODE, size, size);
            int w = m.getWidth(), h = m.getHeight();
            int[] pixels = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) pixels[y*w+x] = m.get(x,y) ? Color.BLACK : Color.WHITE;
            return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
        }
        Credential pollVerified() throws Exception {
            if(pending==null){
                if(code==null){
                    JSONObject answer = RemoteHttp.json(origin, API + "/poll", "", new JSONObject()
                        .put("id", id).put("tv", tv).toString(), "application/json");
                    if(!answer.has("code"))return null;
                    code=answer.getString("code");
                }
                pending=new Credential(RemoteHttp.json(origin, "/auth/token", "",
                    "grant_type=authorization_code&client_id=" + Uri.encode(client(origin))
                    + "&code=" + Uri.encode(code) + "&code_verifier=" + Uri.encode(verifier), FORM), "");
                code=null;
            }
            try{
                if(!RemoteHttp.json(origin,API+"/verify",pending.access,null,null).optBoolean("ok"))
                    throw new java.io.IOException("Authorization not verified");
            }catch(RemoteHttp.Status e){
                if(e.code>=400&&e.code<500&&e.code!=429)discardPending();
                throw e;
            }
            Credential verified=pending;
            pending=null;
            return verified;
        }
        void discardPending(){
            if(pending==null)return;
            Credential credential=pending;
            pending=null;
            try{Pairing.revoke(origin,credential.refresh);}catch(Exception ignored){}
        }
    }

    static Credential refresh(String origin, String token) throws Exception {
        return new Credential(RemoteHttp.json(origin, "/auth/token", "",
            "grant_type=refresh_token&client_id=" + Uri.encode(client(origin))
            + "&refresh_token=" + Uri.encode(token), FORM), token);
    }

    static void revoke(String origin, String token) throws Exception {
        java.net.HttpURLConnection c = RemoteHttp.open(origin, "/auth/revoke", "");
        try {
            byte[] data = ("token=" + Uri.encode(token)).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", FORM);
            c.setFixedLengthStreamingMode(data.length);
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(data); }
            if (c.getResponseCode() != 200) throw new java.io.IOException();
        } finally { c.disconnect(); }
    }

    private static String client(String origin) { return origin + API + "/phone"; }
    private static String random() { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); return encoded(b); }
    private static String encoded(byte[] b) { return Base64.encodeToString(b, Base64.NO_PADDING | Base64.NO_WRAP | Base64.URL_SAFE); }
}
