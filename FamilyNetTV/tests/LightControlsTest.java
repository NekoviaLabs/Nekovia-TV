package ru.nekovia.tv;
import org.json.*;
public final class LightControlsTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        JSONObject onoff=new JSONObject("{supported_color_modes:['on_off']}");
        check(!LightControls.haBrightness(onoff)&&!LightControls.haColor(onoff)&&!LightControls.haTemperature(onoff));
        JSONObject color=new JSONObject("{supported_color_modes:['rgbww','color_temp'],brightness:127,min_color_temp_kelvin:2700,max_color_temp_kelvin:6500}");
        check(LightControls.haBrightness(color)&&LightControls.haColor(color)&&LightControls.haTemperature(color));
        check(LightControls.minKelvin(color)==2700&&LightControls.maxKelvin(color)==6500&&LightControls.brightnessPercent(color)==50);
        JSONObject white=new JSONObject("{supported_color_modes:['color_temp'],min_mireds:153,max_mireds:370}");
        check(!LightControls.haColor(white)&&LightControls.haTemperature(white)&&LightControls.haBrightness(white)&&LightControls.minKelvin(white)>2600);
        check(LightControls.pretty(50.0).equals("50"));
        System.out.println("LightControlsTest: OK");
    }
}
