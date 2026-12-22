package ru.nekovia.tv;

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
        final String id,name,room,kind,homeId,homeName,roomId,type,details;
        final Boolean on;
        final List<Action> actions;
        Entry(String id,String name,String room,String kind,Boolean on,String homeId,String homeName,String roomId,String type,String details,List<Action> actions){
            this.id=id;this.name=name;this.room=room;this.kind=kind;this.on=on;this.homeId=homeId;this.homeName=homeName;this.roomId=roomId;this.type=type;this.details=details;this.actions=actions;
        }
        String key(){return kind+":"+id;}
    }
    static final class Action {
        final String name,type,instance;final Object value;
        Action(String name,String type,String instance,Object value){this.name=name;this.type=type;this.instance=instance;this.value=value;}
    }
    static List<Entry> parse(JSONObject doc) {
        Map<String,String> rooms=new HashMap<>(),homes=new HashMap<>(),roomHomes=new HashMap<>();
        for(JSONObject home:objects(doc,"households"))homes.put(home.optString("id"),home.optString("name"));
        for(JSONObject room:objects(doc,"rooms")){rooms.put(room.optString("id"),room.optString("name"));roomHomes.put(room.optString("id"),room.optString("household_id"));}
        List<Entry> entries=new ArrayList<>();
        for(JSONObject dev:objects(doc,"devices")){
            String type=dev.optString("type"),id=dev.optString("id"),name=dev.optString("name");
            if(!safeId(id)||name.isEmpty()||!supportedType(type))continue;
            String roomId=RoomCatalog.value(dev,"room"),homeId=RoomCatalog.value(dev,"household_id");
            if(homeId.isEmpty())homeId=roomHomes.getOrDefault(roomId,"");
            String room=rooms.getOrDefault(roomId,"Без комнаты");
            Boolean on=null;ArrayList<Action> actions=new ArrayList<>();ArrayList<String> details=new ArrayList<>();
            boolean readOnly=type.startsWith("devices.types.sensor"),available=!dev.optString("state").equalsIgnoreCase("offline");
            for(JSONObject capability:objects(dev,"capabilities")){
                String cap=capability.optString("type");JSONObject state=capability.optJSONObject("state"),param=capability.optJSONObject("parameters");
                if(state==null)continue;if(param==null)param=new JSONObject();String instance=state.optString("instance");Object value=state.opt("value");
                if(cap.endsWith(".on_off")&&instance.equals("on")&&value instanceof Boolean&&!readOnly&&available){
                    on=(Boolean)value;actions.add(new Action(on?"Выключить":"Включить",cap,instance,!on));
                }else if(cap.endsWith(".range")&&value instanceof Number&&Arrays.asList("temperature","brightness","open","humidity").contains(instance)){
                    double n=((Number)value).doubleValue();details.add(instanceName(instance)+" "+String.format(Locale.ROOT,"%.1f",n));
                    JSONObject range=param.optJSONObject("range");
                    if(!readOnly&&available&&range!=null){
                        double min=range.optDouble("min",Double.NaN),max=range.optDouble("max",Double.NaN),step=range.optDouble("precision",1);
                        if(Double.isFinite(min)&&Double.isFinite(max)&&Double.isFinite(step)&&step>0&&max>=min){
                            double change=instance.equals("open")||instance.equals("brightness")?Math.max(step,10):step;
                            for(double next:new double[]{Math.max(min,n-change),Math.min(max,n+change)})if(Math.abs(next-n)>0.0001)
                                actions.add(new Action(instanceName(instance)+" "+String.format(Locale.ROOT,"%.1f",next),cap,instance,next));
                            if(instance.equals("open")){actions.add(new Action("Закрыть",cap,instance,min));actions.add(new Action("Открыть",cap,instance,max));}
                        }
                    }
                }else if(cap.endsWith(".mode")&&value instanceof String&&Arrays.asList("thermostat","fan_speed","heat").contains(instance)){
                    details.add(instanceName(instance)+": "+value);
                    if(!readOnly&&available)for(JSONObject mode:objects(param,"modes")){String v=mode.optString("value");if(!v.isEmpty()&&!v.equals(value))actions.add(new Action(instanceName(instance)+": "+v,cap,instance,v));}
                }
            }
            for(JSONObject property:objects(dev,"properties")){
                JSONObject state=property.optJSONObject("state"),param=property.optJSONObject("parameters");if(state==null)continue;
                String instance=state.optString("instance");if(Arrays.asList("temperature","humidity","illumination","co2_level","power","motion","open","water_leak","smoke").contains(instance)){
                    Object value=state.opt("value");if(value!=null&&value!=JSONObject.NULL)details.add(instanceName(instance)+": "+value+(param==null?"":" "+param.optString("unit","").replace("unit.","")));
                }
            }
            if(readOnly&&details.isEmpty())continue;
            String status=available?String.join(" · ",details):"Недоступно";
            entries.add(new Entry(id,name,room,"device",on,homeId,homes.getOrDefault(homeId,""),roomId,type,status,actions));
        }
        for(JSONObject scene:objects(doc,"scenarios"))if(safeId(scene.optString("id"))&&!scene.optString("name").isEmpty()){
            String homeId=RoomCatalog.value(scene,"household_id");
            entries.add(new Entry(scene.optString("id"),scene.optString("name"),"Сценарии","scene",null,homeId,homes.getOrDefault(homeId,""),"","scene","",Collections.emptyList()));
        }
        entries.sort(Comparator.comparing((Entry e)->e.homeName).thenComparing(e->e.room).thenComparing(e->e.name));
        return Collections.unmodifiableList(entries);
    }
    static Set<String> inventoryIdentity(List<Entry> entries){
        Set<String> result=new HashSet<>();
        for(Entry entry:entries){result.add(entry.key());if(!entry.homeId.isEmpty())result.add("household:"+entry.homeId);}
        return result;
    }
    static boolean disjointInventories(Set<String> old,Set<String> next){return !old.isEmpty()&&!next.isEmpty()&&Collections.disjoint(old,next);}
    static boolean supportedType(String type){
        return Arrays.asList("devices.types.light","devices.types.switch","devices.types.socket","devices.types.thermostat.ac","devices.types.thermostat","devices.types.humidifier","devices.types.fan","devices.types.openable.curtain").contains(type)||type.startsWith("devices.types.sensor")||type.startsWith("devices.types.light.")||type.startsWith("devices.types.switch.")||type.startsWith("devices.types.openable.curtain.");
    }
    static String instanceName(String i){switch(i){case "temperature":return "Температура";case "humidity":return "Влажность";case "brightness":return "Яркость";case "open":return "Открытие";case "thermostat":return "Режим";case "fan_speed":return "Скорость";case "illumination":return "Освещённость";case "co2_level":return "CO₂";default:return i;}}
    private static boolean safeId(String id){return id.matches("[a-zA-Z0-9_-]{1,128}");}
    private static List<JSONObject> objects(JSONObject from,String list){
        List<JSONObject> rows=new ArrayList<>(); JSONArray arr=from.optJSONArray(list);
        if(arr!=null)for(int i=0;i<arr.length();i++){JSONObject obj=arr.optJSONObject(i);if(obj!=null)rows.add(obj);}
        return rows;
    }
    static boolean plausibleToken(String token){return token.matches("[A-Za-z0-9._~+/-]{16,2048}={0,2}");}
    static List<Entry> load(String token) throws Exception {return parse(request(token,"/v1.0/user/info",null));}
    static void send(String token,Entry e) throws Exception {send(token,e,null);}
    static void send(String token,Entry e,Action chosen) throws Exception {
        if(!safeId(e.id))throw new IOException();
        if(e.kind.equals("scene")){request(token,"/v1.0/scenarios/"+e.id+"/actions","");return;}
        if(chosen==null||!e.actions.contains(chosen))throw new IOException();
        JSONObject cap=new JSONObject().put("type",chosen.type)
            .put("state",new JSONObject().put("instance",chosen.instance).put("value",chosen.value));
        JSONObject dev=new JSONObject().put("id",e.id).put("actions",new JSONArray().put(cap));
        JSONObject result=request(token,"/v1.0/devices/actions",new JSONObject().put("devices",new JSONArray().put(dev)).toString());
        verifyActionResult(result,e.id,chosen.type,chosen.instance);
    }
    private static boolean errorField(JSONObject value,String name){return value.has(name)&&!value.isNull(name)&&!value.optString(name,"").isEmpty();}
    private static boolean reportedError(JSONObject value){
        if(errorField(value,"error_code")||errorField(value,"error_message")||errorField(value,"error")||"ERROR".equalsIgnoreCase(value.optString("status")))return true;
        if(!value.has("action_result")||value.isNull("action_result"))return false;
        JSONObject action=value.optJSONObject("action_result");
        return action==null||!"DONE".equals(action.optString("status"))||errorField(action,"error_code")||errorField(action,"error_message")||errorField(action,"error");
    }
    // Requests contain exactly one device and one capability. Reject missing or ambiguous
    // acknowledgements, unexpected IDs, duplicate matches and reported errors at any level.
    static void verifyActionResult(JSONObject result,String deviceId,String capabilityType,String instance)throws IOException{
        if(result==null||!"ok".equals(result.optString("status"))||reportedError(result))throw new IOException();
        JSONArray devices=result.optJSONArray("devices");
        if(devices==null||devices.length()!=1)throw new IOException();
        JSONObject device=devices.optJSONObject(0);
        if(device==null||!deviceId.equals(device.optString("id"))||reportedError(device))throw new IOException();
        JSONArray caps=device.optJSONArray("capabilities");
        if(caps==null||caps.length()!=1)throw new IOException();
        JSONObject cap=caps.optJSONObject(0);
        if(cap==null||!capabilityType.equals(cap.optString("type"))||reportedError(cap))throw new IOException();
        JSONObject state=cap.optJSONObject("state");
        if(state==null||!instance.equals(state.optString("instance"))||reportedError(state))throw new IOException();
        JSONObject action=state.optJSONObject("action_result");
        if(action==null||!"DONE".equals(action.optString("status"))||reportedError(action))throw new IOException();
    }
    static final class AuthFailure extends SecurityException {private static final long serialVersionUID=1L;final int status;AuthFailure(int status){this.status=status;}}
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
            if(code==401||code==403)throw new AuthFailure(code);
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
