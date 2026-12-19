package ru.familynet.tv;

/** Vertical D-pad movement is clamped to the visible settings pane. */
final class SettingsFocus {
    private SettingsFocus(){}
    static int next(int current,int step,int count){
        if(count<=0)return -1;
        if(current<0||current>=count)return Math.max(0,Math.min(count-1,current));
        if(step==0)return current;
        return Math.max(0,Math.min(count-1,current+(step<0?-1:1)));
    }
}
