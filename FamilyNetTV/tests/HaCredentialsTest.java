package ru.nekovia.tv;
public final class HaCredentialsTest{
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String origin="https://ha.example";
        HaCredentials qr=new HaCredentials(origin,"refresh","http://192.168.1.15:45678/","");
        check(HaCredentials.read(qr.json()," HTTPS://HA.EXAMPLE:443/ ").refresh.equals("refresh"));
        check(HaCredentials.read(qr.json(),"https://other.example")==null);
        check(HaCredentials.read(qr.json(),"https://ha.example:8123")==null);
        check(HaCredentials.read(qr.json(),"http://192.168.1.2")==null);
        check(HaCredentials.read("{\"refresh\":\"legacy\",\"client\":\"old\"}",origin)==null);
        check(HaCredentials.read("raw-legacy-token",origin)==null);
        HaCredentials manual=new HaCredentials("http://192.168.1.10:8123","","","manual");
        check(HaCredentials.read(manual.json(),"http://192.168.1.10:8123/").manual.equals("manual"));
        check(HaCredentials.read(manual.json(),"http://192.168.1.11:8123")==null);
        try{new HaCredentials(origin,"refresh","","");throw new AssertionError("unbound client");}catch(IllegalArgumentException expected){}
        try{new HaCredentials(origin,"refresh","client","manual");throw new AssertionError("mixed credentials");}catch(IllegalArgumentException expected){}
        System.out.println("HaCredentialsTest OK");
    }
}
