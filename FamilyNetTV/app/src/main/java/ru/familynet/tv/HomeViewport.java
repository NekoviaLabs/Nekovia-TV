package ru.familynet.tv;

final class HomeViewport {
    private HomeViewport() {}

    // Use the short dimension too: the phone can be letterboxed or in a small app window.
    static float scale(int width,int height) {
        if(width<=0||height<=0)return 1f;
        return Math.min(width/1280f,height/720f);
    }

    static boolean allowsPanelCare(boolean television) {
        return television;
    }
}
