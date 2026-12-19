package ru.familynet.tv;
public final class SettingsFocusTest {
    private static void eq(int want,int got){if(want!=got)throw new AssertionError(want+" != "+got);}
    public static void main(String[] args){
        eq(-1,SettingsFocus.next(0,1,0));
        eq(0,SettingsFocus.next(0,-1,1));
        eq(0,SettingsFocus.next(0,1,1));
        for(int size=2;size<=20;size++){
            eq(0,SettingsFocus.next(0,-1,size));
            eq(size-1,SettingsFocus.next(size-1,1,size));
            for(int i=0;i<size-1;i++)eq(i+1,SettingsFocus.next(i,1,size));
            for(int i=1;i<size;i++)eq(i-1,SettingsFocus.next(i,-1,size));
        }
    }
}
