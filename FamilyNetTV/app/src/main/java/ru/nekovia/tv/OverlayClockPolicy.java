package ru.nekovia.tv;

/** Independent of Android so timing, parameters and lifecycle rules are host-testable. */
final class OverlayClockPolicy {
    static final String ENABLED="overlay_clock_enabled", SIZE="overlay_clock_size", OPACITY="overlay_clock_opacity", CORNER="overlay_clock_corner";
    static final int DEFAULT_SIZE=30, DEFAULT_OPACITY=70, DEFAULT_CORNER=1;
    static final int[] SIZES={20,24,30,36,42,48};
    static final int[] OPACITIES={30,50,60,70,80};
    static final String[] CORNERS={"Вверху слева","Вверху справа","Внизу слева","Внизу справа"};
    static int size(int value){return Math.max(20,Math.min(48,value));}
    static int opacity(int value){return Math.max(30,Math.min(80,value));}
    static int corner(int value){return value>=0&&value<CORNERS.length?value:DEFAULT_CORNER;}
    static long untilNextMinute(long time){return 60_000L-Math.floorMod(time,60_000L);}
    static boolean show(boolean enabled,boolean permitted,boolean launcherHidden,boolean displayInteractive,boolean locked){
        return enabled&&permitted&&launcherHidden&&displayInteractive&&!locked;
    }
    private OverlayClockPolicy(){}
}
