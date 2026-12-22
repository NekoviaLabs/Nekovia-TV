package ru.nekovia.tv;

/** Independent of Android so timing, parameters and lifecycle rules are host-testable. */
final class OverlayClockPolicy {
    static final String ENABLED="overlay_clock_enabled", SIZE="overlay_clock_size_compact", LEGACY_SIZE="overlay_clock_size", OPACITY="overlay_clock_opacity", CORNER="overlay_clock_corner";
    static final int DEFAULT_SIZE=16, DEFAULT_OPACITY=70, DEFAULT_CORNER=1;
    static final int[] SIZES={10,12,14,16,18,20,24,28};
    static final int[] OPACITIES={30,50,60,70,80};
    static final String[] CORNERS={"Вверху слева","Вверху справа","Внизу слева","Внизу справа"};
    static int size(int value){return Math.max(10,Math.min(28,value));}
    static final int MARGIN_DP=2;
    static int compactLegacySize(int oldValue){
        int legacy=Math.max(20,Math.min(48,oldValue));
        int wanted=Math.round(legacy*16f/30f),best=SIZES[0];
        for(int candidate:SIZES)if(Math.abs(candidate-wanted)<Math.abs(best-wanted))best=candidate;
        return best;
    }
    static int opacity(int value){return Math.max(30,Math.min(80,value));}
    static int corner(int value){return value>=0&&value<CORNERS.length?value:DEFAULT_CORNER;}
    static long untilNextMinute(long time){return 60_000L-Math.floorMod(time,60_000L);}
    static boolean show(boolean enabled,boolean permitted,boolean launcherHidden,boolean displayInteractive,boolean locked){
        return enabled&&permitted&&launcherHidden&&displayInteractive&&!locked;
    }
    private OverlayClockPolicy(){}
}
