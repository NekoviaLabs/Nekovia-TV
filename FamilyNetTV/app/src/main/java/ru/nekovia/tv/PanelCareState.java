package ru.nekovia.tv;

/** Holds the idle session independently of any Activity view rebuild. */
final class PanelCareState {
    boolean ambient, dimmed, standbyRequested;
    int position = -1;

    void reset() {
        ambient = dimmed = standbyRequested = false;
        position = -1;
    }

    /** Returns true only when this session first crosses the standby threshold. */
    boolean advance(long elapsedMillis, int hide, int dim, int sleep) {
        long minutes = Math.max(0, elapsedMillis) / 60_000L;
        if (!ambient && minutes < hide) return false;
        ambient = true;
        position = (int) ((minutes / 2) % 3);
        if (minutes >= Math.max(hide, dim)) dimmed = true;
        if (!standbyRequested && minutes >= Math.max(hide, sleep)) {
            standbyRequested = true;
            return true;
        }
        return false;
    }
}
