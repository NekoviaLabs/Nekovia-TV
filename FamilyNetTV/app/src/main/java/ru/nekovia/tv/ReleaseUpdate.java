package ru.nekovia.tv;

import android.content.Context;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

final class ReleaseUpdate {
    private static final int MAX_METADATA=512*1024;
    static final class Info {
        final long code;
        final int size;
        final String name, hash;
        final URI url;
        Info(long code,int size,String name,String hash,URI url){
            this.code=code;this.size=size;this.name=name;this.hash=hash;this.url=url;
        }
    }

    private static HttpURLConnection open(URI uri,int readTimeout) throws IOException {
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(6000);c.setReadTimeout(readTimeout);c.setUseCaches(false);
        c.setRequestProperty("User-Agent","Nekovia-TV");
        return c;
    }
    static Info check(long installed,boolean beta) throws Exception {
        if(!beta)return parseRelease(new JSONObject(fetch(GithubReleasePolicy.LATEST)),installed,false);
        JSONArray list=new JSONArray(fetch(GithubReleasePolicy.RECENT));
        Info best=null;
        for(int i=0;i<Math.min(10,list.length());i++){
            try{
                Info candidate=parseRelease(list.getJSONObject(i),installed,true);
                if(candidate!=null&&(best==null||candidate.code>best.code))best=candidate;
            }catch(Exception invalid){/* A non-launcher or incomplete prerelease is not an update. */}
        }
        return best;
    }
    private static String fetch(String url)throws Exception{
        HttpURLConnection c=open(URI.create(url),9000);
        try{
            c.setRequestProperty("Accept","application/vnd.github+json");
            int status=c.getResponseCode();
            if(status!=200)throw new RemoteHttp.Status(status);
            if(c.getContentLengthLong()>MAX_METADATA)throw new IOException("Release metadata too large");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];
                for(int n;(n=in.read(buf))!=-1;){if(n+out.size()>MAX_METADATA)throw new IOException();out.write(buf,0,n);}
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{c.disconnect();}
    }
    private static Info parseRelease(JSONObject release,long installed,boolean beta)throws Exception{
        if(release.optBoolean("draft",true)||!release.has("prerelease"))throw new IOException("Release not public");
        boolean prerelease=release.getBoolean("prerelease");
        if(prerelease&&!beta)throw new IOException("Not a stable release");
        String tag=release.getString("tag_name"), name=GithubReleasePolicy.name(tag,prerelease);
        JSONArray assets=release.getJSONArray("assets");
        boolean compatible=false;
        for(int i=0;i<assets.length();i++){
            if(GithubReleasePolicy.ASSET.equals(assets.getJSONObject(i).optString("name"))){compatible=true;break;}
        }
        // The pre-migration stable release has the old Android application ID.
        if(!compatible)return null;
        long code=GithubReleasePolicy.code(release.optString("body"));
        if(code<=installed)return null;
        Info result=null;
        for(int i=0;i<assets.length();i++){
            JSONObject a=assets.getJSONObject(i);
            if(!GithubReleasePolicy.ASSET.equals(a.optString("name")))continue;
            if(result!=null||!"uploaded".equals(a.optString("state")))throw new IOException("Ambiguous release asset");
            long len=a.getLong("size");
            if(len<=0||len>ApkValidation.MAX_BYTES)throw new IOException("Invalid APK size");
            result=new Info(code,(int)len,name,GithubReleasePolicy.sha256(a.optString("digest")),
                GithubReleasePolicy.asset(tag,a.optString("browser_download_url"),prerelease));
        }
        if(result==null)throw new IOException("No APK in public release");
        return result;
    }

    private static HttpURLConnection openAsset(URI start) throws IOException {
        URI url=start;
        for(int i=0;i<4;i++){
            HttpURLConnection c=open(url,20000);
            boolean keep=false;
            try{
                c.setRequestProperty("Accept","application/octet-stream");
                int status=c.getResponseCode();
                if(status==200){keep=true;return c;}
                if(status!=301&&status!=302&&status!=303&&status!=307&&status!=308)throw new RemoteHttp.Status(status);
                url=GithubReleasePolicy.redirect(url,c.getHeaderField("Location"));
            }finally{if(!keep)c.disconnect();}
        }
        throw new IOException("Too many asset redirects");
    }
    static void download(Context context,Info expected) throws Exception {
        File temp=File.createTempFile("update-remote-", ".apk", context.getCacheDir());
        try {
            HttpURLConnection c=openAsset(expected.url);
            try {
                long reported=c.getContentLengthLong();
                if(reported>=0&&reported!=expected.size)throw new IOException("APK size mismatch");
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[32768];int total=0;
                    for(int n;(n=in.read(buf))!=-1;){
                        total+=n;
                        if(total>expected.size||Thread.currentThread().isInterrupted())throw new IOException();
                        hash.update(buf,0,n);out.write(buf,0,n);
                    }
                    if(total!=expected.size)throw new IOException();
                }
                StringBuilder hex=new StringBuilder();
                for(byte b:hash.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
                if(!expected.hash.contentEquals(hex))throw new IOException("Не совпадает контрольная сумма APK");
                android.content.pm.PackageInfo apk=ApkValidation.validate(context,temp);
                if(ApkValidation.versionCode(apk)!=expected.code||!expected.name.equals(apk.versionName))
                    throw new IOException("Версия APK не совпадает с релизом");
                if(!temp.renameTo(new File(context.getCacheDir(),"update.apk")))throw new IOException();
            }finally{c.disconnect();}
        }finally{temp.delete();}
    }
}
