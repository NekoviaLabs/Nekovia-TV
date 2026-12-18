package ru.familynet.tv;

import android.content.Context;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.JSONObject;

final class ReleaseUpdate {
    private static final String API = "/api/familynet_tv/releases/";

    static final class Info {
        final long code, id;
        final int size;
        final String name, hash;
        Info(JSONObject json) throws Exception {
            code=json.getLong("version_code"); id=json.getLong("asset_id"); size=json.getInt("size");
            name=json.getString("version_name"); hash=json.getString("sha256");
            if (id<=0 || code<=0 || size<=0 || size>UpdateServer.MAX_BYTES
                    || !name.matches("[0-9]+\\.[0-9]+\\.[0-9]+-b[0-9]+") || !hash.matches("[a-f0-9]{64}")) throw new IOException();
        }
    }

    static Info check(String origin, String access, long installed) throws Exception {
        Info info = new Info(RemoteHttp.json(origin, API+"latest", access, null, null));
        return info.code > installed ? info : null;
    }

    static void download(Context context, String origin, String access, Info expected) throws Exception {
        File temp = File.createTempFile("update-remote-", ".apk", context.getCacheDir());
        try {
            HttpURLConnection c = RemoteHttp.open(origin, API+"apk/"+expected.id, access);
            try {
                c.setReadTimeout(20000);
                if(c.getResponseCode()!=200 || c.getContentLengthLong()!=expected.size) throw new IOException();
                MessageDigest hash = MessageDigest.getInstance("SHA-256");
                try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(temp)) {
                    byte[] buf=new byte[32768]; int total=0;
                    for(int n;(n=in.read(buf))!=-1;) {
                        total+=n;
                        if(total>expected.size || Thread.currentThread().isInterrupted()) throw new IOException();
                        hash.update(buf,0,n); out.write(buf,0,n);
                    }
                    if(total!=expected.size) throw new IOException();
                }
                StringBuilder hex=new StringBuilder();
                for(byte b:hash.digest()) hex.append(String.format(Locale.ROOT,"%02x",b & 255));
                if(!expected.hash.contentEquals(hex)) throw new IOException("Не совпадает контрольная сумма APK");
                android.content.pm.PackageInfo apk=UpdateServer.validate(context,temp);
                if(UpdateServer.versionCode(apk)!=expected.code || !expected.name.equals(apk.versionName)) throw new IOException("Версия APK не совпадает с релизом");
                if(!temp.renameTo(new File(context.getCacheDir(),"update.apk"))) throw new IOException();
            } finally { c.disconnect(); }
        } finally { temp.delete(); }
    }
}
