package ru.familynet.tv;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class MediaKeyProbe {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Plan PLAN = new Plan((r, ms) -> MAIN.postDelayed(r, ms),
        () -> new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));

    private MediaKeyProbe() {}

    // Called only on the main thread.
    static String start(Context context, String label) {
        Context app = context.getApplicationContext();
        AudioManager audio = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return "Управление воспроизведением недоступно.";
        return PLAN.start(label, pause -> dispatch(audio, pause ? KeyEvent.KEYCODE_MEDIA_PAUSE : KeyEvent.KEYCODE_MEDIA_PLAY),
            result -> Toast.makeText(app, result, Toast.LENGTH_LONG).show());
    }

    static String cancel() { return PLAN.cancel(); }
    static String status() { return PLAN.status; }
    static boolean isPending() { return PLAN.pending; }

    private static void dispatch(AudioManager audio, int key) {
        long downTime = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, key, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(downTime, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0));
    }

    interface Scheduler { void later(Runnable r, long delayMs); }
    interface Time { String now(); }
    interface Sender { void send(boolean pause); }
    interface Reporter { void report(String text); }

    static final class Plan {
        private final Scheduler scheduler;
        private final Time time;
        private long generation;
        private boolean pending, pauseAttempted;
        private String status = "Проверка ещё не проводилась.";

        Plan(Scheduler scheduler, Time time) { this.scheduler=scheduler; this.time=time; }

        String start(String label, Sender sender, Reporter reporter) {
            if (pending) return "Проверка уже запущена.";
            long run = ++generation;
            pending=true;
            pauseAttempted=false;
            status=time.now()+" — Запуск. Откройте " + label + " и включите видео. Пауза через 15 секунд.";
            scheduler.later(() -> {
                if (!pending || run != generation) return;
                pauseAttempted=true;
                try {
                    sender.send(true);
                } catch (RuntimeException error) {
                    pending=false;
                    status=time.now()+" — Ошибка передачи «Пауза». «Продолжить» не отправлено.";
                    reporter.report(status);
                    return;
                }
                status=time.now()+" — «Пауза» передана Android. «Продолжить» через 3 секунды.";
                scheduler.later(() -> {
                    if (!pending || run != generation) return;
                    pending=false;
                    try {
                        sender.send(false);
                        status+="\n"+time.now()+" — «Продолжить» передано Android. Проверьте реакцию плеера.";
                    } catch (RuntimeException error) {
                        status+="\n"+time.now()+" — Ошибка передачи «Продолжить».";
                    }
                    reporter.report(status);
                }, 3000L);
            }, 15000L);
            return status;
        }

        String cancel() {
            if (!pending) return "Нет запущенной проверки.";
            pending=false;
            ++generation;
            status=time.now()+(pauseAttempted
                ? " — Проверка отменена. «Продолжить» не отправлено; плеер мог остаться на паузе."
                : " — Проверка отменена до отправки команд.");
            return status;
        }
    }
}
