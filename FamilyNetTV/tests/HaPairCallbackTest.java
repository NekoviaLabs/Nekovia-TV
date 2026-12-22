package ru.nekovia.tv;
import java.net.*;
import java.util.*;
import java.io.*;
public final class HaPairCallbackTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        try(HaPairCallback callback=new HaPairCallback("https://ha.example",InetAddress.getByName("127.0.0.1"))){
            HttpURLConnection start=(HttpURLConnection)new URL(callback.link).openConnection();start.setInstanceFollowRedirects(false);
            check(start.getResponseCode()==302);String auth=start.getHeaderField("Location");start.disconnect();
            check(auth.startsWith("https://ha.example/auth/authorize?"));check(auth.contains("code_challenge_method=S256"));check(auth.contains("state="+callback.state));check(!auth.contains(callback.verifier));
            HttpURLConnection bad=(HttpURLConnection)new URL(callback.client+"callback?state=bad&code=x").openConnection();
            check(bad.getResponseCode()==403);bad.disconnect();check(callback.takeCode()==null);
            HttpURLConnection duplicate=(HttpURLConnection)new URL(callback.client+"callback?state="+callback.state+"&state=bad&code=x").openConnection();
            check(duplicate.getResponseCode()==400);duplicate.disconnect();check(callback.takeCode()==null);
            try(Socket malformed=new Socket("127.0.0.1",URI.create(callback.client).getPort())){
                malformed.getOutputStream().write(("GET /callback?state=%xx HTTP/1.1\r\nHost: "+URI.create(callback.client).getRawAuthority()+"\r\n\r\n").getBytes());
                check(new BufferedReader(new InputStreamReader(malformed.getInputStream())).readLine().contains("400"));
            }
            HttpURLConnection good=(HttpURLConnection)new URL(callback.client+"callback?state="+callback.state+"&code=one-code").openConnection();
            check(good.getResponseCode()==200);check(!new String(good.getInputStream().readAllBytes()).contains("one-code"));good.disconnect();
            check("one-code".equals(callback.takeCode()));check(callback.takeCode()==null);
            Thread.sleep(100);
            try(Socket unexpected=new Socket("127.0.0.1",URI.create(callback.client).getPort())){throw new AssertionError("listener left open");}catch(ConnectException expected){}
        }
        try(HaPairCallback expired=new HaPairCallback("https://ha.example",InetAddress.getByName("127.0.0.1"),20)){
            Thread.sleep(1100);check(expired.takeCode()==null);
            try(Socket unexpected=new Socket("127.0.0.1",URI.create(expired.client).getPort())){throw new AssertionError("expired listener open");}catch(ConnectException expected){}
        }
        System.out.println("HaPairCallbackTest OK");
    }
}
