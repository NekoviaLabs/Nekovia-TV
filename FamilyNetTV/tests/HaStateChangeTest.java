package ru.nekovia.tv;
import org.json.JSONObject;
final class HaStateChangeTest {
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        JSONObject a = new JSONObject("{\"state\":\"on\",\"last_updated\":\"old\",\"attributes\":{\"name\":\"Light\",\"rgb\":[1,2,3],\"nested\":{\"x\":1}}}");
        JSONObject b = new JSONObject("{\"last_updated\":\"new\",\"state\":\"on\",\"attributes\":{\"nested\":{\"x\":1},\"rgb\":[1,2,3],\"name\":\"Light\"}}");
        check(!HaStateChange.visibleChanged(a,b));
        b.getJSONObject("attributes").getJSONArray("rgb").put(0,4); check(HaStateChange.visibleChanged(a,b));
        check(HaStateChange.visibleChanged(null,b)); check(HaStateChange.visibleChanged(a,null));
        check(!HaStateChange.visibleChanged(null,null));
        check(HaStateChange.visibleChanged(a,new JSONObject(a.toString()).put("state","off")));
        System.out.println("HaStateChangeTest OK");
    }
}
