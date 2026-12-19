package ru.familynet.tv;

import java.util.Arrays;

public final class WallpaperChoiceTest {
    private static void eq(Object expected,Object actual){
        if(!java.util.Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args){
        eq("fuji",WallpaperChoice.resolve("",true,true,true));
        eq("aurora",WallpaperChoice.resolve("",false,true,true));
        eq("ha",WallpaperChoice.resolve("",false,false,true));
        eq("builtin",WallpaperChoice.resolve("",false,false,false));
        eq("local",WallpaperChoice.resolve("local",true,true,true));
        eq("builtin",WallpaperChoice.resolve("builtin",true,true,true));
        eq(null,WallpaperChoice.cleanEntry("../escape.webp"));
        eq(null,WallpaperChoice.cleanEntry("/root.webp"));
        eq(null,WallpaperChoice.cleanEntry("C:\\bad.webp"));
        eq(null,WallpaperChoice.cleanEntry("dir//bad.webp"));
        eq("winter-night.webp",WallpaperChoice.cleanEntry("Pack/WINTER-NIGHT.WEBP"));
        java.util.List<String> files=Arrays.asList("day.webp","night.webp","winter-night.webp","winter-day.webp");
        eq(2,WallpaperChoice.choose(files,"winter",22,0));
        eq(3,WallpaperChoice.choose(files,"winter",10,0));
        eq(1,WallpaperChoice.choose(files,"summer",22,0));
        eq(0,WallpaperChoice.choose(files,"summer",10,1));
        eq(1,WallpaperChoice.choose(Arrays.asList("a.webp","b.webp"),"winter",18,11));
    }
}
