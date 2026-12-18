package ru.familynet.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class WeatherPlaces {
    static final class Place {
        final String label,coords;
        Place(String label,String coords){this.label=label;this.coords=coords;}
    }

    static String query(String raw){
        String q=(raw==null?"":raw.trim()).replaceAll("\\s+"," ");
        int length=q.codePointCount(0,q.length());
        if(length<2||length>80||q.matches(".*[\\p{Cc}\\p{Cf}].*"))throw new IllegalArgumentException();
        return q;
    }

    static String label(String... fields){
        LinkedHashMap<String,String> distinct=new LinkedHashMap<>();
        for(String field:fields){
            if(field==null)continue;
            String value=field.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim().replaceAll("\\s+"," ");
            if(value.isEmpty()||value.length()>100)continue;
            distinct.putIfAbsent(value.toLowerCase(Locale.ROOT),value);
        }
        return String.join(", ",distinct.values());
    }

    static String coords(double lat,double lon){
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)
            throw new IllegalArgumentException();
        return String.format(Locale.ROOT,"%.6f, %.6f",lat,lon);
    }

    static List<Place> search(String raw) throws Exception {
        String q=URLEncoder.encode(query(raw),StandardCharsets.UTF_8.name());
        URL url=new URL("https://geocoding-api.open-meteo.com/v1/search?count=10&language=ru&format=json&name="+q);
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);c.setReadTimeout(7000);
        c.setRequestProperty("Accept","application/json");
        try{
            if(c.getResponseCode()!=200)throw new IOException("Geocoding unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[2048];
                for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>65536)throw new IOException();out.write(buf,0,n);}
                JSONArray values=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).optJSONArray("results");
                ArrayList<Place> result=new ArrayList<>();
                if(values==null)return result;
                for(int i=0;i<Math.min(values.length(),10);i++){
                    JSONObject p=values.optJSONObject(i);
                    if(p==null||p.optString("name").trim().isEmpty())continue;
                    String name=label(p.optString("name"),p.optString("admin2"),p.optString("admin1"),p.optString("country"));
                    try{String xy=coords(p.optDouble("latitude"),p.optDouble("longitude"));
                        if(!name.isEmpty())result.add(new Place(name,xy));}
                    catch(IllegalArgumentException ignored){}
                }
                return result;
            }
        }finally{c.disconnect();}
    }

    private WeatherPlaces(){}
}
