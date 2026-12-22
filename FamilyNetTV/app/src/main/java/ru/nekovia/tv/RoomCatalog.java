package ru.nekovia.tv;
import org.json.*;
import java.util.*;

final class RoomCatalog {
    final Map<String,String> rooms=new LinkedHashMap<>(),assignments=new LinkedHashMap<>();
    final Set<String> hidden=new HashSet<>();
    static String value(JSONObject obj,String key){return obj.isNull(key)?"":obj.optString(key,"");}
    static RoomCatalog fromRegistries(JSONArray areas,JSONArray devices,JSONArray entities){
        RoomCatalog catalog=new RoomCatalog();Map<String,String> deviceAreas=new HashMap<>();
        for(int i=0;i<areas.length();i++){JSONObject a=areas.optJSONObject(i);if(a==null)continue;String id=value(a,"area_id"),name=value(a,"name");if(!id.isEmpty()&&!name.isEmpty())catalog.rooms.put(id,name);}
        for(int i=0;i<devices.length();i++){JSONObject d=devices.optJSONObject(i);if(d!=null)deviceAreas.put(d.optString("id",""),value(d,"area_id"));}
        for(int i=0;i<entities.length();i++){JSONObject e=entities.optJSONObject(i);if(e==null)continue;String id=e.optString("entity_id",""),area=value(e,"area_id"),category=e.optString("entity_category","");
            if(id.isEmpty())continue;
            if(category.equals("diagnostic")||category.equals("config")||!e.isNull("hidden_by")||!e.isNull("disabled_by"))catalog.hidden.add(id);
            if(area.isEmpty())area=deviceAreas.getOrDefault(value(e,"device_id"),"");
            if(catalog.rooms.containsKey(area))catalog.assignments.put(id,area);
        }
        return catalog;
    }
    static RoomCatalog parse(JSONArray rows) {
        RoomCatalog r=new RoomCatalog();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String id=row.optString("id"),name=row.optString("name");if(id.isEmpty()||name.isEmpty())continue;
            r.rooms.put(id,name);
            JSONArray entities=row.optJSONArray("entities");if(entities!=null)for(int j=0;j<entities.length();j++){
                String e=entities.optString(j);if(e.matches("[a-z_]+\\.[a-z0-9_]+"))r.assignments.put(e,id);
            }
        }
        return r;
    }
    static boolean supported(String id,JSONObject attributes) {
        String kind=id.split("\\.",2)[0],cls=attributes.optString("device_class");
        if("diagnostic".equals(attributes.optString("entity_category"))||"config".equals(attributes.optString("entity_category")))return false;
        if(kind.equals("cover"))return !Arrays.asList("door","garage","gate").contains(cls);
        if(Arrays.asList("light","switch","climate","fan","humidifier").contains(kind))return true;
        if(kind.equals("sensor"))return Arrays.asList("temperature","humidity","illuminance","carbon_dioxide","pm25","pm10","voc","aqi","power","energy").contains(cls);
        if(kind.equals("binary_sensor"))return Arrays.asList("door","window","motion","occupancy","presence","moisture","smoke","gas","carbon_monoxide").contains(cls);
        return false;
    }
}
