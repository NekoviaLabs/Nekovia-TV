package ru.nekovia.tv;
import java.net.*;
public final class HaOriginTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    interface Run{void run()throws Exception;}
    static void fails(Run r)throws Exception{boolean failed=false;try{r.run();}catch(Exception e){failed=true;}check(failed);}
    public static void main(String[] args)throws Exception{
        check(HaOrigin.normalize(" HTTPS://HA.Example:443/ ").equals("https://ha.example"));
        check(HaOrigin.normalize("http://192.168.1.10:8123/").equals("http://192.168.1.10:8123"));
        fails(()->HaOrigin.normalize("http://8.8.8.8"));
        fails(()->HaOrigin.normalize("https://user:pass@ha.example"));
        fails(()->HaOrigin.normalize("http://192.168.001.2"));
        fails(()->HaOrigin.normalize("https://ha.example/callback"));
        InetAddress local=InetAddress.getByName("192.168.1.10"),pub=InetAddress.getByName("8.8.8.8");
        check(HaOrigin.wire("http://ha.local:8123",h->new InetAddress[]{local}).equals("http://192.168.1.10:8123"));
        fails(()->HaOrigin.wire("http://ha.local",h->new InetAddress[]{pub}));
        fails(()->HaOrigin.wire("http://ha.local",h->new InetAddress[]{local,pub}));
        check(HaOrigin.advertisedMatches("https://ha.local",local,h->new InetAddress[]{local}));
        check(!HaOrigin.advertisedMatches("https://ha.example",local,h->new InetAddress[]{pub}));
        check(HaOrigin.wire("https://ha.example",h->{throw new AssertionError();}).equals("https://ha.example"));
        System.out.println("HaOriginTest OK");
    }
}
