package ru.nekovia.tv;
import java.util.*;
public final class LauncherTimingTest {
    private static void is(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        is(LauncherTiming.untilMinute(120001)==59999);
        is(LauncherTiming.untilMinute(120000)==60000);
        is(LauncherTiming.idleNext(1000,2000,2,5,15,false,false,false)==121000);
        is(LauncherTiming.idleNext(1000,121000,2,5,15,true,false,false)==241000);
        is(LauncherTiming.idleNext(1000,241000,2,5,15,true,false,false)==301000);
        is(LauncherTiming.idleNext(1000,301000,2,5,15,true,true,false)==361000);
        is(LauncherTiming.intersects(Collections.singleton("a"),Arrays.asList("a","b")));
        is(!LauncherTiming.intersects(Collections.singleton("c"),Arrays.asList("a","b")));
        is(LauncherTiming.intersects(null,Collections.emptyList()));
        is(LauncherTiming.sampleSize(3840,2160,3840,2160)==1);
        is(LauncherTiming.sampleSize(3840,2160,1920,1080)==2);
        is(LauncherTiming.sampleSize(7680,4320,3840,2160)==2);
        is(LauncherTiming.sampleSize(7600,4000,1280,720)>=4);
        is(LauncherTiming.sampleSize(800,4320,1920,1080)>=2);
        is(LauncherTiming.sampleSize(1599,900,3840,2160)==1);
        System.out.println("LauncherTimingTest: OK");
    }
}
