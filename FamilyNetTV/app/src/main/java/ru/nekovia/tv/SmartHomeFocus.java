package ru.nekovia.tv;

import java.util.*;

/** In-memory focus/scroll for the smart-home subtree; stable keys survive view reconstruction. */
final class SmartHomeFocus {
    private final Map<String,String> focus=new HashMap<>();
    private final Map<String,Integer> scroll=new HashMap<>();
    void remember(String page,String tag){focus.put(page,tag);}
    String selection(String page){return focus.get(page);}
    void rememberScroll(String page,int y){scroll.put(page,Math.max(0,y));}
    int scroll(String page){return scroll.getOrDefault(page,0);}
    void clear(String page){focus.remove(page);scroll.remove(page);}
    String target(String page,Collection<String> available,String preferred){
        String saved=focus.get(page);
        if(saved!=null&&available.contains(saved))return saved;
        if(preferred!=null&&available.contains(preferred))return preferred;
        return available.isEmpty()?null:available.iterator().next();
    }
}
