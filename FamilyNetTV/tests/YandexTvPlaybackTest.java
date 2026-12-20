package ru.familynet.tv;

import java.util.List;
import org.json.JSONObject;

public final class YandexTvPlaybackTest {
    private static JSONObject json(String encoded) throws Exception {return new JSONObject(encoded.replace('~','"'));}
    private static void check(boolean value) {if(!value) throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        String valid="~capabilities~:[{~type~:~devices.capabilities.toggle~,~parameters~:{~instance~:~pause~}}]";
        String prefix="{~id~:~tcl~,~name~:~TCL~,~type~:";
        List<YandexTvPlayback.Target> targets=YandexTvPlayback.parseTargets(json("{~devices~:["
            +prefix+"~devices.types.media_device.tv~,"+valid+"},"
            +prefix+"~devices.types.media_device.tv_box~},"
            +prefix+"~devices.types.vacuum_cleaner~,"+valid+"}]}"));
        check(targets.size()==1);
        YandexTvPlayback.Target target=targets.get(0);
        JSONObject action=YandexTvPlayback.payload(target,true).getJSONArray("devices")
            .getJSONObject(0).getJSONArray("actions").getJSONObject(0);
        check(action.getString("type").equals("devices.capabilities.toggle"));
        check(action.getJSONObject("state").getString("instance").equals("pause"));
        check(action.getJSONObject("state").getBoolean("value"));
        check(!YandexTvPlayback.payload(target,false).getJSONArray("devices")
            .getJSONObject(0).getJSONArray("actions").getJSONObject(0).getJSONObject("state").getBoolean("value"));
        String reply="{~status~:~ok~,~devices~:[{~id~:~tcl~,~capabilities~:[{~type~:~devices.capabilities.toggle~,"
            +"~state~:{~instance~:~pause~,~action_result~:{~status~:~DONE~}}}]}]}";
        check(YandexTvPlayback.confirmed(json(reply),target));
        check(!YandexTvPlayback.confirmed(json(reply.replace("DONE","ERROR")),target));
        check(!YandexTvPlayback.confirmed(json(reply.replace("tcl","other")),target));
        check(!YandexTvPlayback.confirmed(json(reply.replace("pause","mute")),target));
    }
}
