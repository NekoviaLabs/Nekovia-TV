package ru.nekovia.tv;

import android.os.Handler;
import android.os.Looper;
import org.json.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLParameters;

final class HaClient {
    interface Listener {
        void onConnection(String status, boolean online);
        void onStates(Set<String> ids);
        void onCommand(boolean ok, String message);
    }
    interface Result {void done(boolean ok,String message);}
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService http=Executors.newSingleThreadExecutor();
    private final Listener listener;
    final Map<String,JSONObject> states=new LinkedHashMap<>();
    final Set<String> hiddenEntities=new HashSet<>();
    private int registryId=-1,areaRegistryId=-1,deviceRegistryId=-1;
    private JSONArray registryRows,areaRows,deviceRows;
    private RoomsResult roomRequest;
    private final AtomicInteger nextId=new AtomicInteger(1);
    private final Map<Integer,Result> pending=new HashMap<>();
    private final Set<String> changed=new HashSet<>(), duringSnapshot=new HashSet<>();
    private WebSocketClient socket;
    private String base="",token="";
    private boolean connecting;
    private boolean foreground,online,badAuth,queued,wsAuth,wsReady,subscribed,restBusy,restReady;
    private int retry=2, allId=-1, subId=-1, generation;
    int catalogRevision;
    private final Runnable reconnect=()->connect(), poll=()->pollRest(), refresh=()->requestSnapshot();
    private final Runnable deliver;
    HaClient(Listener listener){this.listener=listener;deliver=()->{queued=false;Set<String> copy=new HashSet<>(changed);changed.clear();this.listener.onStates(copy);};}
    static URI endpoint(String base)throws Exception{
        URI u=URI.create(HaOrigin.normalize(base));
        return new URI("https".equals(u.getScheme())?"wss":"ws",null,u.getHost(),u.getPort(),"/api/websocket",null,null);
    }
    boolean isOnline(){return online;}
    void configure(String base,String token){boolean different=!this.base.equals(base)||!this.token.equals(token);this.base=base;this.token=token;if(different){catalogRevision++;badAuth=false;retry=2;reset();states.clear();hiddenEntities.clear();if(foreground)connect();}}
    void resume(){foreground=true;if(!badAuth)connect();else listener.onConnection("Токен отклонён",false);}
    void pause(){foreground=false;reset();}
    void destroy(){pause();http.shutdownNow();}
    void reconnectNow(){badAuth=false;retry=2;reset();if(foreground)connect();}
    void refreshStates(){if(wsReady||wsAuth){ui.removeCallbacks(refresh);ui.post(refresh);}else if(foreground&&!badAuth){ui.removeCallbacks(poll);ui.post(poll);if(socket==null)connect();}}
    private void reset(){generation++;connecting=false;ui.removeCallbacks(reconnect);ui.removeCallbacks(poll);ui.removeCallbacks(refresh);ui.removeCallbacks(deliver);queued=false;changed.clear();restBusy=false;restReady=false;online=false;closeWs();listener.onConnection("Нет соединения",false);}
    private void closeWs(){WebSocketClient old=socket;socket=null;wsAuth=false;wsReady=false;subscribed=false;finishRegistry(false);allId=-1;subId=-1;duringSnapshot.clear();List<Result> callbacks=new ArrayList<>(pending.values());pending.clear();if(old!=null)old.close();for(Result cb:callbacks)cb.done(false,"Соединение прервано; результат неизвестен");}
    private void connect(){
        if(!foreground||badAuth||socket!=null||connecting)return;
        if(token.isEmpty()){listener.onConnection("Настройте токен HAOS",false);return;}
        connecting=true;final int g=generation;String b=base;
        http.execute(()->{
            URI uri=null;try{uri=HaOrigin.websocket(b);}catch(Exception ignored){}
            final URI endpoint=uri;
            ui.post(()->{if(g!=generation)return;connecting=false;if(!foreground||badAuth||socket!=null)return;
                if(endpoint==null){lost();return;}connectValidated(endpoint);
            });
        });
    }
    private void connectValidated(URI uri){
        try{if(!restReady)listener.onConnection("Подключение…",false);
            WebSocketClient ws=new WebSocketClient(uri){
                @Override public void onOpen(ServerHandshake handshake){}
                @Override protected void onSetSSLParameters(SSLParameters p){super.onSetSSLParameters(p);p.setEndpointIdentificationAlgorithm("HTTPS");}
                @Override public void onMessage(String message){
                    if(message.length()>16*1024*1024){ui.post(()->{if(socket==this)lost();});return;}
                    try{JSONObject parsed=new JSONObject(message);ui.post(()->{if(socket==this)handle(parsed);});}catch(JSONException malformed){/* ignore malformed frame */}
                }
                @Override public void onClose(int code,String reason,boolean remote){ui.post(()->{if(socket==this)lost();});}
                @Override public void onError(Exception e){ui.post(()->{if(socket==this&&!isOpen())lost();});}
            };socket=ws;ws.setConnectionLostTimeout(30);ws.connect();
            ui.postDelayed(()->{if(socket==ws&&!wsReady)lost();},10000L);
        }catch(Exception e){lost();}
    }

