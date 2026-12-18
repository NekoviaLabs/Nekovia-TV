package ru.familynet.tv;
final class SettingsSyncTest {
    private static void eq(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        SettingsSync s=new SettingsSync();String id="input_number.fntv_size";s.put(id,110);
        eq(s.blocked(id));eq(!s.confirm(id,"100.0"));eq(s.blocked(id));
        s.get(id).inFlight=true;eq(!s.confirm(id,"110.0"));s.get(id).inFlight=false;eq(s.confirm(id,"110.0"));eq(!s.blocked(id));
        s.put(id,75);SettingsSync.Edit old=s.get(id);s.put(id,90);eq(s.get(id)!=old);eq(!s.confirm(id,"75"));eq(s.confirm(id,"90.0"));
        s.put("input_boolean.fntv_auto_standby",false);eq(!s.confirm("input_boolean.fntv_auto_standby","on"));eq(s.confirm("input_boolean.fntv_auto_standby","off"));
        s.put("input_select.fntv_wallpaper_season","Зима");eq(!s.confirm("input_select.fntv_wallpaper_season","Авто"));eq(s.confirm("input_select.fntv_wallpaper_season","Зима"));
        s.put(id,100);s.get(id).attempts=3;s.resetAttempts();eq(s.get(id).attempts==0);s.clear();eq(s.size()==0);
        System.out.println("SettingsSyncTest passed");
    }
}
