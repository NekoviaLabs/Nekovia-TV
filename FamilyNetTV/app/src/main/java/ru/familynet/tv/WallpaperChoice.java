package ru.familynet.tv;

import java.util.*;

final class WallpaperChoice {
    static final String FUJI="fuji", AURORA="aurora", HA="ha", LOCAL="local", BUILTIN="builtin";
    static String resolve(String configured,boolean legacyFuji,boolean legacyAurora,boolean legacyHa){
        if(FUJI.equals(configured)||AURORA.equals(configured)||HA.equals(configured)
            ||LOCAL.equals(configured)||BUILTIN.equals(configured))return configured;
        return legacyFuji?FUJI:legacyAurora?AURORA:legacyHa?HA:BUILTIN;
    }
    static String cleanEntry(String name){
        if(name==null||name.isEmpty()||name.length()>200||name.startsWith("/")||name.indexOf('\\')>=0||name.indexOf(':')>=0)return null;
        String[] parts=name.split("/",-1);
        for(String part:parts)if(part.isEmpty()||".".equals(part)||"..".equals(part))return null;
        String base=parts[parts.length-1].toLowerCase(Locale.ROOT);
        if(base.indexOf('\t')>=0||base.indexOf('\n')>=0||base.indexOf('\r')>=0)return null;
        return base;
    }
    static int choose(List<String> names,String season,int hour,long halfHour){
        if(names.size()<=1)return 0;
        String phase=hour<7||hour>=21?"night":"day";
        int pos=names.indexOf(season+"-"+phase+".webp");
        if(pos<0)pos=names.indexOf(phase+".webp");
        return pos>=0?pos:(int)Math.floorMod(halfHour,(long)names.size());
    }
}