    private void lost(){closeWs();online=restReady;if(!restReady)listener.onConnection("WebSocket недоступен · проверка HTTP",false);if(foreground&&!badAuth){ui.removeCallbacks(poll);ui.post(poll);ui.removeCallbacks(reconnect);ui.postDelayed(reconnect,retry*1000L);retry=Math.min(60,retry*2);}}
    private void authFailed(){badAuth=true;reset();listener.onConnection("Токен отклонён",false);}
    private boolean send(JSONObject o){WebSocketClient s=socket;if(s==null||!s.isOpen())return false;try{s.send(o.toString());return true;}catch(Exception e){return false;}}
    private JSONObject command(String type,int id)throws JSONException{return new JSONObject().put("id",id).put("type",type);}
    private void requestSnapshot(){
        if(!wsAuth||allId!=-1)return;
        try{int id=nextId.getAndIncrement();allId=id;duringSnapshot.clear();if(!send(command("get_states",id))){lost();return;}ui.postDelayed(()->{if(allId==id)lost();},8000L);}catch(Exception e){lost();}
    }
    private void updateSnapshot(JSONArray arr,Set<String> preserve){Set<String> seen=new HashSet<>();for(int i=0;i<arr.length();i++){JSONObject st=arr.optJSONObject(i);if(st==null)continue;String eid=st.optString("entity_id");if(eid.isEmpty())continue;seen.add(eid);if(!preserve.contains(eid)){states.put(eid,st);changed.add(eid);}}for(String eid:new HashSet<>(states.keySet()))if(!seen.contains(eid)&&!preserve.contains(eid)){states.remove(eid);changed.add(eid);}queue();}
    private void markWsReady(){if(wsReady||!subscribed||allId!=-1)return;wsReady=true;restReady=false;online=true;retry=2;ui.removeCallbacks(poll);listener.onConnection("HAOS · WebSocket",true);queue();}
    private void handle(JSONObject m){
        try{String type=m.optString("type");
            if(type.equals("auth_required")){send(new JSONObject().put("type","auth").put("access_token",token));}
            else if(type.equals("auth_invalid")){authFailed();}
            else if(type.equals("auth_ok")){wsAuth=true;subId=nextId.getAndIncrement();if(!send(command("subscribe_events",subId).put("event_type","state_changed"))){lost();return;}requestSnapshot();}
            else if(type.equals("result")){int id=m.optInt("id");boolean ok=m.optBoolean("success");
                if(id==allId){allId=-1;JSONArray arr=m.optJSONArray("result");if(!ok||arr==null){lost();return;}updateSnapshot(arr,duringSnapshot);duringSnapshot.clear();markWsReady();}
                else if(id==registryId||id==areaRegistryId||id==deviceRegistryId){
                    JSONArray rows=m.optJSONArray("result");if(!ok||rows==null){finishRegistry(false,true);}
                    else{if(id==registryId){registryRows=rows;registryId=-1;}else if(id==areaRegistryId){areaRows=rows;areaRegistryId=-1;}else{deviceRows=rows;deviceRegistryId=-1;}if(registryRows!=null&&areaRows!=null&&deviceRows!=null)finishRegistry(true);}
                }
                else if(id==subId){if(!ok){lost();return;}subscribed=true;markWsReady();}
                else{Result cb=pending.remove(id);if(cb!=null)cb.done(ok,ok?"Команда принята":"HAOS отклонил команду");}}
            else if(type.equals("event")&&m.optInt("id")==subId){JSONObject event=m.optJSONObject("event"),data=event==null?null:event.optJSONObject("data");if(data!=null){String eid=data.optString("entity_id");if(eid.isEmpty())return;JSONObject state=data.optJSONObject("new_state");if(allId!=-1)duringSnapshot.add(eid);JSONObject previous=state==null?states.remove(eid):states.put(eid,state);if(HaStateChange.visibleChanged(previous,state)){changed.add(eid);queue();}}}
        }catch(Exception ignored){}
    }
    private void queue(){if(!queued){queued=true;ui.postDelayed(deliver,150);}}
    private static final class HttpResult{final int code;final String body;HttpResult(int c,String b){code=c;body=b;}}
    private static HttpResult request(String base,String token,String path,JSONObject body)throws Exception{
        String url=HaOrigin.wire(base)+path;HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);
        c.setConnectTimeout(5000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
        ScheduledFuture<?> deadline=RemoteHttp.limit(c,18000);
        try{if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(data.length);try(OutputStream out=c.getOutputStream()){out.write(data);}}
            int code=c.getResponseCode();if(code<200||code>=300)return new HttpResult(code,"");try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>16*1024*1024)throw new IOException("Response too large");out.write(b,0,n);}return new HttpResult(code,out.toString("UTF-8"));}
        }finally{deadline.cancel(false);c.disconnect();}
    }
    private void pollRest(){
        if(!foreground||badAuth||wsReady||restBusy||token.isEmpty())return;
        restBusy=true;final int g=generation;final String b=base,t=token;
        http.execute(()->{HttpResult result=null;JSONArray arr=null;try{result=request(b,t,"/api/states",null);if(result.code==200)arr=new JSONArray(result.body);}catch(Exception ignored){}final int code=result==null?0:result.code;final JSONArray statesResult=arr;ui.post(()->{
            if(g!=generation)return;restBusy=false;if(!foreground||wsReady)return;if(code==401){authFailed();return;}if(code==403){restReady=false;online=false;listener.onConnection("HAOS: недостаточно прав",false);ui.removeCallbacks(poll);ui.postDelayed(poll,60000L);return;}if(statesResult!=null){boolean becameReady=!restReady;restReady=true;online=true;updateSnapshot(statesResult,Collections.emptySet());if(becameReady)listener.onConnection("HAOS · HTTP (резерв)",true);}else{restReady=false;online=false;listener.onConnection(code==0?"HAOS недоступен":"HAOS HTTP "+code,false);}ui.removeCallbacks(poll);ui.postDelayed(poll,restReady?15000L:30000L);
        });});
    }
    void service(String domain,String service,String entity,JSONObject data){service(domain,service,entity,data,(ok,m)->listener.onCommand(ok,m));}
    void service(String domain,String service,String entity,JSONObject data,Result cb){
        if(!online){cb.done(false,"HAOS недоступен");return;}
        try{if(wsReady){int id=nextId.getAndIncrement();JSONObject o=command("call_service",id).put("domain",domain).put("service",service).put("service_data",data==null?new JSONObject():data);if(entity!=null&&!entity.isEmpty())o.put("target",new JSONObject().put("entity_id",entity));pending.put(id,cb);if(!send(o)){pending.remove(id);cb.done(false,"Не удалось отправить команду");lost();return;}ui.postDelayed(()->{Result c=pending.remove(id);if(c!=null)c.done(false,"Нет подтверждения HAOS");},12000L);}
            else if(restReady){JSONObject payload=data==null?new JSONObject():new JSONObject(data.toString());if(entity!=null&&!entity.isEmpty())payload.put("entity_id",entity);final int g=generation;String b=base,t=token;http.execute(()->{int code=0;try{code=request(b,t,"/api/services/"+domain+"/"+service,payload).code;}catch(Exception ignored){}final int response=code;ui.post(()->{if(g!=generation){cb.done(false,"Соединение изменилось");return;}boolean ok=response>=200&&response<300;cb.done(ok,ok?"Команда принята":"HTTP: "+(response==0?"нет ответа":response));if(response==401)authFailed();else if(ok)refreshStates();});});}
            else cb.done(false,"HAOS недоступен");
        }catch(Exception e){cb.done(false,"Не удалось сформировать команду");}
    }
    interface RoomsResult {void done(Map<String,String> rooms,Map<String,String> assignments);}
    // Prefer registries on WebSocket; HTTP template fallback may require administrator access.
    // Called on demand, never for every state_changed event. Do not write anything to HA.
    private void finishRegistry(boolean success){finishRegistry(success,false);}
    private void finishRegistry(boolean success,boolean fallback){
        RoomsResult cb=roomRequest;roomRequest=null;registryId=areaRegistryId=deviceRegistryId=-1;
        RoomCatalog catalog=success?RoomCatalog.fromRegistries(areaRows,deviceRows,registryRows):null;
        registryRows=areaRows=deviceRows=null;
        if(catalog!=null){hiddenEntities.clear();hiddenEntities.addAll(catalog.hidden);}
        if(cb!=null){if(catalog==null&&fallback&&online)fetchRoomsRest(cb);else cb.done(catalog==null?null:catalog.rooms,catalog==null?null:catalog.assignments);}
    }
    void fetchRooms(RoomsResult cb){
        if(wsReady){
            if(roomRequest!=null)return;
            roomRequest=cb;
            try{
                registryId=nextId.getAndIncrement();areaRegistryId=nextId.getAndIncrement();deviceRegistryId=nextId.getAndIncrement();
                if(!send(command("config/entity_registry/list",registryId))||!send(command("config/area_registry/list",areaRegistryId))||!send(command("config/device_registry/list",deviceRegistryId))){finishRegistry(false);return;}
                ui.postDelayed(()->{if(roomRequest==cb)finishRegistry(false,true);},8000L);return;
            }catch(Exception e){finishRegistry(false);return;}
        }
        if(!online||token.isEmpty())return;
        fetchRoomsRest(cb);
    }
    String roomsIssue="";
    private void fetchRoomsRest(RoomsResult cb){
        final int g=generation;final String b=base,t=token;
        roomsIssue="";
        http.execute(()->{
            Map<String,String> rooms=null,assignments=null;int code=0;
            try{
                String template="{% set ns = namespace(rows=[]) %}{% for a in areas() %}{% set ns.rows = ns.rows + [{'id':a,'name':area_name(a),'entities':area_entities(a)}] %}{% endfor %}{{ ns.rows | to_json }}";
                HttpResult r=request(b,t,"/api/template",new JSONObject().put("template",template));
                code=r.code;if(r.code==200){RoomCatalog catalog=RoomCatalog.parse(new JSONArray(r.body));rooms=catalog.rooms;assignments=catalog.assignments;}
            }catch(Exception ignored){}
            final Map<String,String> names=rooms,ids=assignments;final int response=code;
            ui.post(()->{if(g==generation){roomsIssue=response==403?"HAOS: список комнат недоступен (HTTP 403). Проверьте разрешения своей учётной записи или повторите обновление.":"";cb.done(names,ids);if(response==401)authFailed();}else cb.done(null,null);});
        });
    }
    JSONObject state(String entity){return states.get(entity);}
    String value(String entity){JSONObject s=state(entity);return s==null?"":s.optString("state");}
    JSONObject attrs(String entity){JSONObject s=state(entity);JSONObject a=s==null?null:s.optJSONObject("attributes");return a==null?new JSONObject():a;}
    String name(String entity){return attrs(entity).optString("friendly_name",entity);}
}
