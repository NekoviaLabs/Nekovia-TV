package ru.familynet.tv;

import java.util.*;

/** Pure selection rules, independent of Android; filenames match the server catalog. */
final class WallpaperPolicy {
    static final String AUTO="Авто", DYNAMIC="Динамические";
    static final String[] SEASONS={AUTO,"Зима","Весна","Лето","Осень"};
    static final String[] TIMES={AUTO,"Рассвет","Утро","День","Закат","Сумерки","Ночь"};
    static final String[] WEATHERS={AUTO,"Ясно","Переменная облачность","Пасмурно","Дождь","Ливень","Туман","Ветер","Снег","Метель","Мокрый снег","Гроза","Град"};
    static final String[] SOURCES={"Сервер + кеш","Встроенные"};
    static final String[] MODES={DYNAMIC,"День","Рассвет / закат","Ночь","Дождь","Снег"};
    static final String[] TIME_KEYS={"sunrise","morning","day","sunset","twilight","night"};
    static final String[] WEATHER_KEYS={"clear","partlycloudy","overcast","rain","pouring","fog","windy","snow","blizzard","sleet","thunderstorm","hail"};
    private static String option(String value,String[] labels,String[] keys,String fallback) {
        for(int i=1;i<labels.length;i++) if(labels[i].equals(value))return keys[i-1];
        return fallback;
    }
    static String season(int month,String override) {
        String auto=month==12||month<=2?"winter":month<=5?"spring":month<=8?"summer":"autumn";
        return option(override,SEASONS,new String[]{"winter","spring","summer","autumn"},auto);
    }
    static String time(int hour,double elevation,boolean rising,String override,String mode) {
        String t;
        if(Double.isNaN(elevation))t=hour<5||hour>=22?"night":hour<7?"sunrise":hour<11?"morning":hour<17?"day":hour<20?"sunset":"twilight";
        else if(elevation < -6)t="night";
        else if(rising&&elevation<5)t="sunrise";
        else if(!rising&&elevation<0)t="twilight";
        else if(!rising&&elevation<5)t="sunset";
        else if(rising&&hour<12)t="morning";
        else t="day";
        if("День".equals(mode))return "day";
        if("Ночь".equals(mode))return "night";
        if("Рассвет / закат".equals(mode))return hour<12?"sunrise":"sunset";
        return option(override,TIMES,TIME_KEYS,t);
    }
    static String weather(String condition,String season,String override,String mode) {
        String c=condition==null?"":condition.toLowerCase(Locale.ROOT);
        String w;
        switch(c) {
            case "sunny":case "clear-night":case "clear":w="clear";break;
            case "partlycloudy":w="partlycloudy";break;
            case "cloudy":case "overcast":w="overcast";break;
            case "rainy":case "rain":w="rain";break;
            case "pouring":w="pouring";break;
            case "fog":w="fog";break;
            case "windy":case "windy-variant":w="windy";break;
            case "snowy":case "snow":w="snow";break;
            case "blizzard":w="blizzard";break;
            case "snowy-rainy":case "sleet":w="sleet";break;
            case "lightning":case "lightning-rainy":case "thunderstorm":w="thunderstorm";break;
            case "hail":w="hail";break;
            default:w="clear";
        }
        w=option(override,WEATHERS,WEATHER_KEYS,w);
        if("Дождь".equals(mode))w="rain";
        if("Снег".equals(mode))w="snow";
        // Only combinations in the agreed catalog: no summer snow, winter hail/thunderstorm/ downpour.
        if("winter".equals(season)){
            if("pouring".equals(w)||"thunderstorm".equals(w))w="rain";
            if("hail".equals(w))w="sleet";
        }else{
            if("blizzard".equals(w))w="snow";
            if("summer".equals(season)&&("snow".equals(w)||"sleet".equals(w)))w="rain";
        }
        return w;
    }
    static String seasonalAsset(String season,int hour,String phase){
        if(!"winter".equals(season)&&!"spring".equals(season)&&!"summer".equals(season)&&!"autumn".equals(season))season="winter";
        boolean night="Ночь".equals(phase)||(!"День".equals(phase)&&(hour<7||hour>=21));
        return "seasonal/"+season+(night?"-night.webp":"-day.webp");
    }
    static String fallback(String weather,String time){
        if("night".equals(time))return "night";
        if(Arrays.asList("snow","sleet","blizzard").contains(weather))return "snow";
        if(Arrays.asList("rain","pouring","fog","overcast","hail","thunderstorm").contains(weather))return "rain";
        return "day".equals(time)||"morning".equals(time)?"day":"dawn";
    }
    static String key(String season,String weather,String time){return season+"/"+weather+"_"+time;}
    static boolean safeKey(String k){return k!=null&&k.matches("(winter|spring|summer|autumn)/(clear|partlycloudy|overcast|rain|pouring|fog|windy|snow|blizzard|sleet|thunderstorm|hail)_(sunrise|morning|day|sunset|twilight|night)");}
    /** Exact, then same phase with close weather, or close lighting with same weather. Never cross seasons. */
    static List<String> candidates(String season,String weather,String period) {
        LinkedHashSet<String> out=new LinkedHashSet<>();
        out.add(key(season,weather,period));
        String[] similar;
        switch(weather){
            case "blizzard":similar=new String[]{"snow","sleet","overcast"};break;
            case "sleet":similar=new String[]{"snow","rain","overcast"};break;
            case "snow":similar=new String[]{"sleet","overcast"};break;
            case "thunderstorm":case "pouring":case "hail":similar=new String[]{"pouring","rain","overcast"};break;
            case "rain":case "fog":similar=new String[]{"overcast","partlycloudy"};break;
            default:similar=new String[]{"partlycloudy","overcast"};
        }
        for(String w:similar)out.add(key(season,w,period));
        // Preserve brightness class. Do not select daytime when it is night.
        List<String> neighbors=Arrays.asList(period.equals("sunrise")?"morning":period.equals("morning")?"day":period.equals("day")?"morning":period.equals("sunset")?"twilight":period.equals("twilight")?"sunset":"night");
        for(String t:neighbors)out.add(key(season,weather,t));
        out.add(key(season,"clear",period));
        for(String t:neighbors)out.add(key(season,"clear",t));
        return new ArrayList<>(out);
    }
}
