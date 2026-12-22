package ru.nekovia.tv;

// Adapted from Khata (https://github.com/enigma605/khata), MIT license.
// Copyright (c) 2026 Gathin and Petro Melnyk (enigma605). See THIRD-PARTY-NOTICES.md.
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Single-use OAuth callback on a local address; does not receive passwords or tokens. */
final class HaPairCallback implements AutoCloseable {
    private final ServerSocket server;
    private final String origin;
    final String client, link, verifier=random(), state=random();
    private final long deadline;
    private long requestDeadline;
    private volatile boolean closed;
    private volatile Socket active;
    private String code;
    private boolean consumed;
    HaPairCallback(String origin, InetAddress bind) throws Exception {this(origin,bind,300_000L);}
    HaPairCallback(String origin, InetAddress bind,long millis) throws Exception {
        deadline=System.nanoTime()+millis*1_000_000L;
        if(!bind.isSiteLocalAddress() && !bind.isLoopbackAddress()) throw new IOException("Local address required");
        this.origin=origin;
        server=new ServerSocket(0,4,bind);server.setSoTimeout(1000);
        String host=bind.getHostAddress();
        if(host.contains(":"))host="["+host+"]";
        client="http://"+host+":"+server.getLocalPort()+"/";
        link=client+"pair/"+state;
        Thread worker=new Thread(this::serve,"nekovia-ha-pair");worker.setDaemon(true);worker.start();
    }
    private static String random(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private static String enc(String x){try{return URLEncoder.encode(x,"UTF-8");}catch(UnsupportedEncodingException impossible){throw new AssertionError(impossible);}}
    String authorize() throws Exception {
        String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        return origin+"/auth/authorize?response_type=code&client_id="+enc(client)+"&redirect_uri="+enc(client+"callback")+"&state="+enc(state)+"&code_challenge="+enc(challenge)+"&code_challenge_method=S256";
    }
    static InetAddress localAddress(String origin) throws Exception {
        URI uri=URI.create(origin);
        try(DatagramSocket route=new DatagramSocket()){
            route.connect(InetAddress.getByName(uri.getHost()),uri.getPort()>0?uri.getPort():443);
            InetAddress a=route.getLocalAddress();if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a;
        }catch(IOException ignored){}
        Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
        while(all.hasMoreElements()){
            NetworkInterface n=all.nextElement();if(!n.isUp()||n.isLoopback())continue;
            Enumeration<InetAddress> addresses=n.getInetAddresses();
            while(addresses.hasMoreElements()){InetAddress a=addresses.nextElement();if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a;}
        }
        throw new IOException("No LAN address");
    }
    private void serve(){
        try{
            while(!closed&&System.nanoTime()<deadline){
                try(Socket peer=server.accept()){
                    active=peer;requestDeadline=Math.min(deadline,System.nanoTime()+5_000_000_000L);
                    peer.setSoTimeout(1000);
                    try{handle(peer);}catch(IllegalArgumentException|IOException malformed){if(!closed)try{reply(peer,400,null,"Invalid request");}catch(IOException ignored){}}
                }
                catch(IOException ignored){if(closed)break;}
                catch(Exception ignored){}
                finally{active=null;}
            }
        }finally{close();}
    }
    private String line(InputStream in,int[] left)throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        while(left[0]-->0&&System.nanoTime()<requestDeadline){
            int b=in.read();if(b==-1)return null;if(b==10)return new String(bytes.toByteArray(),StandardCharsets.US_ASCII).replace("\r","");
            bytes.write(b);
        }
        throw new IOException("Request too large");
    }
    private void handle(Socket peer)throws Exception{
        InputStream in=new BufferedInputStream(peer.getInputStream());int[] left={16384};
        String request=line(in,left);if(request==null){reply(peer,400,null,"Invalid request");return;}
        String[] parts=request.split(" ",-1);if(parts.length!=3||!"GET".equals(parts[0])||!parts[1].startsWith("/")||parts[1].startsWith("//")){reply(peer,400,null,"Invalid request");return;}
        String host=null,l;while((l=line(in,left))!=null&&!l.isEmpty()){if(l.toLowerCase(Locale.ROOT).startsWith("host:")){if(host!=null){reply(peer,400,null,"Invalid request");return;}host=l.substring(5).trim();}}
        if(l==null){reply(peer,400,null,"Invalid request");return;}
        if(!URI.create(client).getRawAuthority().equals(host)||closed||System.nanoTime()>=deadline){reply(peer,403,null,"Session expired");return;}
        URI target=URI.create(parts[1]);
        if("/".equals(target.getPath())){reply(peer,200,null,"Nekovia TV");return;}
        if(("/pair/"+state).equals(target.getPath())&&!consumed){reply(peer,302,authorize(),"Nekovia TV");return;}
        if(!"/callback".equals(target.getPath())){reply(peer,404,null,"Not found");return;}
        Map<String,String> params=new HashMap<>();
        String query=target.getRawQuery();
        if(query!=null)for(String item:query.split("&")){
            String[] p=item.split("=",2);String key=URLDecoder.decode(p[0],"UTF-8");
            if(params.put(key,URLDecoder.decode(p.length==2?p[1]:"","UTF-8"))!=null){reply(peer,400,null,"Invalid request");return;}
        }
        String supplied=params.get("state"),accepted=params.get("code");
        if(supplied==null||!MessageDigest.isEqual(state.getBytes(StandardCharsets.US_ASCII),supplied.getBytes(StandardCharsets.UTF_8))||accepted==null||accepted.isEmpty()||accepted.length()>4096||consumed){reply(peer,403,null,"Invalid or expired code");return;}
        synchronized(this){if(closed||consumed||System.nanoTime()>=deadline)return;consumed=true;code=accepted;}
        reply(peer,200,null,"Код принят. Проверьте результат на телевизоре.");
        // The authorization code is exchanged by the TV with HA, not exposed to the phone.
        close();
    }
    synchronized String takeCode(){String out=System.nanoTime()<deadline?code:null;code=null;return out;}
    private void reply(Socket peer,int status,String redirect,String message)throws IOException{
        byte[] body=("<!doctype html><meta charset=utf-8><title>Nekovia TV</title><p>"+message+"</p>").getBytes(StandardCharsets.UTF_8);
        String head="HTTP/1.1 "+status+" Response\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "+body.length+"\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; frame-ancestors 'none'\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n"+(redirect==null?"":"Location: "+redirect+"\r\n")+"\r\n";
        OutputStream out=peer.getOutputStream();out.write(head.getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
    }
    @Override public void close(){closed=true;try{server.close();}catch(IOException ignored){} Socket a=active;if(a!=null)try{a.close();}catch(IOException ignored){}}
}
