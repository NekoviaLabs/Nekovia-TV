package ru.nekovia.tv;
import org.json.JSONObject;

/** Legacy records didn't bind their secrets to an origin. Never send them to a guessed endpoint. */
final class HaCredentials {
    static final String ENTRY="ha_credentials_v2";
    final String origin,refresh,client,manual;
    HaCredentials(String origin,String refresh,String client,String manual)throws Exception{
        this.origin=HaOrigin.normalize(origin);this.refresh=refresh;this.client=client;this.manual=manual;
        if(!refresh.isEmpty()==!manual.isEmpty()||(!refresh.isEmpty()&&client.isEmpty()))throw new IllegalArgumentException("Invalid credential");
    }
    static HaCredentials read(String sealedJson,String selectedOrigin){
        try{
            JSONObject data=new JSONObject(sealedJson);
            if(data.optInt("version")!=2)return null;
            HaCredentials c=new HaCredentials(data.getString("origin"),data.optString("refresh"),data.optString("client"),data.optString("manual"));
            return c.origin.equals(HaOrigin.normalize(selectedOrigin))?c:null;
        }catch(Exception e){return null;}
    }
    String json()throws Exception{return new JSONObject().put("version",2).put("origin",origin).put("refresh",refresh).put("client",client).put("manual",manual).toString();}
}
