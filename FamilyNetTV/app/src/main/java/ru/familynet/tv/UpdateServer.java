package ru.familynet.tv;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;

final class UpdateServer {
    interface Listener {
        void ready(String url,String pin);
        void received(String version);
        void failed(String reason);
    }
    static final int MAX_BYTES=24*1024*1024;
    private static final long DURATION=5*60*1000L;
    private final Context context;private final Listener listener;private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile boolean running=false;
    private volatile ServerSocket server;
    private volatile Socket active;
    private String pin; private int wrong=0;
    UpdateServer(Context context,Listener listener){this.context=context.getApplicationContext();this.listener=listener;}
    void start(){if(running)return;running=true;new Thread(this::run,"FN-update").start();}
    void stop(){running=false;close(server);close(active);}
    static void close(Closeable c){if(c!=null)try{c.close();}catch(Exception ignored){}}
    private Inet4Address localIp()throws Exception{
        List<NetworkInterface> all=Collections.list(NetworkInterface.getNetworkInterfaces());
        all.sort(Comparator.comparingInt(n->(n.getName().startsWith("wlan")||n.getName().startsWith("eth"))?0:1));
        for(NetworkInterface n:all){if(!n.isUp()||n.isLoopback())continue;for(InetAddress a:Collections.list(n.getInetAddresses()))if(a instanceof Inet4Address&&a.isSiteLocalAddress())return (Inet4Address)a;}
        throw new IOException("Нет локального IPv4-адреса");
    }
    private void run(){
        try{
            Inet4Address ip=localIp();pin=String.format(Locale.ROOT,"%08d",new SecureRandom().nextInt(100000000));wrong=0;
            ServerSocket s=new ServerSocket();server=s;s.bind(new InetSocketAddress(ip,0));s.setSoTimeout(1000);
            long deadline=System.currentTimeMillis()+DURATION;
            if(!running)return;
            String address="http://"+ip.getHostAddress()+":"+s.getLocalPort();ui.post(()->{if(running)listener.ready(address,pin);});
            while(running&&System.currentTimeMillis()<deadline){
                try(Socket client=s.accept()){
                    active=client;client.setSoTimeout(10000);if(!client.getInetAddress().isSiteLocalAddress())continue;
                    handle(client,deadline);
                }catch(SocketTimeoutException timeout){}catch(IOException ignored){}finally{active=null;}
            }
            if(running)ui.post(()->listener.failed("Время загрузки истекло"));
        }catch(Exception e){if(running)ui.post(()->listener.failed("Не удалось открыть локальную загрузку: "+e.getClass().getSimpleName()));}
        finally{running=false;close(server);server=null;close(active);active=null;}
    }
    private void handle(Socket client,long deadline)throws IOException{
        BufferedInputStream in=new BufferedInputStream(client.getInputStream());OutputStream out=client.getOutputStream();
        String first=line(in);if(first==null)return;Map<String,String> headers=new HashMap<>();
        for(int i=0;i<60;i++){String l=line(in);if(l==null)return;if(l.isEmpty())break;int at=l.indexOf(':');if(at<=0)return;headers.put(l.substring(0,at).trim().toLowerCase(Locale.ROOT),l.substring(at+1).trim());if(i==59)return;}
        if(first.startsWith("GET / HTTP/")||first.startsWith("GET /?")){
            respond(out,200,"text/html; charset=utf-8",PAGE);return;
        }
        if(!first.startsWith("POST /upload HTTP/")){respond(out,404,"text/plain; charset=utf-8","Not found");return;}
        if(!pin.equals(headers.get("x-fn-pin"))){wrong++;respond(out,403,"text/plain; charset=utf-8","Неверный PIN.");if(wrong>=5){running=false;ui.post(()->listener.failed("Слишком много неправильных PIN. Откройте режим снова."));}return;}
        if(headers.containsKey("transfer-encoding")){respond(out,400,"text/plain","Content-Length required");return;}
        int len;
        try{len=Integer.parseInt(headers.getOrDefault("content-length","-1"));}catch(Exception e){len=-1;}
        if(len<=0||len>MAX_BYTES){respond(out,413,"text/plain; charset=utf-8","APK превышает лимит 24 МБ или пуст.");return;}
        File temporary=new File(context.getCacheDir(),"update-incoming.apk");File finalApk=new File(context.getCacheDir(),"update.apk");
        boolean ok=false;
        try(FileOutputStream file=new FileOutputStream(temporary)){
            byte[] buf=new byte[32768];int left=len;while(left>0){if(!running||System.currentTimeMillis()>deadline)throw new IOException("timeout");int n=in.read(buf,0,Math.min(left,buf.length));if(n<0)throw new EOFException();file.write(buf,0,n);left-=n;}ok=true;
        }finally{if(!ok)temporary.delete();}
        try{
            PackageInfo info=validate(context,temporary);
            String version=info.versionName+" ("+versionCode(info)+")";
            if(finalApk.exists()&&!finalApk.delete())throw new IOException("Не удалось удалить предыдущий файл");
            if(!temporary.renameTo(finalApk))throw new IOException("Не удалось сохранить APK");
            respond(out,200,"text/plain; charset=utf-8","APK проверен. Подтвердите обновление на телевизоре.");
            running=false;ui.post(()->listener.received(version));
        }catch(Exception e){temporary.delete();respond(out,400,"text/plain; charset=utf-8","Отклонено: "+(e.getMessage()==null?"ошибка проверки APK":e.getMessage()));}
    }
    @SuppressWarnings("deprecation") static PackageInfo validate(Context context,File apk)throws Exception{
        PackageManager pm=context.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(candidate==null||!context.getPackageName().equals(candidate.packageName))throw new IOException("APK другого приложения или повреждён");
        PackageInfo installed=pm.getPackageInfo(context.getPackageName(),flags);
        long nv=versionCode(candidate);
        long ov=versionCode(installed);
        if(nv<=ov)throw new IOException("Требуется более новая версия");
        Signature[] a=Build.VERSION.SDK_INT>=28&&candidate.signingInfo!=null?candidate.signingInfo.getApkContentsSigners():candidate.signatures;
        Signature[] b=Build.VERSION.SDK_INT>=28&&installed.signingInfo!=null?installed.signingInfo.getApkContentsSigners():installed.signatures;
        if(a==null||b==null||a.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))throw new IOException("Подпись APK не совпадает с установленным приложением");
        return candidate;
    }
    @SuppressWarnings("deprecation") static long versionCode(PackageInfo info){return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}
    private String line(InputStream in)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
        while((c=in.read())!=-1){if(c=='\n')return b.toString("UTF-8").replace("\r","");if(b.size()>4096)throw new IOException("Header limit");b.write(c);}
        return null;
    }
    private void respond(OutputStream out,int code,String type,String body)throws IOException{
        byte[] bytes=body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 "+code+" "+(code==200?"OK":"Error")+"\r\nContent-Type: "+type+"\r\nContent-Length: "+bytes.length+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));out.write(bytes);out.flush();
    }
    private static final String PAGE="<!doctype html><html lang='ru'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>FamilyNet TV</title><style>body{background:#121927;color:#fff;font:17px system-ui;max-width:440px;margin:12vh auto;padding:24px}input,button{box-sizing:border-box;width:100%;margin:12px 0;padding:14px;border:1px solid #536376;border-radius:12px;background:#1f2938;color:white}button{background:#dce7f1;color:#121927;font-weight:700}p{color:#c1cbd9}</style><h1>FamilyNet TV</h1><p>Загрузите новый APK из нашего репозитория и введите PIN с экрана телевизора.</p><input id='pin' inputmode='numeric' maxlength='8' placeholder='8 цифр PIN'><input id='file' type='file' accept='.apk'><button id='send'>Передать APK</button><p id='status'></p><script>document.getElementById('send').onclick=async()=>{const f=document.getElementById('file').files[0],p=document.getElementById('pin').value,s=document.getElementById('status'),b=document.getElementById('send');if(!f||!/^\\d{8}$/.test(p)){s.textContent='Выберите APK и введите PIN.';return}b.disabled=true;s.textContent='Передача…';try{const r=await fetch('/upload',{method:'POST',headers:{'X-FN-PIN':p,'Content-Type':'application/vnd.android.package-archive'},body:f});s.textContent=await r.text()}catch(e){s.textContent='Соединение прервано. Проверьте экран ТВ.'}finally{b.disabled=false}}</script></html>";
}
