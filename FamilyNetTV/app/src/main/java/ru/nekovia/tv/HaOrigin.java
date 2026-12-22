package ru.nekovia.tv;

import java.net.*;
import java.util.Locale;
import java.io.IOException;

/** Normalized identity for credentials; HTTP transport is pinned to a verified local IP. */
final class HaOrigin {
    static String normalize(String raw)throws Exception{
        URI u=new URI(raw.trim());
        String scheme=u.getScheme(),host=u.getHost();
        if(scheme==null||host==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||
            (u.getPath()!=null&&!u.getPath().isEmpty()&&!u.getPath().equals("/"))||
            u.getPort()==0||u.getPort()>65535||host.length()>230)throw new IOException("Адрес: http(s)://хост:порт");
        scheme=scheme.toLowerCase(Locale.ROOT);host=host.toLowerCase(Locale.ROOT);
        if(!"http".equals(scheme)&&!"https".equals(scheme))throw new IOException("Адрес: http(s)://хост:порт");
        if("http".equals(scheme)&&!host.endsWith(".local")&&!privateLiteral(host))throw new IOException("HTTP разрешён только для локального IP или .local; внешний адрес — HTTPS");
        int port=u.getPort();
        return scheme+"://"+host+(port>0&&port!=("https".equals(scheme)?443:80)?":"+port:"");
    }
    static boolean privateLiteral(String host){
        if(!host.matches("[0-9]+(?:\\.[0-9]+){3}"))return false;
        String[] parts=host.split("\\.");
        try{int[] p=new int[4];for(int i=0;i<4;i++){p[i]=Integer.parseInt(parts[i]);if(p[i]<0||p[i]>255||!parts[i].equals(Integer.toString(p[i])))return false;}
            return p[0]==10||(p[0]==192&&p[1]==168)||(p[0]==172&&p[1]>=16&&p[1]<=31);
        }catch(Exception e){return false;}
    }
    static boolean privateAddress(InetAddress addr){return addr instanceof Inet4Address&&privateLiteral(addr.getHostAddress());}
    interface Resolver {InetAddress[] resolve(String host)throws Exception;}
    static String wire(String raw)throws Exception{return wire(raw,InetAddress::getAllByName);}
    static String wire(String raw,Resolver resolver)throws Exception{
        String origin=normalize(raw);URI u=URI.create(origin);
        if("https".equals(u.getScheme())||privateLiteral(u.getHost()))return origin;
        InetAddress[] addresses=resolver.resolve(u.getHost());
        if(addresses.length==0)throw new IOException("Локальный адрес не найден");
        for(InetAddress address:addresses)if(!privateAddress(address))throw new IOException("Адрес .local не является локальным IPv4");
        return "http://"+addresses[0].getHostAddress()+(u.getPort()>0?":"+u.getPort():"");
    }
    static URI websocket(String raw)throws Exception{
        URI u=URI.create(wire(raw));
        return new URI("https".equals(u.getScheme())?"wss":"ws",null,u.getHost(),u.getPort(),"/api/websocket",null,null);
    }
    static boolean advertisedMatches(String raw,InetAddress known,Resolver resolver)throws Exception{
        URI u=URI.create(normalize(raw));
        InetAddress[] addresses=resolver.resolve(u.getHost());
        if(addresses.length==0||!privateAddress(known))return false;
        for(InetAddress address:addresses)if(!address.equals(known)||!privateAddress(address))return false;
        return true;
    }
}
