package ru.nekovia.tv;
import java.util.*;
public final class SmartHomeFocusTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        SmartHomeFocus f=new SmartHomeFocus();
        List<String> rooms=Arrays.asList("tool","room-a","room-b");
        check(f.target("house",rooms,"room-a").equals("room-a"));
        check(f.target("house",Collections.singletonList("tool"),null).equals("tool"));
        // After async loading, a default fallback must not become the persisted selection.
        check(f.target("house",rooms,"room-a").equals("room-a"));
        f.remember("house","room-b");f.rememberScroll("house",125);
        check(f.target("house",Arrays.asList("room-b","room-a"),"room-b").equals("room-b"));
        f.remember("room:1","device-x");
        check(f.target("room:1",Arrays.asList("device-y","device-x"),"device-y").equals("device-x"));
        check(f.target("room:1",Collections.singletonList("device-y"),"device-y").equals("device-y"));
        check(f.target("house",rooms,"room-a").equals("room-b")&&f.scroll("house")==125);
        f.clear("house");
        check(f.target("house",rooms,"room-a").equals("room-a")&&f.scroll("house")==0);
        check(f.target("house",Collections.emptyList(),null)==null);
        System.out.println("SmartHomeFocusTest: OK");
    }
}
