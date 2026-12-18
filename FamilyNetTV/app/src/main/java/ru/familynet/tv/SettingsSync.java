package ru.familynet.tv;

import java.util.*;

/** Keeps the newest explicit TV edit until HA reports that exact state. Main-thread only. */
final class SettingsSync {
    static final class Edit {
        final Object value;
        int attempts;
        long retryAt;
        boolean inFlight;
        Edit(Object value){this.value=value;}
    }
    private final Map<String,Edit> edits=new LinkedHashMap<>();
    void put(String entity,Object value){edits.put(entity,new Edit(value));}
    void clear(){edits.clear();}
    int size(){return edits.size();}
    Set<String> entities(){return new LinkedHashSet<>(edits.keySet());}
    Edit get(String entity){return edits.get(entity);}
    boolean blocked(String entity){return edits.containsKey(entity);}
    boolean confirm(String entity,String state){Edit e=edits.get(entity);if(e==null||e.inFlight||!matches(e.value,state))return false;edits.remove(entity);return true;}
    void resetAttempts(){for(Edit e:edits.values()){e.attempts=0;e.retryAt=0;}}
    static boolean matches(Object wanted,String actual){
        if(wanted instanceof Boolean)return ((Boolean)wanted?"on":"off").equals(actual);
        if(wanted instanceof Number){try{return Double.compare(((Number)wanted).doubleValue(),Double.parseDouble(actual))==0;}catch(Exception ex){return false;}}
        return wanted!=null&&wanted.toString().equals(actual);
    }
}
