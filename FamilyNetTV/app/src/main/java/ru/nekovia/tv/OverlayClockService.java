package ru.nekovia.tv;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Explicitly enabled, noninteractive clock overlay. Never reads other applications' data. */
public final class OverlayClockService extends Service {
    private static final String CHANNEL="nekovia_overlay_clock", STOP="ru.nekovia.tv.STOP_OVERLAY_CLOCK";
    private static final int NOTIFICATION_ID=9712;
    // Activity and service both run on the main thread in the same process.
    private static OverlayClockService instance;
    private static boolean launcherHidden;
    private static final OverlayClockLifecycle lifecycle=new OverlayClockLifecycle();
    private static boolean startFailed;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private WindowManager windows;
    private TextView clock;
    private final SimpleDateFormat format=new SimpleDateFormat("HH:mm",Locale.getDefault());
    private String previousText="";
    private boolean registered;
    private boolean notificationStarted;
    private final Runnable minute=this::update;
    private final BroadcastReceiver displayChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){sync();}
    };

    static void launcherResumed(Context c){
        launcherHidden=false;
        if(instance!=null){
            instance.hide();
            // Do not tear down a startForegroundService request before startForeground().
            // While enabled, keep the same lightweight service; no clock window or minute tick on HOME.
            instance.stopIfDisabled();
        }
    }

    /** Request FGS while the Activity is still visible; reveal only once it becomes stopped. */
    static void launcherPausing(Context c){
        boolean enabled=c.getSharedPreferences("familynet_tv",MODE_PRIVATE).getBoolean(OverlayClockPolicy.ENABLED,false);
        if(!lifecycle.requestStart(enabled,Settings.canDrawOverlays(c)))return;
        try{
            if(c.startForegroundService(new Intent(c,OverlayClockService.class))==null){lifecycle.reset();startFailed=true;}
            else startFailed=false;
        }catch(RuntimeException refused){
            // Some OEMs enforce additional background service limits. Do not circumvent them.
            lifecycle.reset();startFailed=true;
        }
    }

    static void launcherStopped(){
        launcherHidden=true;
        if(instance!=null)instance.sync();
    }

    static boolean didStartFail(){return startFailed;}
    @Override public void onCreate(){
        super.onCreate();
        instance=this;
        prefs=getSharedPreferences("familynet_tv",MODE_PRIVATE);
        windows=(WindowManager)getSystemService(WINDOW_SERVICE);
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        try{
            if(!notificationStarted){
                NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Часы поверх приложений",NotificationManager.IMPORTANCE_LOW));
                PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,OverlayClockService.class).setAction(STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                PendingIntent home=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                Notification notification=new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Nekovia TV · Часы")
                    .setContentText("Часы поверх приложений включены").setContentIntent(home)
                    .addAction(new Notification.Action.Builder(null,"Выключить",stop).build())
                    .setOngoing(true).setShowWhen(false).build();
                if(Build.VERSION.SDK_INT>=34)startForeground(NOTIFICATION_ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                else startForeground(NOTIFICATION_ID,notification);
                notificationStarted=true;
            }
            lifecycle.promoted();
            if(intent!=null&&STOP.equals(intent.getAction())){
                prefs.edit().putBoolean(OverlayClockPolicy.ENABLED,false).apply();
                hide();stopIfDisabled();return START_NOT_STICKY;
            }
            if(stopIfDisabled())return START_NOT_STICKY;
            if(!registered){
                IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_USER_PRESENT);
                f.addAction(Intent.ACTION_TIME_CHANGED);f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                if(Build.VERSION.SDK_INT>=33)registerReceiver(displayChanges,f,Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(displayChanges,f);
                registered=true;
            }
            sync();
        }catch(RuntimeException failed){startFailed=true;hide();stopSelf();}
        return START_NOT_STICKY;
    }

    private boolean enabled(){return prefs.getBoolean(OverlayClockPolicy.ENABLED,false);}
    private boolean stopIfDisabled(){
        if(enabled()&&Settings.canDrawOverlays(this))return false;
        hide();
        // Pending start must be acknowledged first; onStartCommand will handle the disable.
        if(notificationStarted&&lifecycle.mayStop())stopSelf();
        return true;
    }
    private void sync(){
        if(!notificationStarted)return;
        if(stopIfDisabled())return;
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        KeyguardManager keyguard=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(!OverlayClockPolicy.show(enabled(),true,launcherHidden,power!=null&&power.isInteractive(),
                    keyguard!=null&&keyguard.isKeyguardLocked())){hide();return;}
        if(clock==null){
            try{
                TextView text=new TextView(this);
                text.setTextColor(Color.WHITE);
                text.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
                text.setTextSize(OverlayClockPolicy.size(prefs.getInt(OverlayClockPolicy.SIZE,OverlayClockPolicy.compactLegacySize(prefs.getInt(OverlayClockPolicy.LEGACY_SIZE,30)))));
                text.setShadowLayer(2f,0f,1f,Color.BLACK);
                text.setSingleLine(true);text.setIncludeFontPadding(false);
                int margin=Math.round(OverlayClockPolicy.MARGIN_DP*getResources().getDisplayMetrics().density);
                text.setPadding(1,1,1,1);
                WindowManager.LayoutParams p=new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
                int corner=OverlayClockPolicy.corner(prefs.getInt(OverlayClockPolicy.CORNER,OverlayClockPolicy.DEFAULT_CORNER));
                int[] gravities={Gravity.TOP|Gravity.LEFT,Gravity.TOP|Gravity.RIGHT,Gravity.BOTTOM|Gravity.LEFT,Gravity.BOTTOM|Gravity.RIGHT};
                p.gravity=gravities[corner];p.x=margin;p.y=margin;
                p.alpha=OverlayClockPolicy.opacity(prefs.getInt(OverlayClockPolicy.OPACITY,OverlayClockPolicy.DEFAULT_OPACITY))/100f;
                // Android 12+ blocks touches through untrusted overlays above its maximum obscuring opacity.
                if(Build.VERSION.SDK_INT>=31){
                    InputManager manager=(InputManager)getSystemService(INPUT_SERVICE);
                    if(manager!=null)p.alpha=Math.min(p.alpha,manager.getMaximumObscuringOpacityForTouch());
                }
                format.setTimeZone(java.util.TimeZone.getDefault());
                previousText=format.format(new Date());text.setText(previousText);
                windows.addView(text,p);
                clock=text;
                startFailed=false;
            }catch(RuntimeException error){startFailed=true;hide();stopSelf();return;}
        }
        update();
    }
    private void update(){
        handler.removeCallbacks(minute);
        if(clock==null)return;
        if(stopIfDisabled())return;
        if(!launcherHidden){hide();return;}
        long now=System.currentTimeMillis();
        format.setTimeZone(java.util.TimeZone.getDefault());String current=format.format(new Date(now));
        if(!current.equals(previousText)){previousText=current;clock.setText(current);}
        handler.postDelayed(minute,OverlayClockPolicy.untilNextMinute(now));
    }
    private void hide(){
        handler.removeCallbacks(minute);
        if(clock!=null){
            try{windows.removeViewImmediate(clock);}catch(RuntimeException ignored){}
            clock=null;
        }
    }
    @Override public void onDestroy(){
        hide();
        if(registered)unregisterReceiver(displayChanges);
        if(notificationStarted)stopForeground(STOP_FOREGROUND_REMOVE);
        if(instance==this){instance=null;lifecycle.reset();}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
