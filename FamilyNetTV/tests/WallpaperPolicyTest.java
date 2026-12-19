package ru.familynet.tv;

import java.util.*;

public final class WallpaperPolicyTest {
    private static void eq(String expected,String got){if(!expected.equals(got))throw new AssertionError(expected+" != "+got);}
    private static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        for(String season:new String[]{"winter","spring","summer","autumn"}){
            if(!WallpaperPolicy.seasonalAsset(season,7,"Авто").equals("seasonal/"+season+"-day.webp"))throw new AssertionError(season);
            if(!WallpaperPolicy.seasonalAsset(season,21,"Авто").equals("seasonal/"+season+"-night.webp"))throw new AssertionError(season);
        }
        if(!WallpaperPolicy.seasonalAsset("winter",12,"Ночь").endsWith("-night.webp"))throw new AssertionError("manual night");
        if(!WallpaperPolicy.seasonalAsset("winter",23,"День").endsWith("-day.webp"))throw new AssertionError("manual day");
        eq("winter",WallpaperPolicy.season(12,"Авто"));eq("winter",WallpaperPolicy.season(1,"Авто"));
        eq("spring",WallpaperPolicy.season(3,"Авто"));eq("summer",WallpaperPolicy.season(8,"Авто"));
        eq("autumn",WallpaperPolicy.season(10,"Авто"));eq("winter",WallpaperPolicy.season(6,"Зима"));
        eq("sunrise",WallpaperPolicy.time(7,1,true,"Авто","Динамические"));
        eq("morning",WallpaperPolicy.time(9,12,true,"Авто","Динамические"));
        eq("day",WallpaperPolicy.time(14,15,false,"Авто","Динамические"));
        eq("sunset",WallpaperPolicy.time(17,2,false,"Авто","Динамические"));
        eq("twilight",WallpaperPolicy.time(17,-2,false,"Авто","Динамические"));
        eq("night",WallpaperPolicy.time(20,-12,false,"Авто","Динамические"));
        eq("night",WallpaperPolicy.time(2,Double.NaN,false,"Авто","Динамические"));
        eq("day",WallpaperPolicy.time(2,-12,false,"Авто","День"));
        eq("twilight",WallpaperPolicy.time(12,40,true,"Сумерки","Динамические"));
        eq("sleet",WallpaperPolicy.weather("snowy-rainy","winter","Авто","Динамические"));
        eq("overcast",WallpaperPolicy.weather("cloudy","winter","Авто","Динамические"));
        eq("rain",WallpaperPolicy.weather("snowy","summer","Авто","Динамические"));
        eq("rain",WallpaperPolicy.weather("lightning-rainy","winter","Авто","Динамические"));
        eq("rain",WallpaperPolicy.weather("pouring","winter","Авто","Динамические"));
        eq("snow",WallpaperPolicy.weather("sunny","winter","Снег","Динамические"));
        eq("spring/rain_night",WallpaperPolicy.candidates("spring","rain","night").get(0));
        for(String c:WallpaperPolicy.candidates("spring","rain","night")){ok(c.startsWith("spring/"));ok(c.endsWith("_night"));ok(WallpaperPolicy.safeKey(c));}
        ok(!WallpaperPolicy.safeKey("../secrets"));
        eq("night",WallpaperPolicy.fallback("snow","night"));
        System.out.println("Wallpaper policy checks passed");
    }
}
