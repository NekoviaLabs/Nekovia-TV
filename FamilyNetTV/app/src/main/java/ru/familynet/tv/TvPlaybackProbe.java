package ru.familynet.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.widget.Toast;
import java.util.List;

/** Explicitly initiated beta probe. Never reads notifications and never sends global media keys. */
public final class TvPlaybackProbe {
    public static final class Access extends NotificationListenerService {}
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean pending;
    private static String lastResult;

    private TvPlaybackProbe() {}

    public static String lastResult() { return lastResult; }

    private static List<MediaController> sessions(Context context) {
        MediaSessionManager manager = (MediaSessionManager)
            context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (manager == null) throw new IllegalStateException();
        return manager.getActiveSessions(new ComponentName(context, Access.class));
    }

    public static boolean hasAccess(Context context) {
        try { sessions(context); return true; }
        catch (RuntimeException e) { return false; }
    }

    public static boolean openPermissionSettings(Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) { return false; }
    }

    public static String start(Context context, String packageName, String label) {
        if (pending) return "Проверка уже запущена.";
        if (packageName == null || packageName.trim().isEmpty()) return "Выберите приложение.";
        Context app = context.getApplicationContext();
        if (!hasAccess(app)) return "Дайте Nekovia доступ к управлению медиасессиями в настройках уведомлений.";
        pending = true;
        lastResult = "Откройте " + label + " и запустите видео. Проверка через 20 секунд.";
        MAIN.postDelayed(() -> pause(app, packageName, label), 20000L);
        return lastResult;
    }

    private static MediaController uniqueController(Context context, String packageName) {
        MediaController selected = null;
        for (MediaController candidate : sessions(context)) {
            if (!packageName.equals(candidate.getPackageName())) continue;
            if (selected != null) return null;
            selected = candidate;
        }
        return selected;
    }

    private static void pause(Context context, String packageName, String label) {
        try {
            MediaController player = uniqueController(context, packageName);
            PlaybackState state = player == null ? null : player.getPlaybackState();
            long actions = PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY;
            if (state == null || state.getState() != PlaybackState.STATE_PLAYING
                || (state.getActions() & actions) != actions) {
                finish(context, label + ": нет однозначной активной медиасессии с командами паузы и продолжения.");
                return;
            }
            player.getTransportControls().pause();
            MAIN.postDelayed(() -> observePause(context, packageName, label, player), 900L);
        } catch (RuntimeException e) {
            finish(context, label + ": не удалось отправить паузу.");
        }
    }

    private static void observePause(Context context, String packageName, String label, MediaController original) {
        try {
            MediaController current = uniqueController(context, packageName);
            PlaybackState paused = current == null ? null : current.getPlaybackState();
            if (current == null || !original.getSessionToken().equals(current.getSessionToken())
                || paused == null || paused.getState() != PlaybackState.STATE_PAUSED) {
                finish(context, label + ": плеер не подтвердил паузу. Продолжение не отправлено.");
                return;
            }
            MAIN.postDelayed(() -> resume(context, packageName, label, current, paused), 2100L);
        } catch (RuntimeException e) {
            finish(context, label + ": состояние после паузы недоступно.");
        }
    }

    private static void resume(Context context, String packageName, String label,
                               MediaController original, PlaybackState paused) {
        try {
            MediaController player = uniqueController(context, packageName);
            PlaybackState state = player == null ? null : player.getPlaybackState();
            if (player == null || !original.getSessionToken().equals(player.getSessionToken())
                || state == null || state.getState() != PlaybackState.STATE_PAUSED
                || state.getLastPositionUpdateTime() != paused.getLastPositionUpdateTime()
                || state.getPosition() != paused.getPosition()
                || state.getActiveQueueItemId() != paused.getActiveQueueItemId()
                || (state.getActions() & PlaybackState.ACTION_PLAY) == 0) {
                finish(context, label + ": после паузы состояние изменилось. Продолжение не отправлено.");
                return;
            }
            player.getTransportControls().play();
            MAIN.postDelayed(() -> verifyResume(context, packageName, label, player), 2000L);
        } catch (RuntimeException e) {
            finish(context, label + ": не удалось отправить продолжение.");
        }
    }

    private static void verifyResume(Context context, String packageName, String label, MediaController original) {
        try {
            MediaController current = uniqueController(context, packageName);
            PlaybackState state = current == null ? null : current.getPlaybackState();
            boolean played = current != null && original.getSessionToken().equals(current.getSessionToken())
                && state != null && state.getState() == PlaybackState.STATE_PLAYING;
            finish(context, label + (played ? ": плеер подтвердил паузу и продолжение."
                : ": пауза подтверждена, продолжение плеер не подтвердил."));
        } catch (RuntimeException e) {
            finish(context, label + ": пауза подтверждена, состояние после продолжения недоступно.");
        }
    }

    private static void finish(Context context, String result) {
        pending = false;
        lastResult = result;
        Toast.makeText(context, result, Toast.LENGTH_LONG).show();
    }
}
