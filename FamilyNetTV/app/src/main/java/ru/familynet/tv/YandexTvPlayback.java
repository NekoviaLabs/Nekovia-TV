package ru.familynet.tv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class YandexTvPlayback {
    private static final String TOGGLE = "devices.capabilities.toggle";
    private static final String PAUSE = "pause";
    static final class Target {
        final String id, name, type;
        private Target(String id, String name, String type) {
            this.id=id; this.name=name; this.type=type;
        }
    }

    private YandexTvPlayback() {}

    static List<Target> load(String token) throws Exception {
        return parseTargets(YandexHome.request(token, "/v1.0/user/info", null));
    }

    static List<Target> parseTargets(JSONObject root) {
        List<Target> result=new ArrayList<>();
        JSONArray devices=root.optJSONArray("devices");
        if(devices!=null)for(int i=0;i<devices.length();i++){
            JSONObject d=devices.optJSONObject(i);
            if(d==null) continue;
            String id=d.optString("id"), type=d.optString("type"), name=d.optString("name");
            if(!id.matches("[A-Za-z0-9_-]{1,128}") || name.trim().isEmpty()
                || (!"devices.types.media_device.tv".equals(type)
                    && !"devices.types.media_device.tv_box".equals(type))) continue;
            JSONArray caps=d.optJSONArray("capabilities");
            if(caps==null) continue;
            for(int j=0;j<caps.length();j++){
                JSONObject cap=caps.optJSONObject(j);
                JSONObject params=cap==null?null:cap.optJSONObject("parameters");
                if(params!=null && TOGGLE.equals(cap.optString("type")) && PAUSE.equals(params.optString("instance"))){
                    result.add(new Target(id,name,type)); break;
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    static JSONObject payload(Target target, boolean pause) throws Exception {
        JSONObject state=new JSONObject().put("instance",PAUSE).put("value",pause);
        JSONObject action=new JSONObject().put("type",TOGGLE).put("state",state);
        JSONObject device=new JSONObject().put("id",target.id).put("actions",new JSONArray().put(action));
        return new JSONObject().put("devices",new JSONArray().put(device));
    }

    static boolean confirmed(JSONObject root, Target target) {
        if(!"ok".equals(root.optString("status"))) return false;
        JSONArray devices=root.optJSONArray("devices");
        if(devices==null || devices.length()!=1) return false;
        JSONObject device=devices.optJSONObject(0);
        if(device==null || !target.id.equals(device.optString("id"))) return false;
        JSONArray caps=device.optJSONArray("capabilities");
        if(caps==null || caps.length()!=1) return false;
        JSONObject cap=caps.optJSONObject(0);
        JSONObject state=cap==null?null:cap.optJSONObject("state");
        if(state==null || !TOGGLE.equals(cap.optString("type")) || !PAUSE.equals(state.optString("instance"))) return false;
        JSONObject action=state.optJSONObject("action_result");
        return action!=null && "DONE".equals(action.optString("status"));
    }

    static void sendPause(String token, Target target, boolean pause) throws Exception {
        JSONObject reply=YandexHome.request(token,"/v1.0/devices/actions",payload(target,pause).toString());
        if(!confirmed(reply,target)) throw new IOException("TV pause action not confirmed");
    }
}
