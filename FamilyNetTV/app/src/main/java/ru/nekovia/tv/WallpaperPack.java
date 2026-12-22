package ru.nekovia.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

final class WallpaperPack {
    static final String TITLE="Северное сияние · 4K";
    static final String URL="https://raw.githubusercontent.com/NekoviaLabs/Nekovia-TV/b6e861184ed4d834490d147ef07f99d9a14c5b06/wallpaper-packs/aurora-neutral-v1.zip";
    static final String SHA="e0b7ed4c0e1886d5561fa2503cd3b586b66ba595d602d23cf174d05b0bf51bfc";
    static final int SIZE=86505;
    static final String FUJI_TITLE="Фудзи · четыре сезона";
    static final String FUJI_URL="https://github.com/NekoviaLabs/Nekovia-TV/releases/download/wallpapers-fuji-v1/fuji-four-seasons-v1.zip";
    static final String FUJI_SHA="e5e4e92dd0a53a689256ef3115bff046717c72b4a3c9a6a48586331af99be4a4";
    static final int FUJI_SIZE=1351100;
    private static final int IMAGE_LIMIT=512*1024;
    private static final Set<String> FILES=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "day.webp","night.webp","dawn.webp","rain.webp","snow.webp")));
    private static final Set<String> FUJI_FILES=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "winter-day.webp","winter-night.webp","spring-day.webp","spring-night.webp",
        "summer-day.webp","summer-night.webp","autumn-day.webp","autumn-night.webp")));
    private final File folder;
    private final Set<String> files;
    private final String slug,title,url,sha;
    private final int size,width,height;
    WallpaperPack(Context c){this(c,false);}
    WallpaperPack(Context c,boolean fuji){
        slug=fuji?"fuji-1":"aurora-1";title=fuji?FUJI_TITLE:TITLE;
        url=fuji?FUJI_URL:URL;sha=fuji?FUJI_SHA:SHA;size=fuji?FUJI_SIZE:SIZE;
        width=fuji?1599:3840;height=fuji?900:2160;files=fuji?FUJI_FILES:FILES;
        folder=new File(c.getFilesDir(),"fn-packs/"+slug);
    }
    boolean ready(){
        if(!folder.isDirectory())return false;
        for(String name:files)if(!new File(folder,name).isFile())return false;
        return true;
    }
    void install()throws Exception{
        if(ready())return;
        File parent=folder.getParentFile();
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Storage unavailable");
        File temp=Files.createTempDirectory(parent.toPath(),slug+"-").toFile();
        try{
            byte[] data=download();
            extract(data,temp);
            if(folder.exists())remove();
            if(!temp.renameTo(folder))throw new IOException("Could not save pack");
        }finally{clear(temp);}
    }
    boolean remove(){return clear(folder);}
    private static boolean clear(File dir){
        File[] entries=dir.listFiles();if(entries!=null)for(File f:entries)if(!f.delete())return false;
        return !dir.exists()||dir.delete();
    }
    private byte[] download()throws Exception{
        URL target=new URL(url);
        for(int hops=0;hops<4;hops++){
            String host=target.getHost();
            if(!"https".equals(target.getProtocol())||(!host.equals("github.com")&&!host.equals("raw.githubusercontent.com")&&!host.equals("release-assets.githubusercontent.com")&&!host.equals("objects.githubusercontent.com")))throw new IOException("Unexpected download location");
            HttpURLConnection c=(HttpURLConnection)target.openConnection();
            c.setConnectTimeout(6000);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);
            try{
                int code=c.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String location=c.getHeaderField("Location");if(location==null)throw new IOException("Missing download location");
                    target=new URL(target,location);continue;
                }
                if(code!=200)throw new IOException("HTTP "+code);
                long len=c.getContentLengthLong();if(len>=0&&len!=size)throw new IOException("Incorrect download size");
                byte[] bytes;
                try(InputStream in=c.getInputStream()){bytes=read(in,size);}
                StringBuilder hash=new StringBuilder(64);
                for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",b&255));
                if(bytes.length!=size||!sha.contentEquals(hash))throw new IOException("Pack checksum mismatch");
                return bytes;
            }finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    private static byte[] read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];
        for(int n;(n=in.read(buf))!=-1;){if(n>max-out.size()||Thread.currentThread().isInterrupted())throw new IOException("Pack size or interrupted");out.write(buf,0,n);}
        return out.toByteArray();
    }
    private void extract(byte[] zip,File temp)throws Exception{
        Set<String> found=new HashSet<>();
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zip))){
            for(ZipEntry e;(e=in.getNextEntry())!=null;){
                String name=e.getName();
                if(e.isDirectory()||!files.contains(name)||!found.add(name)||e.getSize()>IMAGE_LIMIT)
                    throw new IOException("Unexpected ZIP entry");
                byte[] img=read(in,IMAGE_LIMIT);
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(img,0,img.length,bounds);
                if(bounds.outWidth!=width||bounds.outHeight!=height||!"image/webp".equals(bounds.outMimeType))
                    throw new IOException("Invalid wallpaper dimensions");
                try(FileOutputStream file=new FileOutputStream(new File(temp,name))){file.write(img);}
                in.closeEntry();
            }
        }
        if(!found.equals(files))throw new IOException("Incomplete wallpapers");
    }
    WallpaperStore.Result load(String key,String displayed,int targetWidth,int targetHeight){
        String name=key+".webp";
        if(!files.contains(name))return null;
        File f=new File(folder,name);if(!f.isFile())return null;
        String id=slug+":"+key;
        if(id.equals(displayed))return new WallpaperStore.Result(null,id,title+" · офлайн");
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=LauncherTiming.sampleSize(width,height,targetWidth,targetHeight);opt.inPreferredConfig=Bitmap.Config.RGB_565;
        Bitmap image=BitmapFactory.decodeFile(f.getAbsolutePath(),opt);
        return image==null?null:new WallpaperStore.Result(image,id,title+" · офлайн");
    }
}
