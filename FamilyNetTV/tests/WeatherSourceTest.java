package ru.familynet.tv;

public final class WeatherSourceTest {
    private static void must(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        WeatherSource.Sample home=new WeatherSource.Sample(-4,"cloudy"), web=new WeatherSource.Sample(-3,"snowy");
        must(WeatherSource.INTERNET.equals(WeatherSource.mode(false,WeatherSource.FALLBACK)));
        must(WeatherSource.HA.equals(WeatherSource.mode(true,WeatherSource.HA)));
        must(WeatherSource.FALLBACK.equals(WeatherSource.mode(true,"invalid")));
        must(WeatherSource.pick(WeatherSource.FALLBACK,home,web)==home);
        must(WeatherSource.pick(WeatherSource.FALLBACK,null,web)==web);
        must(WeatherSource.pick(WeatherSource.HA,null,web)==null);
        must(WeatherSource.pick(WeatherSource.INTERNET,home,web)==web);
        must(!WeatherSource.useInternet(WeatherSource.FALLBACK,true,true));
        must(!WeatherSource.useInternet(WeatherSource.FALLBACK,false,false));
        must(WeatherSource.useInternet(WeatherSource.FALLBACK,false,true));
        must(WeatherSource.useInternet(WeatherSource.INTERNET,true,false));
        must(WeatherSource.coords("48.85, 2.35")[0]==48.85);
        for(String bad:new String[]{"91,0","0,181","0,","2,NaN","2e1, 0","1,0&x=y"}){
            try{WeatherSource.coords(bad);throw new AssertionError(bad);}catch(IllegalArgumentException expected){}
        }
        must(WeatherSource.condition(0,false).equals("clear-night"));
        must(WeatherSource.condition(86,true).equals("snowy"));
        System.out.println("WeatherSourceTest passed");
    }
}
