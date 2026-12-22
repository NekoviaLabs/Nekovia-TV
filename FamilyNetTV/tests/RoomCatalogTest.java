package ru.nekovia.tv;
import org.json.*;
import java.util.*;
public final class RoomCatalogTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    private static void invalidAction(JSONObject response) throws Exception {
        try{YandexHome.verifyActionResult(response,"lamp","devices.capabilities.on_off","on");throw new AssertionError();}
        catch(java.io.IOException expected){}
    }
    public static void main(String[] args) throws Exception {
        RoomCatalog r=RoomCatalog.parse(new JSONArray("[{\"id\":\"kitchen\",\"name\":\"Кухня\",\"entities\":[\"switch.a\",\"sensor.t\"]},{\"id\":\"living\",\"name\":\"Кухня\",\"entities\":[\"climate.b\"]}]"));
        check(r.rooms.size()==2);
        RoomCatalog actual=RoomCatalog.fromRegistries(new JSONArray("[{area_id:'a',name:'A'},{area_id:'b',name:'B'}]"),new JSONArray("[{id:'d',area_id:'a'}]"),new JSONArray("[{entity_id:'switch.a',device_id:'d',area_id:null},{entity_id:'switch.b',device_id:'d',area_id:'b',entity_category:'diagnostic'}]"));
        check(actual.assignments.get("switch.a").equals("a")&&actual.assignments.get("switch.b").equals("b")&&actual.hidden.contains("switch.b"));
        check(!RoomCatalog.supported("cover.garage",new JSONObject().put("device_class","garage")));check(r.assignments.get("switch.a").equals("kitchen"));check(!r.assignments.containsKey("sensor.none"));
        check(RoomCatalog.supported("switch.a",new JSONObject()));
        check(RoomCatalog.supported("sensor.t",new JSONObject().put("device_class","temperature")));
        check(!RoomCatalog.supported("sensor.battery",new JSONObject().put("device_class","battery")));
        check(!RoomCatalog.supported("switch.a",new JSONObject().put("entity_category","diagnostic")));
        List<YandexHome.Entry> entries=YandexHome.parse(new JSONObject("{\"households\":[{\"id\":\"h1\",\"name\":\"Home\"}],\"rooms\":[{\"id\":\"r1\",\"name\":\"Room\",\"household_id\":\"h1\"}],\"devices\":[{\"id\":\"ac\",\"name\":\"AC\",\"type\":\"devices.types.thermostat.ac\",\"household_id\":\"h1\",\"room\":\"r1\",\"capabilities\":[{\"type\":\"devices.capabilities.on_off\",\"state\":{\"instance\":\"on\",\"value\":true}},{\"type\":\"devices.capabilities.range\",\"parameters\":{\"range\":{\"min\":16,\"max\":30,\"precision\":1}},\"state\":{\"instance\":\"temperature\",\"value\":22}}]},{\"id\":\"sensor\",\"name\":\"Temperature\",\"type\":\"devices.types.sensor\",\"household_id\":\"h1\",\"properties\":[{\"state\":{\"instance\":\"temperature\",\"value\":23}}]}]}"));
        check(entries.size()==2);YandexHome.Entry ac=entries.stream().filter(e->e.id.equals("ac")).findFirst().get();YandexHome.Entry sensor=entries.stream().filter(e->e.id.equals("sensor")).findFirst().get();
        check(ac.actions.size()==3&&ac.homeId.equals("h1")&&ac.roomId.equals("r1"));check(sensor.room.equals("Без комнаты")&&sensor.actions.isEmpty()&&sensor.details.contains("23"));
        JSONObject response=new JSONObject("{status:'ok',devices:[{id:'lamp',capabilities:[{type:'devices.capabilities.on_off',state:{instance:'on',action_result:{status:'DONE'}}}]}]}");
        YandexHome.verifyActionResult(response,"lamp","devices.capabilities.on_off","on");
        invalidAction(new JSONObject(response.toString().replace("lamp","other")));
        invalidAction(new JSONObject(response.toString().replace("on_off","range")));
        invalidAction(new JSONObject(response.toString().replace("\"instance\":\"on\"","\"instance\":\"brightness\"")));
        invalidAction(new JSONObject(response.toString().replace("DONE","ERROR")));
        JSONObject duplicateDevice=new JSONObject(response.toString());duplicateDevice.getJSONArray("devices").put(response.getJSONArray("devices").getJSONObject(0));
        invalidAction(duplicateDevice);
        JSONObject duplicateCapability=new JSONObject(response.toString());duplicateCapability.getJSONArray("devices").getJSONObject(0).getJSONArray("capabilities").put(response.getJSONArray("devices").getJSONObject(0).getJSONArray("capabilities").getJSONObject(0));
        invalidAction(duplicateCapability);
        JSONObject reportedError=new JSONObject(response.toString());reportedError.getJSONArray("devices").getJSONObject(0).put("error_code","DEVICE_UNREACHABLE");invalidAction(reportedError);
        JSONObject deviceActionError=new JSONObject(response.toString());deviceActionError.getJSONArray("devices").getJSONObject(0).put("action_result",new JSONObject().put("status","ERROR"));invalidAction(deviceActionError);
        JSONObject capabilityError=new JSONObject(response.toString());capabilityError.getJSONArray("devices").getJSONObject(0).getJSONArray("capabilities").getJSONObject(0).getJSONObject("state").getJSONObject("action_result").put("error_code","DEVICE_UNREACHABLE");invalidAction(capabilityError);
        invalidAction(new JSONObject("{status:'ok',devices:[]}"));
        check(!YandexHome.disjointInventories(Collections.emptySet(),YandexHome.inventoryIdentity(entries)));
        check(!YandexHome.disjointInventories(Collections.singleton("household:h1"),YandexHome.inventoryIdentity(entries)));
        check(YandexHome.disjointInventories(Collections.singleton("household:other"),YandexHome.inventoryIdentity(entries)));
        check(ac.powerAction()!=null&&Boolean.FALSE.equals(ac.powerAction().value));
        List<YandexHome.Entry> lights=YandexHome.parse(new JSONObject("{devices:["
            +"{id:'toggle',name:'Toggle',type:'devices.types.switch.relay',capabilities:[{type:'devices.capabilities.on_off',retrievable:false,parameters:{split:false}}]},"
            +"{id:'split',name:'Split',type:'devices.types.socket.usb',capabilities:[{type:'devices.capabilities.on_off',retrievable:false,parameters:{split:true}}]},"
            +"{id:'unknown',name:'Unknown',type:'devices.types.other',capabilities:[{type:'devices.capabilities.on_off',state:null}]},"
            +"{id:'hsv',name:'HSV',type:'devices.types.light',capabilities:[{type:'devices.capabilities.on_off',state:{instance:'on',value:false}},"
            +"{type:'devices.capabilities.range',parameters:{instance:'brightness',range:{min:5,max:100,precision:5}},state:null},"
            +"{type:'devices.capabilities.color_setting',parameters:{color_model:'hsv',temperature_k:{min:2700,max:6500}},state:{instance:'hsv',value:{h:123,s:45,v:67}}}]},"
            +"{id:'rgb',name:'RGB',type:'devices.types.light',capabilities:[{type:'devices.capabilities.color_setting',parameters:{color_model:'rgb'},state:{instance:'rgb',value:65280}}]},"
            +"{id:'relative',name:'Relative',type:'devices.types.light',capabilities:[{type:'devices.capabilities.range',parameters:{instance:'brightness',random_access:false}}]},"
            +"{id:'offline',name:'Offline',state:'offline',type:'devices.types.light',capabilities:[{type:'devices.capabilities.on_off',state:{instance:'on',value:true}},{type:'devices.capabilities.color_setting',parameters:{color_model:'rgb'}}]},"
            +"{id:'unsupported',name:'Unsupported',type:'devices.types.other',capabilities:[{type:'devices.capabilities.video_stream'}]}],"
            +"groups:[{id:'lamps',name:'Lamps',type:'devices.types.light',devices:['hsv','rgb'],capabilities:[{type:'devices.capabilities.on_off',state:null},{type:'devices.capabilities.color_setting',parameters:{color_model:'hsv'}}]}]}"));
        Map<String,YandexHome.Entry> byId=new HashMap<>();for(YandexHome.Entry entry:lights)byId.put(entry.id,entry);
        check(!byId.containsKey("unsupported"));
        YandexHome.Entry toggle=byId.get("toggle"),split=byId.get("split"),unknown=byId.get("unknown"),hsv=byId.get("hsv"),rgb=byId.get("rgb");
        check(toggle.on==null&&toggle.powerAction()!=null&&Boolean.TRUE.equals(toggle.powerAction().value));
        check(split.on==null&&split.powerAction()==null&&split.actions.size()==2);
        check(unknown.on==null&&unknown.powerAction()==null&&unknown.actions.size()==2);
        check(hsv.powerAction()!=null&&Boolean.TRUE.equals(hsv.powerAction().value));
        check(hsv.brightness!=null&&hsv.brightness.min==5&&hsv.brightness.max==100&&hsv.brightness.step==5&&Double.isNaN(hsv.brightness.current));
        check(((Number)hsv.brightnessAction(37).value).doubleValue()==35&&hsv.accepts(hsv.brightnessAction(37)));
        check(hsv.brightnessAction(1)==null&&!hsv.accepts(new YandexHome.Action("Invalid","devices.capabilities.range","brightness",37)));
        check(hsv.colorModel.equals("hsv")&&hsv.colorH==123&&hsv.colorS==45&&hsv.colorV==67);
        check(hsv.minKelvin==2700&&hsv.maxKelvin==6500&&hsv.currentKelvin==0);
        YandexHome.Action color=hsv.colorAction(270,95,88);
        check(hsv.accepts(color)&&((JSONObject)color.value).getInt("h")==270&&((JSONObject)color.value).getInt("v")==88);
        check(hsv.colorAction(-1,95,88)==null&&hsv.colorAction(10,101,88)==null);
        check(hsv.temperatureAction(2000)==null&&hsv.accepts(hsv.temperatureAction(4500)));
        check(rgb.colorModel.equals("rgb")&&rgb.colorH==120&&rgb.colorS==100&&rgb.colorV==100);
        check(rgb.accepts(rgb.colorAction(0,100,100))&&((Number)rgb.colorAction(0,100,100).value).intValue()==0xff0000);
        check(!rgb.accepts(hsv.temperatureAction(4500))&&!rgb.accepts(color));
        check(byId.get("relative").brightness==null);
        check(byId.get("offline").actions.isEmpty()&&byId.get("offline").colorModel.isEmpty()&&byId.get("offline").powerAction()==null);
        YandexHome.Entry group=byId.get("lamps");
        check(group.key().equals("group:lamps")&&group.members.equals(new HashSet<>(Arrays.asList("hsv","rgb")))&&group.powerAction()==null&&group.actions.size()==2);
        JSONObject groupResponse=new JSONObject("{status:'ok',devices:[{id:'hsv',capabilities:[{type:'devices.capabilities.on_off',state:{instance:'on',action_result:{status:'DONE'}}}]},{id:'rgb',capabilities:[{type:'devices.capabilities.on_off',state:{instance:'on',action_result:{status:'DONE'}}}]}]}");
        YandexHome.verifyGroupActionResult(groupResponse,group.members,"devices.capabilities.on_off","on");
        for(String bad:new String[]{groupResponse.toString().replace("rgb","hsv"),groupResponse.toString().replace("DONE","ERROR"),response.toString()}){
            try{YandexHome.verifyGroupActionResult(new JSONObject(bad),group.members,"devices.capabilities.on_off","on");throw new AssertionError();}
            catch(java.io.IOException expected){}
        }
        System.out.println("RoomCatalog and Yandex capability fixtures passed");
    }
}

