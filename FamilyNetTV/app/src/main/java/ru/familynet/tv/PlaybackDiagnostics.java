package ru.familynet.tv;

import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.SystemClock;
import java.util.List;

/** Event-driven, opt-in and limited to 60 seconds; no polling or audio capture. */
final class PlaybackDiagnostics {
    private final AudioManager audio;
    private final Handler ui;
    private final Runnable changed;
    private final PlaybackDiagnosticHistory history=new PlaybackDiagnosticHistory();
    private AudioManager.AudioPlaybackCallback callback;
    private final Runnable timeout=this::stop;

    PlaybackDiagnostics(AudioManager audio,Handler ui,Runnable changed){
        this.audio=audio;this.ui=ui;this.changed=changed;
    }
    PlaybackDiagnosticHistory.Signal current(){
        try{
            if(audio!=null)return audio.isMusicActive()
                ?PlaybackDiagnosticHistory.Signal.ACTIVE:PlaybackDiagnosticHistory.Signal.INACTIVE;
        }catch(RuntimeException ignored){}
        return PlaybackDiagnosticHistory.Signal.UNKNOWN;
    }
    boolean start(){
        stop();
        if(audio==null)return false;
        long start=SystemClock.elapsedRealtime();
        final AudioManager.AudioPlaybackCallback listener=new AudioManager.AudioPlaybackCallback(){
            @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> ignored){
                if(callback!=this)return;
                long now=SystemClock.elapsedRealtime();
                if(now-start>=PlaybackDiagnosticHistory.DURATION_MS){stop();return;}
                if(history.record(now,current()))changed.run();
            }
        };
        try{audio.registerAudioPlaybackCallback(listener,ui);}
        catch(RuntimeException ignored){return false;}
        callback=listener;history.start(start);history.record(SystemClock.elapsedRealtime(),current());
        ui.postDelayed(timeout,PlaybackDiagnosticHistory.DURATION_MS);
        changed.run();
        return true;
    }
    void stop(){
        ui.removeCallbacks(timeout);
        AudioManager.AudioPlaybackCallback listener=callback;callback=null;
        if(listener!=null){
            try{audio.unregisterAudioPlaybackCallback(listener);}catch(RuntimeException ignored){}
        }
        if(history.isRunning()){history.stop();changed.run();}
    }
    boolean running(){return history.isRunning();}
    List<PlaybackDiagnosticHistory.Sample> snapshot(){return history.snapshot();}
}
