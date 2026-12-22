package ru.nekovia.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;

/** Single-worker, on-demand downloader. All I/O and bitmap decoding run off the UI thread. */
final class WallpaperStore {
    private static final long MANIFEST_TTL=15*60*1000L, RETRY=60*1000L, CACHE_LIMIT=32L*1024*1024;
    private static final int CATALOG_MAX=256*1024, IMAGE_MAX=2*1024*1024;
    private final Context context;
    private final File cache;
    private String currentBase="";
    private Map<String,Entry> entries=new LinkedHashMap<>();
    private long manifestNext=0;
    private static final class Entry {
        final String path,hash; final int bytes;
        Entry(String path,String hash,int bytes){this.path=path;this.hash=hash;this.bytes=bytes;}
    }
    static final class Result {
        final Bitmap bitmap; final String id,status;
        Result(Bitmap b,String i,String s){bitmap=b;id=i;status=s;}
    }
    WallpaperStore(Context context){this.context=context.getApplicationContext();cache=new File(context.getCacheDir(),"fntv-wallpapers-v1");}
    void forceRefresh(){manifestNext=0;}
    static String base(String haUrl) throws Exception {
        return HaOrigin.wire(haUrl)+"/local/familynet-tv/wallpapers/";
    }
    private static String digest(byte[] raw) throws Exception{
        byte[] h=MessageDigest.getInstance("SHA-256").digest(raw);StringBuilder b=new StringBuilder(64);
        for(byte v:h)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();
    }
    private static byte[] read(InputStream in,int max)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Too large");out.write(buf,0,n);}return out.toByteArray();
    }
    private static byte[] download(String url,int max)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection(java.net.Proxy.NO_PROXY);
        c.setConnectTimeout(3500);c.setReadTimeout(3500);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
        try{
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            if(c.getContentLengthLong()>max)throw new IOException("Too large");
            try(InputStream in=c.getInputStream()){return read(in,max);}
        }finally{c.disconnect();}
    }
    private static byte[] loadFile(File f,int max)throws Exception{try(InputStream in=new FileInputStream(f)){return read(in,max);}}
    private void save(File f,byte[] content)throws IOException{
        if(!cache.exists()&&!cache.mkdirs())throw new IOException("Cache unavailable");
        File temp=File.createTempFile("download-", ".tmp",cache);
        try{
            try(FileOutputStream out=new FileOutputStream(temp)){out.write(content);}
            if(!temp.renameTo(f))throw new IOException("Cache write failed");
        }finally{temp.delete();}
    }
    private Map<String,Entry> parse(byte[] bytes)throws Exception{
        JSONObject root=new JSONObject(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
        if(root.optInt("schema")!=1)throw new IOException("Catalog schema");
        JSONArray assets=root.getJSONArray("assets");if(assets.length()>240)throw new IOException("Catalog size");
        Map<String,Entry> parsed=new LinkedHashMap<>();
        for(int i=0;i<assets.length();i++){
            JSONObject a=assets.getJSONObject(i);String k=a.getString("key"),sha=a.getString("sha256"),path=a.getString("file");int size=a.getInt("bytes");
            if(!WallpaperPolicy.safeKey(k)||!path.equals(k+".webp")||!sha.matches("[0-9a-f]{64}")||size<=0||size>IMAGE_MAX||parsed.containsKey(k))throw new IOException("Invalid catalog entry");
            parsed.put(k,new Entry(path,sha,size));
        }
        if(parsed.isEmpty())throw new IOException("Empty catalog");
        return parsed;
    }
    private void manifest(String base,boolean allowNetwork)throws Exception {
        boolean changed=!base.equals(currentBase);
        File f=new File(cache,digest(base.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".json");
        if(changed){
            currentBase=base;entries=new LinkedHashMap<>();manifestNext=0;
            try{entries=parse(loadFile(f,CATALOG_MAX));}catch(Exception ignored){}
        }
        long now=SystemClock.elapsedRealtime();
        if(!allowNetwork||now<manifestNext)return;
        // On startup refresh once, then only occasionally. Reuse last valid catalog if offline.
        manifestNext=now+RETRY;
        try{
            byte[] data=download(base+"catalog.json",CATALOG_MAX);Map<String,Entry> fresh=parse(data);entries=fresh;manifestNext=now+MANIFEST_TTL;
            try{save(f,data);}catch(IOException ignored){}
        }catch(Exception ignored){}
    }
    private Bitmap decode(byte[] data,int targetWidth,int targetHeight){
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>4096||bounds.outHeight>2304||!"image/webp".equals(bounds.outMimeType))return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inPreferredConfig=Bitmap.Config.RGB_565;opts.inSampleSize=LauncherTiming.sampleSize(bounds.outWidth,bounds.outHeight,targetWidth,targetHeight);
        return BitmapFactory.decodeByteArray(data,0,data.length,opts);
    }
    private void prune(File keep) {
        File[] list=cache.listFiles((d,n)->n.endsWith(".webp"));if(list==null)return;
        Arrays.sort(list,Comparator.comparingLong(File::lastModified));long total=0;for(File f:list)total+=f.length();
        for(File f:list){if(total<=CACHE_LIMIT)break;if(f.equals(keep))continue;long n=f.length();if(f.delete())total-=n;}
    }
    Result seasonal(String asset,String displayed) {
        String id="personal:"+asset;
        if(id.equals(displayed))return new Result(null,id,"Встроенные · Фудзи");
        try (java.io.InputStream src=context.getAssets().open(asset)) {
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inPreferredConfig=Bitmap.Config.RGB_565;
            Bitmap bitmap=BitmapFactory.decodeStream(src,null,opts);
            return bitmap==null?null:new Result(bitmap,id,"Встроенные · Фудзи");
        } catch(java.io.IOException e){return null;}
    }
    Result bundled(String asset,String displayed) {
        String id="bundled:"+asset;if(id.equals(displayed))return new Result(null,id,"Встроенные");
        // A lightweight placeholder palette; original photography/artwork is not distributed.
        int top,bottom;
        switch(asset){
            case "day":top=0xff2e5779;bottom=0xff14263f;break;
            case "dawn":top=0xff83605b;bottom=0xff222039;break;
            case "rain":top=0xff43576e;bottom=0xff142036;break;
            case "snow":top=0xff667a94;bottom=0xff27344a;break;
            default:top=0xff22324d;bottom=0xff0a1021;
        }
        Bitmap b=Bitmap.createBitmap(128,72,Bitmap.Config.RGB_565);
        android.graphics.Canvas c=new android.graphics.Canvas(b);
        android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.DITHER_FLAG);
        p.setShader(new android.graphics.LinearGradient(0,0,0,72,top,bottom,android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0,0,128,72,p);
        return new Result(b,id,"Встроенные");
    }
    Result load(String haUrl,boolean remote,String season,String weather,String period,String displayed,boolean network,int targetWidth,int targetHeight){
        String fallback=WallpaperPolicy.fallback(weather,period);
        if(!remote)return bundled(fallback,displayed);
        try{
            String base=base(haUrl);manifest(base,network);
            int attempts=0;
            for(String key:WallpaperPolicy.candidates(season,weather,period)){
                Entry a=entries.get(key);if(a==null)continue;
                String id="webp:"+a.hash;
                if(id.equals(displayed))return new Result(null,id,"Сервер / кеш");
                File f=new File(cache,a.hash+".webp");
                try{
                    byte[] data=loadFile(f,IMAGE_MAX);
                    if(data.length!=a.bytes||!digest(data).equals(a.hash))throw new IOException("Bad cached image");
                    Bitmap b=decode(data,targetWidth,targetHeight);if(b==null)throw new IOException("Invalid cached image");
                    f.setLastModified(System.currentTimeMillis());return new Result(b,id,"Из кеша");
                }catch(Exception ignored){f.delete();}
                if(!network||attempts++>=1)continue; // one download per request; fallback can still come from cache
                try{
                    byte[] data=download(base+a.path,IMAGE_MAX);
                    if(data.length!=a.bytes||!digest(data).equals(a.hash))throw new IOException("Image checksum");
                    Bitmap b=decode(data,targetWidth,targetHeight);if(b==null)throw new IOException("Invalid image");
                    try{save(f,data);prune(f);}catch(IOException ignored){}
                    return new Result(b,id,"С сервера");
                }catch(Exception ignored){}
            }
        }catch(Exception ignored){}
        // Keep the correct brightness using a bundled image if nothing usable is cached.
        return bundled(fallback,displayed);
    }
}
