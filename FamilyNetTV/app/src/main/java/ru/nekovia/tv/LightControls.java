package ru.nekovia.tv;
import org.json.*;
import java.util.*;

/** Derive controls from advertised HA light color modes; never offer color to an on/off-only light. */
final class LightControls {
    private static Set<String> modes(JSONObject attrs){
        Set<String> modes=new HashSet<>();JSONArray a=attrs.optJSONArray("supported_color_modes");
        if(a!=null)for(int i=0;i<a.length();i++)modes.add(a.optString(i));return modes;
    }
    static boolean haColor(JSONObject attrs){
        Set<String> m=modes(attrs);
        return m.contains("hs")||m.contains("xy")||m.contains("rgb")||m.contains("rgbw")||m.contains("rgbww");
    }
    static boolean haTemperature(JSONObject attrs){return modes(attrs).contains("color_temp");}
    static boolean haBrightness(JSONObject attrs){
        Set<String> m=modes(attrs);
        return haColor(attrs)||haTemperature(attrs)||m.contains("brightness")||m.contains("white")||(m.isEmpty()&&attrs.has("brightness")&&!attrs.isNull("brightness"));
    }
    static int brightnessPercent(JSONObject attrs){return Math.max(1,Math.min(100,(int)Math.round(attrs.optDouble("brightness",255)*100/255)));}
    static int minKelvin(JSONObject attrs){
        int value=attrs.optInt("min_color_temp_kelvin",0),mired=attrs.optInt("max_mireds",0);
        return value>0?value:mired>0?Math.round(1_000_000f/mired):2000;
    }
    static int maxKelvin(JSONObject attrs){
        int value=attrs.optInt("max_color_temp_kelvin",0),mired=attrs.optInt("min_mireds",0);
        return Math.max(minKelvin(attrs),value>0?value:mired>0?Math.round(1_000_000f/mired):6500);
    }
    static String pretty(double value){return Math.abs(value-Math.round(value))<0.00001?Long.toString(Math.round(value)):String.format(Locale.ROOT,"%.1f",value);}
    private LightControls(){}
}
