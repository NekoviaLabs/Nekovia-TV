package ru.familynet.tv;

import java.util.ArrayList;
import java.util.List;

/** Only state transitions, held in memory for one explicit, time-limited test. */
final class PlaybackDiagnosticHistory {
    static final long DURATION_MS=60_000L;
    static final int CAPACITY=6;
    enum Signal { ACTIVE, INACTIVE, UNKNOWN }
    static final class Sample {
        final long elapsedMs;
        final Signal signal;
        Sample(long elapsedMs,Signal signal){this.elapsedMs=elapsedMs;this.signal=signal;}
    }
    private final ArrayList<Sample> samples=new ArrayList<>(CAPACITY);
    private long startedAt;
    private boolean running;
    void start(long now){samples.clear();startedAt=now;running=true;}
    void stop(){running=false;}
    boolean isRunning(){return running;}
    boolean record(long now,Signal signal){
        if(!running||now<startedAt||now-startedAt>=DURATION_MS)return false;
        int n=samples.size();
        if(n!=0&&samples.get(n-1).signal==signal)return false;
        if(n==CAPACITY)samples.remove(0);
        samples.add(new Sample(now-startedAt,signal));
        return true;
    }
    List<Sample> snapshot(){return new ArrayList<>(samples);}
}
