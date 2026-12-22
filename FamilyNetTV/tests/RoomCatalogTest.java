package ru.nekovia.tv;
import org.json.*;
import java.util.*;
public final class RoomCatalogTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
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
        System.out.println("RoomCatalog and Yandex capability fixtures passed");
    }
}
