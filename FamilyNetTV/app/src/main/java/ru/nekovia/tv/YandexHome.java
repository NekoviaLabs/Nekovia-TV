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
    private static final String POWER="devices.capabilities.on_off", RANGE="devices.capabilities.range", COLOR="devices.capabilities.color_setting";
    static final class Range {
        final double min,max,step,current;
        Range(double min,double max,double step,double current){this.min=min;this.max=max;this.step=step;this.current=current;}
        boolean accepts(double value){return Double.isFinite(value)&&value>=min&&value<=max;}
    }
    static final class Entry {
        final String id,name,room,kind,homeId,homeName,roomId,type,details,colorModel;
        final Boolean on;
        final List<Action> actions;
        final Range brightness;
        final int colorH,colorS,colorV,minKelvin,maxKelvin,currentKelvin;
        final Set<String> members;
        private final Action power;
        Entry(String id,String name,String room,String kind,Boolean on,String homeId,String homeName,String roomId,String type,String details,List<Action> actions,
              Action power,Range brightness,String colorModel,int[] hsv,int minKelvin,int maxKelvin,int currentKelvin,Set<String> members){
            this.id=id;this.name=name;this.room=room;this.kind=kind;this.on=on;this.homeId=homeId;this.homeName=homeName;this.roomId=roomId;this.type=type;this.details=details;
            this.actions=Collections.unmodifiableList(new ArrayList<>(actions));this.power=power;this.brightness=brightness;this.colorModel=colorModel;
            this.colorH=hsv[0];this.colorS=hsv[1];this.colorV=hsv[2];this.minKelvin=minKelvin;this.maxKelvin=maxKelvin;this.currentKelvin=currentKelvin;
            this.members=Collections.unmodifiableSet(new HashSet<>(members));
        }
        String key(){return kind+":"+id;}
        Action powerAction(){return power;}
        Action brightnessAction(double n){
            if(brightness==null||!brightness.accepts(n))return null;
            double v=Math.max(brightness.min,Math.min(brightness.max,brightness.min+Math.round((n-brightness.min)/brightness.step)*brightness.step));
            return new Action("Яркость",RANGE,"brightness",v);
        }
        Action colorAction(int h,int s,int v){
            if(!validHsv(h,s,v)||colorModel.isEmpty())return null;
            if(colorModel.equals("rgb"))return new Action("Цвет",COLOR,"rgb",hsvToRgb(h,s,v));
            try{return new Action("Цвет",COLOR,"hsv",new JSONObject().put("h",h).put("s",s).put("v",v));}
            catch(JSONException error){return null;}
        }
        Action temperatureAction(int kelvin){
            if(minKelvin<=0||kelvin<minKelvin||kelvin>maxKelvin)return null;
            return new Action("Температура цвета",COLOR,"temperature_k",kelvin);
        }
        boolean accepts(Action action){
            if(action==null)return false;
            if(actions.contains(action))return true;
            if(RANGE.equals(action.type)&&"brightness".equals(action.instance)&&action.value instanceof Number&&brightness!=null){
                double n=((Number)action.value).doubleValue();
                Action candidate=brightnessAction(n);return candidate!=null&&Math.abs(((Number)candidate.value).doubleValue()-n)<0.000001;
            }
            if(!COLOR.equals(action.type))return false;
            if("temperature_k".equals(action.instance))return integer(action.value)&&temperatureAction(((Number)action.value).intValue())!=null;
            if(!colorModel.equals(action.instance))return false;
            if("rgb".equals(colorModel))return integer(action.value)&&number(action.value)>=0&&number(action.value)<=0xffffff;
            if("hsv".equals(colorModel)&&action.value instanceof JSONObject){
                JSONObject hsv=(JSONObject)action.value;return hsv.length()==3&&integer(hsv.opt("h"))&&integer(hsv.opt("s"))&&integer(hsv.opt("v"))
                    &&validHsv(hsv.optInt("h"),hsv.optInt("s"),hsv.optInt("v"));
            }
            return false;
        }
    }
    static final class Action {
        final String name,type,instance;final Object value;
        Action(String name,String type,String instance,Object value){this.name=name;this.type=type;this.instance=instance;this.value=value;}
    }
    private static double number(Object value){return value instanceof Number?((Number)value).doubleValue():Double.NaN;}
    private static boolean integer(Object value){double n=number(value);return Double.isFinite(n)&&n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE&&n==Math.rint(n);}
    private static boolean validHsv(int h,int s,int v){return h>=0&&h<=360&&s>=0&&s<=100&&v>=0&&v<=100;}
    private static int hsvToRgb(int h,int s,int v){
        double hue=(h%360)/60.0, c=v/100.0*s/100.0,x=c*(1-Math.abs(hue%2-1)),m=v/100.0-c;
        double r=0,g=0,b=0;
        switch((int)hue){case 0:r=c;g=x;break;case 1:r=x;g=c;break;case 2:g=c;b=x;break;case 3:g=x;b=c;break;case 4:r=x;b=c;break;default:r=c;b=x;}
        return ((int)Math.round((r+m)*255)<<16)|((int)Math.round((g+m)*255)<<8)|(int)Math.round((b+m)*255);
    }
    private static int[] rgbToHsv(int rgb){
        double r=((rgb>>16)&255)/255.0,g=((rgb>>8)&255)/255.0,b=(rgb&255)/255.0;
        double max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),d=max-min,h=0;
        if(d>0){if(max==r)h=(g-b)/d;else if(max==g)h=2+(b-r)/d;else h=4+(r-g)/d;}
        return new int[]{(int)Math.round((h*60+360)%360)%360,(int)Math.round(max==0?0:100*d/max),(int)Math.round(max*100)};
    }
    private static Range parseRange(JSONObject param,Object value,String instance){
        JSONObject range=param.optJSONObject("range");
        if(range==null&&!instance.equals("brightness"))return null;
        if(range==null)range=new JSONObject();
        double min=range.optDouble("min",instance.equals("brightness")?0:Double.NaN),max=range.optDouble("max",instance.equals("brightness")?100:Double.NaN),step=range.optDouble("precision",1);
        if(!Double.isFinite(min)||!Double.isFinite(max)||!Double.isFinite(step)||step<=0||max<min||(instance.equals("brightness")&&(min<0||max>100)))return null;
        double n=number(value);return new Range(min,max,step,Double.isFinite(n)&&n>=min&&n<=max?n:Double.NaN);
    }
    static List<Entry> parse(JSONObject doc) {
        Map<String,String> rooms=new HashMap<>(),homes=new HashMap<>(),roomHomes=new HashMap<>(),memberRooms=new HashMap<>(),memberHomes=new HashMap<>();
        for(JSONObject home:objects(doc,"households"))homes.put(home.optString("id"),home.optString("name"));
        for(JSONObject room:objects(doc,"rooms")){rooms.put(room.optString("id"),room.optString("name"));roomHomes.put(room.optString("id"),room.optString("household_id"));}
        List<Entry> entries=new ArrayList<>();
        for(JSONObject dev:objects(doc,"devices")){
            String roomId=RoomCatalog.value(dev,"room"),homeId=RoomCatalog.value(dev,"household_id");
            if(homeId.isEmpty())homeId=roomHomes.getOrDefault(roomId,"");
            memberRooms.put(dev.optString("id"),roomId);memberHomes.put(dev.optString("id"),homeId);
            Entry entry=parseEntry(dev,"device",roomId,rooms.getOrDefault(roomId,"Без комнаты"),homeId,homes,Collections.emptySet());
            if(entry!=null)entries.add(entry);
        }
        for(JSONObject group:objects(doc,"groups")){
            JSONArray devices=group.optJSONArray("devices");if(devices==null||devices.length()==0)continue;
            Set<String> members=new HashSet<>();Set<String> memberRoomSet=new HashSet<>(),memberHomeSet=new HashSet<>();
            boolean valid=true;for(int i=0;i<devices.length();i++){String id=devices.optString(i);
                if(!safeId(id)||!members.add(id)){valid=false;break;}memberRoomSet.add(memberRooms.getOrDefault(id,""));memberHomeSet.add(memberHomes.getOrDefault(id,""));
            }
            if(!valid)continue;
            String roomId=memberRoomSet.size()==1?memberRoomSet.iterator().next():"",homeId=RoomCatalog.value(group,"household_id");
            if(homeId.isEmpty()&&memberHomeSet.size()==1)homeId=memberHomeSet.iterator().next();
            String room=rooms.getOrDefault(roomId,"Группы");
            Entry entry=parseEntry(group,"group",roomId,room,homeId,homes,members);
            if(entry!=null)entries.add(entry);
        }
        for(JSONObject scene:objects(doc,"scenarios"))if(safeId(scene.optString("id"))&&!scene.optString("name").isEmpty()){
            String homeId=RoomCatalog.value(scene,"household_id");
            entries.add(new Entry(scene.optString("id"),scene.optString("name"),"Сценарии","scene",null,homeId,homes.getOrDefault(homeId,""),"","scene","",Collections.emptyList(),null,null,"",new int[]{0,0,100},0,0,0,Collections.emptySet()));
        }
        entries.sort(Comparator.comparing((Entry e)->e.homeName).thenComparing(e->e.room).thenComparing(e->e.name));
        return Collections.unmodifiableList(entries);
    }
    private static Entry parseEntry(JSONObject dev,String kind,String roomId,String room,String homeId,Map<String,String> homes,Set<String> members){
        String type=dev.optString("type"),id=dev.optString("id"),name=dev.optString("name");
        if(!safeId(id)||name.isEmpty()||!supportedType(type))return null;
        boolean readOnly=type.startsWith("devices.types.sensor"),available=!dev.optString("state").equalsIgnoreCase("offline");
        boolean writable=!readOnly&&available,hasPower=false;Boolean on=null;Action power=null;Range brightness=null;
        String colorModel="";int[] hsv={0,0,100};int minK=0,maxK=0,currentK=0;
        List<Action> actions=new ArrayList<>();List<String> details=new ArrayList<>();
        for(JSONObject capability:objects(dev,"capabilities")){
            String cap=capability.optString("type");JSONObject state=capability.optJSONObject("state"),param=capability.optJSONObject("parameters");
            if(param==null)param=new JSONObject();
            String instance=state==null?"":state.optString("instance");Object value=state==null?null:state.opt("value");
            if(cap.equals(POWER)&&!hasPower&&(instance.isEmpty()||instance.equals("on"))&&writable){
                hasPower=true;
                if(value instanceof Boolean){on=(Boolean)value;power=new Action(on?"Выключить":"Включить",cap,"on",!on);actions.add(power);}
                else if(Boolean.FALSE.equals(capability.opt("retrievable"))&&(!param.has("split")||Boolean.FALSE.equals(param.opt("split")))){
                    power=new Action("Переключить",cap,"on",true);actions.add(power);
                }else{actions.add(new Action("Включить",cap,"on",true));actions.add(new Action("Выключить",cap,"on",false));}
            }else if(cap.equals(RANGE)){
                if(instance.isEmpty())instance=param.optString("instance");
                if(!Arrays.asList("temperature","brightness","open","humidity").contains(instance))continue;
                double n=number(value);if(Double.isFinite(n))details.add(instanceName(instance)+" "+(instance.equals("brightness")?Math.round(n)+"%":String.format(Locale.ROOT,"%.1f",n)));
                Range range=parseRange(param,value,instance);
                if(writable&&range!=null&&!Boolean.FALSE.equals(param.opt("random_access"))){
                    if(instance.equals("brightness"))brightness=range;
                    if(Double.isFinite(n)&&!instance.equals("brightness")){
                        double change=instance.equals("open")?Math.max(range.step,10):range.step;
                        for(double next:new double[]{Math.max(range.min,n-change),Math.min(range.max,n+change)})if(Math.abs(next-n)>0.0001)
                            actions.add(new Action(instanceName(instance)+" "+String.format(Locale.ROOT,"%.1f",next),cap,instance,next));
                    }
                    if(instance.equals("open")){actions.add(new Action("Закрыть",cap,instance,range.min));actions.add(new Action("Открыть",cap,instance,range.max));}
                }
            }else if(cap.equals(COLOR)&&writable){
                String model=param.optString("color_model");
                if(model.equals("hsv")||model.equals("rgb"))colorModel=model;
                if(instance.equals(colorModel)&&instance.equals("hsv")&&value instanceof JSONObject){
                    JSONObject c=(JSONObject)value;int h=c.optInt("h",-1),sat=c.optInt("s",-1),v=c.optInt("v",-1);
                    if(validHsv(h,sat,v))hsv=new int[]{h%360,sat,v};
                }else if(instance.equals(colorModel)&&instance.equals("rgb")&&integer(value)&&number(value)>=0&&number(value)<=0xffffff)hsv=rgbToHsv(((Number)value).intValue());
                JSONObject temperature=param.optJSONObject("temperature_k");
                if(temperature!=null){
                    int lo=temperature.optInt("min",2000),hi=temperature.optInt("max",9000);
                    if(lo>0&&hi>=lo&&hi<=100000){minK=lo;maxK=hi;if(instance.equals("temperature_k")&&integer(value)&&number(value)>=lo&&number(value)<=hi)currentK=((Number)value).intValue();}
                }
                JSONObject scene=param.optJSONObject("color_scene");
                if(scene!=null)for(JSONObject item:objects(scene,"scenes")){
                    String sceneId=item.optString("id");
                    if(sceneId.matches("[a-z_]{1,32}"))actions.add(new Action("Сцена: "+sceneId,cap,"scene",sceneId));
                }
            }else if(cap.equals("devices.capabilities.mode")){
                if(instance.isEmpty())instance=param.optString("instance");
                if(Arrays.asList("thermostat","fan_speed","heat").contains(instance)){
                    if(value instanceof String)details.add(instanceName(instance)+": "+value);
                    if(writable)for(JSONObject mode:objects(param,"modes")){String v=mode.optString("value");if(!v.isEmpty()&&!v.equals(value))actions.add(new Action(instanceName(instance)+": "+v,cap,instance,v));}
                }
            }
        }
        for(JSONObject property:objects(dev,"properties")){
            JSONObject state=property.optJSONObject("state"),param=property.optJSONObject("parameters");if(state==null)continue;
            String instance=state.optString("instance");if(Arrays.asList("temperature","humidity","illumination","co2_level","power","motion","open","water_leak","smoke").contains(instance)){
                Object value=state.opt("value");if(value!=null&&value!=JSONObject.NULL)details.add(instanceName(instance)+": "+value+(param==null?"":" "+param.optString("unit","").replace("unit.","")));
            }
        }
        if(readOnly&&details.isEmpty())return null;
        if(type.equals("devices.types.other")&&actions.isEmpty()&&brightness==null&&colorModel.isEmpty()&&minK==0&&details.isEmpty())return null;
        String status=available?String.join(" · ",details):"Недоступно";
        return new Entry(id,name,room,kind,on,homeId,homes.getOrDefault(homeId,""),roomId,type,status,actions,power,brightness,colorModel,hsv,minK,maxK,currentK,members);
    }
    static Set<String> inventoryIdentity(List<Entry> entries){
        Set<String> result=new HashSet<>();
        for(Entry entry:entries){result.add(entry.key());if(!entry.homeId.isEmpty())result.add("household:"+entry.homeId);}
        return result;
    }
    static boolean disjointInventories(Set<String> old,Set<String> next){return !old.isEmpty()&&!next.isEmpty()&&Collections.disjoint(old,next);}
    static boolean supportedType(String type){
        return Arrays.asList("devices.types.light","devices.types.switch","devices.types.socket","devices.types.other","devices.types.thermostat.ac","devices.types.thermostat","devices.types.humidifier","devices.types.fan","devices.types.openable.curtain").contains(type)||type.startsWith("devices.types.sensor")||type.startsWith("devices.types.light.")||type.startsWith("devices.types.switch.")||type.startsWith("devices.types.socket.")||type.startsWith("devices.types.openable.curtain.");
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
        if(!e.accepts(chosen))throw new IOException();
        JSONObject cap=new JSONObject().put("type",chosen.type)
            .put("state",new JSONObject().put("instance",chosen.instance).put("value",chosen.value));
        if(e.kind.equals("group")){
            if(e.members.isEmpty())throw new IOException();
            JSONObject result=request(token,"/v1.0/groups/"+e.id+"/actions",new JSONObject().put("actions",new JSONArray().put(cap)).toString());
            verifyGroupActionResult(result,e.members,chosen.type,chosen.instance);return;
        }
        if(!e.kind.equals("device"))throw new IOException();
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
        verifyGroupActionResult(result,Collections.singleton(deviceId),capabilityType,instance);
    }
    static void verifyGroupActionResult(JSONObject result,Set<String> expected,String capabilityType,String instance)throws IOException{
        if(result==null||!"ok".equals(result.optString("status"))||reportedError(result)||expected.isEmpty())throw new IOException();
        JSONArray devices=result.optJSONArray("devices");
        if(devices==null||devices.length()!=expected.size())throw new IOException();
        Set<String> remaining=new HashSet<>(expected);
        for(int i=0;i<devices.length();i++){
            JSONObject device=devices.optJSONObject(i);
            if(device==null||!remaining.remove(device.optString("id"))||reportedError(device))throw new IOException();
            verifyDeviceResult(device,capabilityType,instance);
        }
        if(!remaining.isEmpty())throw new IOException();
    }
    private static void verifyDeviceResult(JSONObject device,String capabilityType,String instance)throws IOException{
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

