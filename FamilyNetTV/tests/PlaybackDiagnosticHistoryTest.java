package ru.familynet.tv;

import java.util.List;
import static ru.familynet.tv.PlaybackDiagnosticHistory.Signal.*;

public final class PlaybackDiagnosticHistoryTest {
    private static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        PlaybackDiagnosticHistory h=new PlaybackDiagnosticHistory();
        expect(!h.record(0,ACTIVE));
        h.start(100);
        expect(!h.record(99,ACTIVE));
        expect(h.record(100,ACTIVE));
        expect(!h.record(103,ACTIVE));
        expect(h.record(110,INACTIVE));
        expect(h.record(120,ACTIVE));
        List<PlaybackDiagnosticHistory.Sample> s=h.snapshot();
        expect(s.size()==3&&s.get(0).elapsedMs==0&&s.get(1).signal==INACTIVE&&s.get(2).elapsedMs==20);
        for(int i=0;i<20;i++)expect(h.record(200+i,i%2==0?INACTIVE:ACTIVE));
        expect(h.snapshot().size()==PlaybackDiagnosticHistory.CAPACITY);
        expect(h.snapshot().get(0).elapsedMs==114);
        expect(h.record(60_099,UNKNOWN));
        expect(!h.record(60_100,ACTIVE));
        h.stop();expect(!h.isRunning()&&!h.record(60_101,ACTIVE));
        expect(h.snapshot().size()==6);
        h.start(61_000);expect(h.snapshot().isEmpty()&&h.isRunning());
    }
}
