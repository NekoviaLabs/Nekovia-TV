package ru.familynet.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class LocalWallpaper {
    private static final int LIMIT_IMAGE=8*1024*1024,LIMIT_TOTAL=32*1024*1024,MAX_FILES=12,MAX_ENTRIES=40;
    private final Context context;
    private final File root;
    LocalWallpaper(Context context){this.context=context.getApplicationContext();root=new File(context.getFilesDir(),"own-wallpapers-v1");}
    boolean ready(String token){File dir=folder(token);return dir!=null&&new File(dir,"index").isFile();}
    private File folder(String token){return token!=null&&token.matches("[a-f0-9]{32}")?new File(root,token):null;}

    String importUri(Uri uri) throws IOException {
        if(!"content".equals(uri.getScheme()))throw new IOException("Unexpected file provider");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Storage unavailable");
        String token=UUID.randomUUID().toString().replace("-","");
        File dir=folder(token);if(!dir.mkdir())throw new IOException("Cannot stage file");
        boolean committed=false;
        try(InputStream source=context.getContentResolver().openInputStream(uri)){
            if(source==null)throw new IOException("No file");
            PushbackInputStream input=new PushbackInputStream(new BufferedInputStream(source),4);
            byte[] header=new byte[4];
            new DataInputStream(input).readFully(header);input.unread(header);
            List<String> names;
            if(header[0]=='P'&&header[1]=='K'&&header[2]==3&&header[3]==4){
                names=unpack(new BudgetStream(input,LIMIT_TOTAL),dir);
            }else{
                writeImage(read(input,LIMIT_IMAGE),false,new File(dir,"0"));
                names=Collections.singletonList("image.webp");
            }
            try(BufferedWriter index=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File(dir,"index")),java.nio.charset.StandardCharsets.UTF_8))){
                for(String name:names){index.write(name);index.newLine();}
            }
            committed=true;return token;
        }finally{if(!committed)delete(token);}
    }

    private List<String> unpack(InputStream source,File dir)throws IOException{
        ArrayList<String> names=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        int total=0,entries=0;
        try(ZipInputStream zip=new ZipInputStream(source)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(++entries>MAX_ENTRIES)throw new IOException("Too many entries");
                String entry=e.getName();
                if(e.isDirectory()){
                    if(entry.isEmpty()||WallpaperChoice.cleanEntry(entry.substring(0,entry.length()-1))==null)throw new IOException("Invalid ZIP directory");
                    read(zip,0);continue;
                }
                String name=WallpaperChoice.cleanEntry(entry);
                if(name==null||!name.endsWith(".webp")||!seen.add(name)||names.size()>=MAX_FILES)throw new IOException("Only unique WebP images allowed");
                int budget=Math.min(LIMIT_IMAGE,LIMIT_TOTAL-total);
                if(e.getSize()>budget)throw new IOException("Too large");
                byte[] image=read(zip,budget);
                writeImage(image,true,new File(dir,Integer.toString(names.size())));
                names.add(name);total+=image.length;
            }
        }
        if(names.isEmpty())throw new IOException("Empty ZIP");
        return names;
    }

    private static void writeImage(byte[] data,boolean webp,File dst)throws IOException{
        BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,b);
        String mime=b.outMimeType;
        if(b.outWidth<=0||b.outHeight<=0||b.outWidth>7680||b.outHeight>4320
            ||(!"image/webp".equals(mime)&&(webp||(!"image/png".equals(mime)&&!"image/jpeg".equals(mime)))))
            throw new IOException("Invalid image format or dimensions");
        BitmapFactory.Options opt=sample(b.outWidth,b.outHeight,false);
        Bitmap probe=BitmapFactory.decodeByteArray(data,0,data.length,opt);
        if(probe==null)throw new IOException("Image cannot be decoded");
        probe.recycle();
        try(FileOutputStream file=new FileOutputStream(dst)){file.write(data);}
    }

    private static BitmapFactory.Options sample(int width,int height,boolean hd){
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inPreferredConfig=Bitmap.Config.RGB_565;opt.inSampleSize=1;
        int target=hd?1920:1280;
        while(width/opt.inSampleSize>target*2||height/opt.inSampleSize>target*2
            ||(long)(width/opt.inSampleSize)*(height/opt.inSampleSize)>(hd?2250000:1100000))opt.inSampleSize*=2;
        return opt;
    }

    WallpaperStore.Result load(String token,String season,int hour,long halfHour,String displayed,boolean hd)throws IOException {
        if(!ready(token))return null;
        File dir=folder(token);
        List<String> names=new ArrayList<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir,"index")),java.nio.charset.StandardCharsets.UTF_8))){
            for(String name;(name=in.readLine())!=null;){if(names.size()>=MAX_FILES)throw new IOException("Invalid index");names.add(name);}
        }
        if(names.isEmpty())return null;
        int pick=WallpaperChoice.choose(names,season,hour,halfHour);
        String id="own:"+token+":"+pick;
        if(id.equals(displayed))return new WallpaperStore.Result(null,id,"Свои обои · офлайн");
        File file=new File(dir,Integer.toString(pick));
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        Bitmap bitmap=BitmapFactory.decodeFile(file.getAbsolutePath(),sample(bounds.outWidth,bounds.outHeight,hd));
        return bitmap==null?null:new WallpaperStore.Result(bitmap,id,"Свои обои · офлайн");
    }

    void delete(String token){
        File dir=folder(token);if(dir==null)return;
        File[] children=dir.listFiles();if(children!=null)for(File f:children)f.delete();
        dir.delete();
    }
    private static byte[] read(InputStream source,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        for(int n;(n=source.read(buffer))!=-1;){if(n>max-out.size()||Thread.currentThread().isInterrupted())throw new IOException("File too large or interrupted");out.write(buffer,0,n);}
        return out.toByteArray();
    }
    private static final class BudgetStream extends FilterInputStream{
        private int remaining;
        BudgetStream(InputStream stream,int max){super(stream);remaining=max;}
        @Override public int read()throws IOException{int b=in.read();if(b!=-1&&remaining--<=0)throw new IOException("Archive too large");return b;}
        @Override public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,Math.min(len,Math.max(1,remaining)));if(n>0){remaining-=n;if(remaining<0)throw new IOException("Archive too large");}return n;}
    }
}
