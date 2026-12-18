package ru.familynet.tv;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class WeatherSource {
    static final String HA="HAOS", INTERNET="Интернет", FALLBACK="HAOS → Интернет";
    static final class Sample {
        final double celsius;
        final String condition;
        Sample(double celsius,String condition){this.celsius=celsius;this.condition=condition;}
    }
    static String mode(boolean enabled,String configured){
        if(!enabled)return INTERNET;
        return HA.equals(configured)||INTERNET.equals(configured)?configured:FALLBACK;
    }
    static Sample pick(String mode,Sample ha,Sample web){
        if(HA.equals(mode))return ha;
        if(INTERNET.equals(mode))return web;
        return ha!=null?ha:web;
    }
    static boolean useInternet(String mode,boolean haAvailable,boolean waitOver){
        return INTERNET.equals(mode)||FALLBACK.equals(mode)&&!haAvailable&&waitOver;
    }
    static double[] coords(String value){
        String[] parts=value.split(",",-1);
        if(parts.length!=2||!parts[0].trim().matches("[+-]?[0-9]{1,3}(\\.[0-9]{1,8})?")||!parts[1].trim().matches("[+-]?[0-9]{1,3}(\\.[0-9]{1,8})?"))throw new IllegalArgumentException();
        double a=Double.parseDouble(parts[0].trim()), b=Double.parseDouble(parts[1].trim());
        if(Math.abs(a)>90||Math.abs(b)>180)throw new IllegalArgumentException();
        return new double[]{a,b};
    }
    static String condition(int code,boolean day){
        if(code==0)return day?"sunny":"clear-night";
        if(code==1||code==2)return "partlycloudy";
        if(code==3)return "cloudy";
        if(code==45||code==48)return "fog";
        if(code>=71&&code<=77||code==85||code==86)return "snowy";
        if(code>=51&&code<=67||code>=80&&code<=82)return "rainy";
        if(code>=95)return "lightning";
        return "";
    }
    static Sample fetch(String coords) throws Exception {
        double[] xy=coords(coords);
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.open-meteo.com/v1/forecast?latitude="+xy[0]+"&longitude="+xy[1]+"&current=temperature_2m,weather_code,is_day&temperature_unit=celsius").openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(7000);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Weather unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[2048];
                for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>32768)throw new IOException();out.write(buf,0,n);}
                JSONObject current=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONObject("current");
                double t=current.getDouble("temperature_2m");
                String state=condition(current.getInt("weather_code"),current.getInt("is_day")==1);
                if(!Double.isFinite(t)||state.isEmpty())throw new IOException();
                return new Sample(t,state);
            }
        }finally{c.disconnect();}
    }
}
