package ru.nekovia.tv;
public final class OverlayClockLifecycleTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        OverlayClockLifecycle lifecycle=new OverlayClockLifecycle();
        check(!lifecycle.requestStart(false,true));
        check(!lifecycle.requestStart(true,false));
        check(lifecycle.requestStart(true,true));
        // HOME returns (or user disables) before onStartCommand: must not stop the pending FGS.
        check(!lifecycle.mayStop());
        // A second pause cannot send another start request before the first is acknowledged.
        check(!lifecycle.requestStart(true,true));
        lifecycle.promoted();
        check(lifecycle.mayStop());
        // Returning HOME only hides the clock; next pause reuses foreground service.
        check(!lifecycle.requestStart(true,true));
        lifecycle.reset();
        check(lifecycle.requestStart(true,true));
        check(!lifecycle.mayStop());
        lifecycle.promoted();
        check(lifecycle.mayStop());
        lifecycle.reset();
        check(!lifecycle.mayStop());
        System.out.println("OverlayClockLifecycleTest: OK");
    }
}
