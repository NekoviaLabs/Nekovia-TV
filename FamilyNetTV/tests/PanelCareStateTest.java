package ru.nekovia.tv;

public final class PanelCareStateTest {
    private static void is(boolean pass) { if (!pass) throw new AssertionError(); }
    public static void main(String[] args) {
        PanelCareState state = new PanelCareState();
        is(!state.advance(119999,2,5,15) && !state.ambient);
        is(!state.advance(120000,2,5,15) && state.ambient && !state.dimmed);
        is(state.position == 1);
        is(!state.advance(300000,2,5,15) && state.ambient && state.dimmed);
        is(state.advance(900000,2,5,15) && state.standbyRequested);
        // Background updates/rebuilds can request a visual snapshot repeatedly;
        // advancing again must not restore the UI or reissue the standby action.
        for(int i=0;i<1000;i++) {
            is(state.ambient && state.dimmed && state.standbyRequested);
            is(!state.advance(900000+i*2000L,2,5,15));
        }
        state.reset();
        is(!state.ambient && !state.dimmed && !state.standbyRequested && state.position==-1);
        is(!state.advance(0,2,5,15));
        // A long wait may cross all thresholds in a single callback.
        is(state.advance(1800000,2,5,15) && state.ambient && state.dimmed);
        is(!state.advance(1800001,2,5,15));
        state.reset();
        is(state.advance(120000,2,1,1) && state.ambient && state.dimmed && state.standbyRequested);
        System.out.println("PanelCareStateTest: OK");
    }
}
