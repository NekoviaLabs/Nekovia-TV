package ru.nekovia.tv;

/** Activity and service callbacks are serialized on the main thread.
 * A pending foreground start must never be cancelled by returning to the launcher. */
final class OverlayClockLifecycle {
    private boolean pending,foreground;
    boolean requestStart(boolean enabled,boolean permitted){
        if(!enabled||!permitted||pending||foreground)return false;
        pending=true;return true;
    }
    void promoted(){pending=false;foreground=true;}
    boolean mayStop(){return foreground&&!pending;}
    void reset(){pending=false;foreground=false;}
}
