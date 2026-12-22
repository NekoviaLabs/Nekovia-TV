package ru.nekovia.tv;
public final class OverlayClockPolicyTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(OverlayClockPolicy.show(true,true,true,true,false));
        check(!OverlayClockPolicy.show(false,true,true,true,false));
        check(!OverlayClockPolicy.show(true,false,true,true,false));
        check(!OverlayClockPolicy.show(true,true,false,true,false));
        check(!OverlayClockPolicy.show(true,true,true,false,false));
        check(!OverlayClockPolicy.show(true,true,true,true,true));
        check(OverlayClockPolicy.untilNextMinute(120_000L)==60_000L);
        check(OverlayClockPolicy.untilNextMinute(179_999L)==1L);
        check(OverlayClockPolicy.untilNextMinute(-1L)==1L);
        check(OverlayClockPolicy.opacity(100)==80&&OverlayClockPolicy.opacity(-5)==30);
        check(OverlayClockPolicy.size(100)==28&&OverlayClockPolicy.size(-1)==10);
        check(OverlayClockPolicy.compactLegacySize(30)==16);
        check(OverlayClockPolicy.compactLegacySize(20)<=12&&OverlayClockPolicy.compactLegacySize(48)<=28);
        check(OverlayClockPolicy.MARGIN_DP==2);
        check(OverlayClockPolicy.corner(-1)==OverlayClockPolicy.DEFAULT_CORNER);
        System.out.println("OverlayClockPolicyTest: OK");
    }
}
