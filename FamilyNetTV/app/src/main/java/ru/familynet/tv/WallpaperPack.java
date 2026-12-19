package ru.familynet.tv;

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
    static final String URL="https://raw.githubusercontent.com/infernal2210/FamilyNet-TV/b6e861184ed4d834490d147ef07f99d9a14c5b06/wallpaper-packs/aurora-neutral-v1.zip";
    static final String SHA="e0b7ed4c0e1886d5561fa2503cd3b586b66ba595d602d23cf174d05b0bf51bfc";
    static final int SIZE=86505;
    private static final int IMAGE_LIMIT=512*1024;
    private static final Set<String> FILES=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "day.webp","night.webp","dawn.webp","rain.webp","snow.webp")));
    private final File folder;
    WallpaperPack(Context c){folder=new File(c.getFilesDir(),"fn-packs/aurora-1");}
    boolean ready(){
        if(!folder.isDirectory())return false;
        for(String name:FILES)if(!new File(folder,name).isFile())return false;
        return true;
    }
    void install()throws Exception{
        if(ready())return;
        File parent=folder.getParentFile();
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Storage unavailable");
        File temp=Files.createTempDirectory(parent.toPath(),"aurora-").toFile();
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
    private static byte[] download()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new java.net.URL(URL).openConnection();
        c.setConnectTimeout(6000);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);
        try{
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            long len=c.getContentLengthLong();if(len>=0&&len!=SIZE)throw new IOException("Incorrect download size");
            byte[] bytes;
            try(InputStream in=c.getInputStream()){bytes=read(in,SIZE);}
            StringBuilder hash=new StringBuilder(64);
            for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",b&255));
            if(bytes.length!=SIZE||!SHA.contentEquals(hash))throw new IOException("Pack checksum mismatch");
            return bytes;
        }finally{c.disconnect();}
    }
    private static byte[] read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];
        for(int n;(n=in.read(buf))!=-1;){if(n>max-out.size()||Thread.currentThread().isInterrupted())throw new IOException("Pack size or interrupted");out.write(buf,0,n);}
        return out.toByteArray();
    }
    private static void extract(byte[] zip,File temp)throws Exception{
        Set<String> found=new HashSet<>();
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zip))){
            for(ZipEntry e;(e=in.getNextEntry())!=null;){
                String name=e.getName();
                if(e.isDirectory()||!FILES.contains(name)||!found.add(name)||e.getSize()>IMAGE_LIMIT)
                    throw new IOException("Unexpected ZIP entry");
                byte[] img=read(in,IMAGE_LIMIT);
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(img,0,img.length,bounds);
                if(bounds.outWidth!=3840||bounds.outHeight!=2160||!"image/webp".equals(bounds.outMimeType))
                    throw new IOException("Invalid 4K wallpaper");
                try(FileOutputStream file=new FileOutputStream(new File(temp,name))){file.write(img);}
                in.closeEntry();
            }
        }
        if(!found.equals(FILES))throw new IOException("Incomplete wallpapers");
    }
    WallpaperStore.Result load(String key,String displayed,boolean fullHd){
        String name=key+".webp";
        if(!FILES.contains(name))return null;
        File f=new File(folder,name);if(!f.isFile())return null;
        String id="aurora-1:"+key;
        if(id.equals(displayed))return new WallpaperStore.Result(null,id,TITLE+" · офлайн");
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=fullHd?2:4;opt.inPreferredConfig=Bitmap.Config.RGB_565;
        Bitmap image=BitmapFactory.decodeFile(f.getAbsolutePath(),opt);
        return image==null?null:new WallpaperStore.Result(image,id,TITLE+" · офлайн");
    }
}
