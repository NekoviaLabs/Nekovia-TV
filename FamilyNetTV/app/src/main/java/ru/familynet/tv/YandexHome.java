package ru.familynet.tv;

import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class YandexHome {
    static final String TOKEN = "yandex_iot_token_encrypted";
    static final String DOC = "https://yandex.ru/dev/dialogs/smart-home/doc/ru/concepts/platform-protocol";
    private static final String ORIGIN = "https://api.iot.yandex.net";
    static final class Entry {
        final String id, name, room, kind;
        final Boolean on;
        Entry(String id, String name, String room, String kind, Boolean on) {
            this.id=id;this.name=name;this.room=room;this.kind=kind;this.on=on;
        }
        String key(){return kind+":"+id;}
    }
    static List<Entry> parse(JSONObject doc) {
        Map<String,String> rooms=new HashMap<>();
        Map<String,String> homes=new HashMap<>();
        for(JSONObject home: objects(doc,"households"))homes.put(home.optString("id"),home.optString("name"));
        for(JSONObject room: objects(doc,"rooms")){
            String name=room.optString("name"), home=homes.get(room.optString("household_id"));
            rooms.put(room.optString("id"),home==null||home.isEmpty()?name:home+" · "+name);
        }
        List<Entry> entries=new ArrayList<>();
        for(JSONObject dev: objects(doc,"devices")){
            String type=dev.optString("type"), id=dev.optString("id"), name=dev.optString("name");
            if(!safeId(id)||name.isEmpty()||type.isEmpty())continue;
            Boolean on=null;
            // Commands only for supported categories. Locks, doors and security devices stay read-only.
            boolean allowed=type.equals("devices.types.light")||type.equals("devices.types.switch")||
                type.equals("devices.types.socket")||type.equals("devices.types.thermostat.ac")||
                type.equals("devices.types.humidifier")||type.equals("devices.types.fan");
            if(allowed&&!dev.optString("state").equalsIgnoreCase("offline")){
                for(JSONObject capability:objects(dev,"capabilities")){
                    JSONObject state=capability.optJSONObject("state");
                    if(capability.optString("type").equals("devices.capabilities.on_off")&&state!=null
                        &&state.optString("instance").equals("on")&&state.opt("value") instanceof Boolean)
                        on=(Boolean)state.opt("value");
                }
            }
            String room=rooms.get(dev.optString("room"));
            if(room==null)room=homes.get(dev.optString("household_id"));
            entries.add(new Entry(id,name,room==null?"Без комнаты":room,"device",on));
        }
        for(JSONObject scene:objects(doc,"scenarios"))
            if(safeId(scene.optString("id"))&&!scene.optString("name").isEmpty())
                entries.add(new Entry(scene.optString("id"),scene.optString("name"),"Сценарии","scene",null));
        entries.sort(Comparator.comparing((Entry e)->e.room).thenComparing(e->e.name));
        return Collections.unmodifiableList(entries);
    }
    private static boolean safeId(String id){return id.matches("[a-zA-Z0-9_-]{1,128}");}
    private static List<JSONObject> objects(JSONObject from,String list){
        List<JSONObject> rows=new ArrayList<>(); JSONArray arr=from.optJSONArray(list);
        if(arr!=null)for(int i=0;i<arr.length();i++){JSONObject obj=arr.optJSONObject(i);if(obj!=null)rows.add(obj);}
        return rows;
    }
    static boolean plausibleToken(String token){return token.matches("[A-Za-z0-9._~+/-]{16,2048}={0,2}");}
    static List<Entry> load(String token) throws Exception {return parse(request(token,"/v1.0/user/info",null));}
    static void send(String token,Entry e) throws Exception {
        if(!safeId(e.id))throw new IOException();
        if(e.kind.equals("scene")){request(token,"/v1.0/scenarios/"+e.id+"/actions","");return;}
        if(e.on==null)throw new IOException();
        JSONObject cap=new JSONObject().put("type","devices.capabilities.on_off")
            .put("state",new JSONObject().put("instance","on").put("value",!e.on));
        JSONObject dev=new JSONObject().put("id",e.id).put("actions",new JSONArray().put(cap));
        JSONObject result=request(token,"/v1.0/devices/actions",new JSONObject().put("devices",new JSONArray().put(dev)).toString());
        List<JSONObject> devices=objects(result,"devices");
        if(devices.isEmpty())throw new IOException();
        List<JSONObject> caps=objects(devices.get(0),"capabilities");
        JSONObject state=caps.isEmpty()?null:caps.get(0).optJSONObject("state");
        JSONObject action=state==null?null:state.optJSONObject("action_result");
        if(action==null||!action.optString("status").equals("DONE"))throw new IOException();
    }
    static JSONObject request(String token,String path,String body) throws Exception {
        if(!plausibleToken(token))throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(ORIGIN+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(6000);
        c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
        try{
            if(body!=null){
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int code=c.getResponseCode();
            if(code==401||code==403)throw new SecurityException();
            if(code<200||code>=300)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(bytes.size()+n>2097152)throw new IOException();bytes.write(buf,0,n);}
                JSONObject reply=new JSONObject(bytes.toString("UTF-8"));
                if(!reply.optString("status").equals("ok"))throw new IOException();
                return reply;
            }
        }finally{c.disconnect();}
    }
}
