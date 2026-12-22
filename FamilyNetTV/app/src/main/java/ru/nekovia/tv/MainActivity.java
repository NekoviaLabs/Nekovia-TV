package ru.nekovia.tv;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.net.wifi.*;
import android.media.tv.*;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.text.SimpleDateFormat;

public final class MainActivity extends Activity implements HaClient.Listener, OnlineFeatures.View {
    private static final int DOCK_HOME=DockOrder.MAX,DOCK_APPS=DockOrder.MAX+1;
    private static final String[] SETTINGS_NAMES={"Приложения","Главный экран","Часы и погода","Обои","Умный дом","Обновления"};
    private static final String[] SETTINGS_ICONS={"apps","home","temp","photo","light","info"};
    private static final String[] SETTINGS_HINTS={"Избранное и запуск приложений","Размер карточек и защита экрана","Источники погоды и населённый пункт","Фон главного экрана и наборы обоев","Подключение и устройства умного дома","Канал, проверка версии и информация"};
    private int settingsSection,settingsNavId=View.NO_ID,visibleSettingsSection=-1;
    private View firstSetting;
    private FrameLayout settingsPanel;
    private final View[] sectionButtons=new View[SETTINGS_NAMES.length];
    private final SettingsPane[] settingsPanes=new SettingsPane[SETTINGS_NAMES.length];
    private static final class SettingsPane {
        final LinearLayout content;
        final ScrollView scroll;
        final View first;
        final TextView update,wall;
        SettingsPane(LinearLayout content,ScrollView scroll,View first,TextView update,TextView wall){
            this.content=content;this.scroll=scroll;this.first=first;
            this.update=update;this.wall=wall;
        }
    }
    private static final String DEFAULT_PAIR_URL="", REFRESH="ha_refresh_encrypted";
    private static final String[] ROOMS={"Гостиная","Кухня","Спальня","Детская","Коридор","Ванная"};
    private static final String[] ROOM_KEYS={"living","kitchen","bedroom","kids","hall","bath"};
    private static final String[] ROOM_ICONS={"sofa","kitchen","bed","star","door","bath"};
    private static final String[][] ROOM_WORDS={{"гостиная","гостин","living"},{"кухня","кухн","kitchen"},{"спальня","спальн","bedroom"},{"детская","детск","kids","child"},{"коридор","прихож","hall","corridor"},{"ванная","ванн","туалет","bath","санузел"}};
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService yandexIo=Executors.newSingleThreadExecutor();
    private List<YandexHome.Entry> yandexEntries=Collections.emptyList();
    private Map<String,String> haRooms=new LinkedHashMap<>(),haAssignments=new LinkedHashMap<>();
    private boolean haRoomsBusy,haRoomsLoaded;
    private Set<String> lastHaVisibility=new HashSet<>(),lastSupported=new HashSet<>();
    private String haRoomsOrigin="";
    private int haRoomRevision=-1;
    private List<String> haRoomKeys=new ArrayList<>(),yandexRoomKeys=new ArrayList<>();
    private boolean yandexBusy;
    private volatile int yandexGeneration;
    private String yandexStatus="Не подключено";
    private final ExecutorService pictures=Executors.newSingleThreadExecutor(), wallpaperImports=Executors.newSingleThreadExecutor(), forecastIo=Executors.newSingleThreadExecutor();
    private final ThreadPoolExecutor appIcons=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
    private final android.util.LruCache<String,Bitmap> iconCache=new android.util.LruCache<String,Bitmap>(1536*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    private List<App> appsCache;
    private Map<String,App> appsByPackage;
    private volatile int iconGeneration;
    private boolean watchingPackages;
    private long cachedVersion=Long.MIN_VALUE,formattedMinute=Long.MIN_VALUE;
    private String clockLabel="",dateLabel="";
    private final SimpleDateFormat timeFormat=new SimpleDateFormat("HH:mm",new Locale("ru","RU"));
    private final SimpleDateFormat dayFormat=new SimpleDateFormat("EEEE, d MMMM",new Locale("ru","RU"));
    private final BroadcastReceiver packageChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            appsCache=null;appsByPackage=null;
            synchronized(iconCache){iconGeneration++;iconCache.evictAll();}
        }
    };
    private long nextForecast,haReadyUntil,networkNext; private boolean forecastBusy; private int forecastGeneration, dockFocus;
    private WeatherSource.Sample webWeather; private Icons netIcon; private View networkButtons,weatherCredit;
    private PopupWindow dockMenu; private int movingFavorite=-1, moveConsumedKey=-1; private String movingOrder;
    private static final class LiveBinding {
        final java.util.function.Supplier<Collection<String>> dependencies;
        final Runnable update;
        LiveBinding(java.util.function.Supplier<Collection<String>> dependencies,Runnable update){this.dependencies=dependencies;this.update=update;}
    }
    private final ArrayList<LiveBinding> live=new ArrayList<>();
    private boolean watchingNetwork,watchingClock;
    private ConnectivityManager.NetworkCallback networkCallback;
    private final BroadcastReceiver clockChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){formattedMinute=Long.MIN_VALUE;clockDue=SystemClock.elapsedRealtime()+LauncherTiming.untilMinute(System.currentTimeMillis());refreshClock();checkWallpaper();scheduleWork();}
    };
    private SharedPreferences prefs;private HaClient ha;private OnlineFeatures online;private WallpaperStore wallStore;private WallpaperPack wallPack,fujiPack;private LocalWallpaper localWalls;private boolean packBusy,fujiReady,auroraReady;
    private FrameLayout root;private TextView transientStatus;private ImageView wallpaper;private View shade;private LinearLayout body,header,dock,quick;
    private TextView clock,date,weather,weatherDesc,connection,wallInfo;private ScrollView settingsScroll;private String settingsFocus="";private int settingsY;private volatile int renderEpoch;
    private final SmartHomeFocus smartFocus=new SmartHomeFocus();
    private final LinkedHashMap<String,View> smartViews=new LinkedHashMap<>();
    private ScrollView smartScroll;
    private String smartRenderedScreen,smartPreferred;
    private boolean smartRendering;
    private boolean television;
    private String screen="home",status="Настройте HAOS",wallKey="";
    private volatile boolean foreground=false;private boolean firstFetch=true,wallBusy=false;
    private final PanelCareState panelCare=new PanelCareState();
    private String wallDisplayed="",wallWanted="",wallStatus="Ожидание"; private long wallNext=0,wallHoldUntil=0; private boolean wallStoreRefresh=false;
    private long userAt=SystemClock.elapsedRealtime();
    private final Set<AlertDialog> ownedDialogs=Collections.newSetFromMap(new WeakHashMap<AlertDialog,Boolean>());
    private AlertDialog pairDialog;private Pairing.Session pairSession;private TextView pairStatus,remoteStatus;private View updateChip;private boolean downloading;private ReleaseUpdate.Info release;
    private float scale=1;
    private final Locale ru=new Locale("ru","RU");
    private final Runnable hideStatus=()->{if(transientStatus!=null)transientStatus.setVisibility(View.GONE);};
    private final Runnable runDueWork=this::runWork;
    private long clockDue, onlineRefreshDue,onlineCheckDue;
    private void runWork(){
        if(!foreground)return;
        long now=SystemClock.elapsedRealtime();
        if(now>=clockDue){refreshClock();checkWallpaper();clockDue=now+LauncherTiming.untilMinute(System.currentTimeMillis());}
        if(netIcon!=null&&!panelCare.ambient&&now>=networkNext)refreshNetwork();
        if(now>=forecastDeadline())checkForecast();
        if(now>=idleDeadline())applyIdle();
        if(now>=wallDeadline())checkWallpaper();
        if(haEnabled()&&now>=onlineRefreshDue){online.refreshIfDue();onlineRefreshDue=online.nextRefreshDue();}
        if(now>=onlineCheckDue){online.check(installedVersion(),false,MainActivity.this::toast);onlineCheckDue=online.nextCheckDue();}
        scheduleWork();
    }
    private long idleDeadline(){
        if(!screen.equals("home")||dockMenu!=null||movingFavorite>=0||!HomeViewport.allowsPanelCare(television))return LauncherTiming.NEVER;
        return LauncherTiming.idleNext(userAt,SystemClock.elapsedRealtime(),idleHide(),prefs.getInt("dim",5),prefs.getInt("sleep",15),panelCare.ambient,panelCare.dimmed,panelCare.standbyRequested);
    }
    private long forecastDeadline(){
        if(forecastBusy||prefs.getString("weather_coords","").isEmpty())return LauncherTiming.NEVER;
        String mode=weatherMode();
        if(WeatherSource.INTERNET.equals(mode))return nextForecast;
        if(WeatherSource.FALLBACK.equals(mode)&&haWeather()==null)return Math.max(nextForecast,haReadyUntil);
        return LauncherTiming.NEVER;
    }
    private long wallDeadline(){
        if(wallBusy||wallpaper==null)return LauncherTiming.NEVER;
        if(wallStoreRefresh)return 0;
        if(!wallDisplayed.isEmpty()&&!wallStoreRefresh&&SystemClock.elapsedRealtime()<wallHoldUntil)return wallHoldUntil;
        return wallNext;
    }
    private void scheduleWork(){
        ui.removeCallbacks(runDueWork);
        if(!foreground||isDestroyed())return;
        long due=Math.min(clockDue,Math.min(onlineCheckDue,haEnabled()?onlineRefreshDue:LauncherTiming.NEVER));
        if(netIcon!=null&&!panelCare.ambient)due=Math.min(due,networkNext);
        due=Math.min(due,Math.min(forecastDeadline(),Math.min(idleDeadline(),wallDeadline())));
        if(due!=LauncherTiming.NEVER)ui.postDelayed(runDueWork,Math.max(0,due-SystemClock.elapsedRealtime()));
    }
    @Override public void onOnlineScheduleChanged(){
        if(online==null)return;
        onlineRefreshDue=online.nextRefreshDue();onlineCheckDue=online.nextCheckDue();scheduleWork();
    }
    private void watchForegroundEvents(){
        ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        networkCallback=new ConnectivityManager.NetworkCallback(){
            private int previous=-1;
            private void changed(){ui.post(()->{if(foreground){networkNext=0;refreshNetwork();scheduleWork();}});}
            @Override public void onAvailable(Network n){previous=-1;changed();}
            @Override public void onLost(Network n){previous=-1;changed();}
            @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){
                int kind=(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?1:0)|(c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?2:0)|(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?4:0);
                if(kind!=previous){previous=kind;changed();}
            }
        };
        try{cm.registerDefaultNetworkCallback(networkCallback);watchingNetwork=true;}catch(RuntimeException ignored){}
        IntentFilter filter=new IntentFilter(Intent.ACTION_TIME_CHANGED);filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);filter.addAction(Intent.ACTION_DATE_CHANGED);
        try{if(Build.VERSION.SDK_INT>=33)registerReceiver(clockChanges,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(clockChanges,filter);watchingClock=true;}catch(RuntimeException ignored){}
    }
    private void stopForegroundEvents(){
        if(watchingNetwork){try{((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(networkCallback);}catch(RuntimeException ignored){}watchingNetwork=false;}
        if(watchingClock){unregisterReceiver(clockChanges);watchingClock=false;}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        UiModeManager mode=(UiModeManager)getSystemService(UI_MODE_SERVICE);
        television=(mode!=null&&mode.getCurrentModeType()==android.content.res.Configuration.UI_MODE_TYPE_TELEVISION)
            ||getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        if(television)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        prefs=getSharedPreferences("familynet_tv",MODE_PRIVATE);
        // A fresh beta installation follows beta updates; keep explicit user choices.
        if(!prefs.contains("github_beta")){
            boolean betaBuild=false;
            try{String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
                betaBuild=version!=null&&version.contains("-beta.");}catch(Exception ignored){}
            prefs.edit().putBoolean("github_beta",betaBuild).apply();
        }
        ha=new HaClient(this);online=new OnlineFeatures(this);online.setBeta(prefs.getBoolean("github_beta",false));wallStore=new WallpaperStore(this);wallPack=new WallpaperPack(this);fujiPack=new WallpaperPack(this,true);localWalls=new LocalWallpaper(this);fujiReady=fujiPack.ready();auroraReady=wallPack.ready();
        root=new FrameLayout(this);wallpaper=new ImageView(this);wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);wallpaper.setBackgroundColor(0xff1a2636);
        root.addView(wallpaper,new FrameLayout.LayoutParams(-1,-1));shade=new View(this);root.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);root.addView(body,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,or,ob)->{if((r-l)!=(or-ol)||(bt-t)!=(ob-ot)){scale=HomeViewport.scale(r-l,bt-t);wallDisplayed="";wallKey="";wallNext=0;render();}});
        watchPackages();
        configureOnline(null);
        render();
    }
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    @Override protected void onResume(){super.onResume();OverlayClockService.launcherResumed(this);foreground=true;immersive();userAt=SystemClock.elapsedRealtime();scheduleWork();resetIdle();holdCurrentWallpaper();haReadyUntil=SystemClock.elapsedRealtime()+8000;networkNext=0;if(haEnabled())ha.resume();refreshYandexAuthUi();watchForegroundEvents();formattedMinute=Long.MIN_VALUE;clockDue=0;onlineRefreshDue=online.nextRefreshDue();onlineCheckDue=online.nextCheckDue();runWork();}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_HOME)){
            dismissOwnedDialogs();
            holdCurrentWallpaper();
            movingFavorite=-1;movingOrder=null;
            go("home");
        }
    }
    private void holdCurrentWallpaper(){
        if(!wallDisplayed.isEmpty()){wallHoldUntil=SystemClock.elapsedRealtime()+8000;wallWanted=wallKey;}
    }
    @Override protected void onPause(){OverlayClockService.launcherPausing(this);foreground=false;ui.removeCallbacks(runDueWork);stopForegroundEvents();ui.removeCallbacks(hideStatus);hideStatus.run();ha.pause();super.onPause();}
    @Override protected void onStop(){super.onStop();OverlayClockService.launcherStopped();}
    private void watchPackages(){
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        try{registerReceiver(packageChanges,filter);watchingPackages=true;}catch(RuntimeException ignored){}
    }
    @Override protected void onDestroy(){
        if(watchingPackages)unregisterReceiver(packageChanges);
        synchronized(iconCache){iconGeneration++;iconCache.evictAll();}
        closePairing();pictures.shutdownNow();wallpaperImports.shutdownNow();forecastIo.shutdownNow();appIcons.shutdownNow();
        yandexGeneration++;yandexIo.shutdownNow();online.close();ha.destroy();super.onDestroy();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus){immersive();if(isSmartScreen(screen)&&!smartRendering&&root!=null&&(root.findFocus()==null||!isSmartTag(root.findFocus())))restoreSmartFocus(renderEpoch);}}
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            userAt=SystemClock.elapsedRealtime();scheduleWork();
            if(panelCare.ambient){resetIdle();scheduleWork();}
        }
        return super.dispatchTouchEvent(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int key=e.getKeyCode();
        if(e.getAction()==KeyEvent.ACTION_UP&&key==moveConsumedKey){moveConsumedKey=-1;return true;}
        if(movingFavorite>=0&&screen.equals("home")&&isMoveKey(key)){
            if(e.getAction()==KeyEvent.ACTION_DOWN){
                moveConsumedKey=key;userAt=SystemClock.elapsedRealtime();scheduleWork();
                if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
                    int position=DockOrder.indexOf(movingOrder,movingFavorite);
                    int target=Math.max(0,Math.min(favoriteCount()-1,position+(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1)));
                    String next=DockOrder.moveTo(movingOrder,movingFavorite,target);
                    if(!next.equals(movingOrder)){movingOrder=next;render();}
                }else if(e.getRepeatCount()==0){
                    if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE)finishMove(false);
                    else if(key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)finishMove(true);
                }
            }
            return true;
        }
        if(e.getAction()==KeyEvent.ACTION_DOWN){
            boolean nav=e.getKeyCode()==KeyEvent.KEYCODE_DPAD_UP||e.getKeyCode()==KeyEvent.KEYCODE_DPAD_DOWN||e.getKeyCode()==KeyEvent.KEYCODE_DPAD_LEFT||e.getKeyCode()==KeyEvent.KEYCODE_DPAD_RIGHT||e.getKeyCode()==KeyEvent.KEYCODE_DPAD_CENTER||e.getKeyCode()==KeyEvent.KEYCODE_ENTER||e.getKeyCode()==KeyEvent.KEYCODE_BACK;
            userAt=SystemClock.elapsedRealtime();scheduleWork();
            if(panelCare.ambient&&nav){resetIdle();scheduleWork();if(dock!=null&&dock.getChildCount()>0)dock.getChildAt(0).requestFocus();return true;}
            if(panelCare.ambient||panelCare.dimmed||panelCare.standbyRequested){resetIdle();scheduleWork();}
        }return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){if(movingFavorite>=0){finishMove(false);return;}if(screen.startsWith("room:")||screen.equals("lights")||screen.equals("climate"))go("house");else if(!screen.equals("home"))go("home");else if(!panelCare.ambient){userAt=SystemClock.elapsedRealtime()-idleHide()*60000L;applyIdle();scheduleWork();}}
    private void go(String s){if(isSmartScreen(s)&&!s.equals(screen)&&!(s.equals("house")&&isSmartScreen(screen)))smartFocus.clear(s);if(s.equals("settings")&&!screen.equals("settings")){settingsSection=0;settingsFocus="section:0";settingsY=0;}screen=s;if(s.equals("house")&&yandexEnabled())refreshYandex();if((s.equals("house")||s.equals("lights")||s.equals("climate"))&&haEnabled())loadHaRooms(false);userAt=SystemClock.elapsedRealtime();scheduleWork();panelCare.reset();render();}
    int u(float n){return Math.max(1,Math.round(n*scale));}
    private TextView label(String t,float size,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(size));v.setTextColor(0xfff2f4f8);v.setGravity(Gravity.CENTER_VERTICAL);v.setFontFeatureSettings("kern");if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private LinearLayout column(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.VERTICAL);return r;}
    private GradientDrawable surface(boolean focused,int radius){int opacity=prefs.getInt("opacity",75);GradientDrawable d=new GradientDrawable();d.setColor(Color.argb(Math.round(2.55f*opacity),26,32,43));d.setCornerRadius(u(radius));d.setStroke(u(focused?3:1),focused?0xfff0f3f7:0x36ffffff);return d;}
    private android.graphics.drawable.StateListDrawable focusBackground(GradientDrawable active, GradientDrawable normal){
        android.graphics.drawable.StateListDrawable state=new android.graphics.drawable.StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused},active);
        state.addState(new int[0],normal);
        return state;
    }
    private void focus(View v,int radius,Runnable action){v.setFocusable(true);v.setClickable(true);v.setBackground(focusBackground(surface(true,radius),surface(false,radius)));v.setOnFocusChangeListener((x,f)->{if(f&&screen.equals("settings")&&x.getTag() instanceof String&&((String)x.getTag()).startsWith("setting:"))settingsFocus=(String)x.getTag();if(f)rememberSmartFocus(x);});v.setOnClickListener(x->{if(screen.equals("settings")&&x.getTag() instanceof String&&((String)x.getTag()).startsWith("setting:"))settingsFocus=(String)x.getTag();rememberSmartFocus(x);action.run();});}
    private void addWeight(LinearLayout parent,View child,int height,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,height,1);lp.leftMargin=u(gap);lp.rightMargin=u(gap);parent.addView(child,lp);}
    private void pushSpace(LinearLayout l){l.addView(new View(this),new LinearLayout.LayoutParams(-1,0,1));}
    private void spacer(LinearLayout l,int height){l.addView(new View(this),new LinearLayout.LayoutParams(-1,u(height)));}
    private static boolean isSmartScreen(String s){return "house".equals(s)||"lights".equals(s)||"climate".equals(s)||s.startsWith("room:");}
    private static boolean isSmartTag(View view){return view.getTag() instanceof String&&((String)view.getTag()).startsWith("smart:");}
    private void rememberSmartFocus(View view){
        if(!smartRendering&&isSmartScreen(screen)&&isSmartTag(view)&&smartViews.get((String)view.getTag())==view)
            smartFocus.remember(screen,(String)view.getTag());
    }
    private <T extends View> T smartView(T view,String key,boolean primary){
        String tag="smart:"+key;view.setTag(tag);view.setFocusableInTouchMode(true);smartViews.put(tag,view);
        if(primary&&smartPreferred==null)smartPreferred=tag;
        return view;
    }
    private void restoreSmartFocus(int epoch){
        if(!isSmartScreen(screen)||smartViews.isEmpty())return;
        String page=screen,remembered=smartFocus.selection(page);
        String tag=smartFocus.target(page,smartViews.keySet(),smartPreferred);
        View target=smartViews.get(tag);
        if(target==null)return;
        ScrollView scroll=smartScroll;int y=smartFocus.scroll(page);
        boolean wasRendering=smartRendering;smartRendering=true;
        target.requestFocus();smartRendering=wasRendering;
        target.post(()->{
            if(epoch!=renderEpoch||!page.equals(screen)||!Objects.equals(remembered,smartFocus.selection(page)))return;
            boolean old=smartRendering;smartRendering=true;
            if(scroll!=null&&scroll==smartScroll)scroll.scrollTo(0,y);
            target.requestFocus();
            Rect rect=new Rect();target.getDrawingRect(rect);target.requestRectangleOnScreen(rect,true);
            smartRendering=old;
        });
    }
    private void render(){
        if(body==null)return;
        if(smartRenderedScreen!=null&&smartScroll!=null)smartFocus.rememberScroll(smartRenderedScreen,smartScroll.getScrollY());
        smartRendering=true;smartViews.clear();smartPreferred=null;smartScroll=null;smartRenderedScreen=null;
        if(dockMenu!=null){dockMenu.dismiss();dockMenu=null;}
        if(screen.equals("settings")&&settingsScroll!=null){settingsY=settingsScroll.getScrollY();View focused=root.findFocus();if(focused!=null&&focused.getTag() instanceof String){String tag=(String)focused.getTag();if(tag.startsWith("setting:")||tag.startsWith("section:"))settingsFocus=tag;}}
        String restoreFocus=settingsFocus;int restoreY=settingsY;int epoch=++renderEpoch;appIcons.getQueue().clear();
        settingsPanel=null;visibleSettingsSection=-1;firstSetting=null;
        Arrays.fill(settingsPanes,null);Arrays.fill(sectionButtons,null);
        settingsScroll=null;remoteStatus=null;updateChip=null;
        body.removeAllViews();live.clear();wallInfo=null;clock=null;date=null;weather=null;weatherDesc=null;connection=null;header=null;dock=null;quick=null;netIcon=null;networkButtons=null;weatherCredit=null;
        body.setPadding(u(42),u(35),u(42),u(35));
        root.setBackgroundColor(0xff172335);shade.setBackground(screen.equals("home")?homeShade():new android.graphics.drawable.ColorDrawable(screen.equals("settings")?0x380b1320:0x900b1320));
        if(screen.equals("home"))renderHome();
        else if(screen.equals("house"))renderHouse();
        else if(screen.equals("apps"))renderApps();
        else if(screen.equals("settings"))renderSettings();
        else if(screen.startsWith("room:"))renderRoom(Integer.parseInt(screen.substring(5)));
        else if(screen.equals("lights")||screen.equals("climate"))renderQuick(screen);
        if(epoch!=renderEpoch)return;
        refreshClock();refreshLive();checkWallpaper();restoreIdlePresentation();scheduleWork();
        if(isSmartScreen(screen)){smartRenderedScreen=screen;restoreSmartFocus(epoch);}
        smartRendering=false;
        if(screen.equals("settings")&&settingsScroll!=null){
            ScrollView scroll=settingsScroll;
            SettingsPane active=visibleSettingsSection<0?null:settingsPanes[visibleSettingsSection];
            View saved="first-option".equals(restoreFocus)?firstSetting:restoreFocus.startsWith("setting:")&&active!=null?active.content.findViewWithTag(restoreFocus):body.findViewWithTag(restoreFocus);
            View target=saved==null?body.findViewWithTag("section:"+settingsSection):saved;
            if(target!=null)target.requestFocus();
            scroll.post(()->{if(epoch!=renderEpoch||scroll!=settingsScroll)return;
                scroll.scrollTo(0,restoreY);
                if(target!=null){target.requestFocus();if(target.getTag() instanceof String&&((String)target.getTag()).startsWith("setting:")){Rect rect=new Rect();target.getDrawingRect(rect);target.requestRectangleOnScreen(rect,true);}}
            });
        }
    }
    private LinearLayout tile(String icon,String title,String desc,Runnable action,boolean large){
        LinearLayout l=column();l.setGravity(Gravity.CENTER);l.setPadding(u(10),u(8),u(10),u(8));
        Icons image=new Icons(this,icon);l.addView(image,new LinearLayout.LayoutParams(u(large?62:46),u(large?62:46)));
        TextView t=label(title,large?25:22,true);t.setGravity(Gravity.CENTER);t.setMaxLines(2);l.addView(t,new LinearLayout.LayoutParams(-1,-2));
        if(desc!=null){TextView d=label(desc,17,false);d.setGravity(Gravity.CENTER);d.setTag("description");d.setTextColor(0xffc6cfdc);l.addView(d,new LinearLayout.LayoutParams(-1,-2));}
        focus(l,24,action);return l;
    }
    private int gridColumns(){return television?5:3;}
    private int bannerHeight(){
        int width=root.getWidth()>0?root.getWidth():getResources().getDisplayMetrics().widthPixels;
        int available=width-body.getPaddingLeft()-body.getPaddingRight()-gridColumns()*2*u(6);
        return Math.max(u(38),Math.round((available/(float)gridColumns()-2*u(5))*9f/16f));
    }
    private int bannerTileHeight(boolean details){return bannerHeight()+u(details?84:52);}
    private GradientDrawable bannerSurface(int color){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(u(15));return bg;
    }
    private TextView bannerText(String title,int min,int max,int height){
        TextView text=label(title,max,true);text.setGravity(Gravity.CENTER);text.setMaxLines(2);
        text.setIncludeFontPadding(false);text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.setAutoSizeTextTypeUniformWithConfiguration(u(min),Math.max(u(min)+1,u(max)),1,TypedValue.COMPLEX_UNIT_PX);
        text.setLayoutParams(new LinearLayout.LayoutParams(-1,u(height)));return text;
    }
    private LinearLayout bannerTile(String icon,String title,String desc,Runnable action){
        LinearLayout l=column();l.setGravity(Gravity.CENTER);l.setPadding(u(5),u(5),u(5),u(5));
        FrameLayout artwork=new FrameLayout(this);artwork.setBackground(bannerSurface(0xff303c52));artwork.setClipToOutline(true);
        int h=bannerHeight(),edge=Math.min(u(64),Math.max(u(24),h/2));
        Icons image=new Icons(this,icon);artwork.addView(image,new FrameLayout.LayoutParams(edge,edge,Gravity.CENTER));
        l.addView(artwork,new LinearLayout.LayoutParams(-1,h));
        l.addView(bannerText(title,12,22,42));
        if(desc!=null){TextView value=bannerText(desc,10,16,30);value.setTag("description");value.setTextColor(0xffc6cfdc);l.addView(value);}
        focus(l,20,action);l.setContentDescription(title+(desc==null?"":" · "+desc));return l;
    }
    private void setAppBanner(LinearLayout card,App app){
        FrameLayout frame=(FrameLayout)card.getChildAt(0);ImageView target=new ImageView(this);target.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(target,new FrameLayout.LayoutParams(-1,-1));target.setVisibility(View.INVISIBLE);
        String key="banner:"+app.pkg+":"+app.info.activityInfo.name;
        Bitmap cached=iconCache.get(key);
        if(cached!=null){frame.getChildAt(0).setVisibility(View.INVISIBLE);target.setImageBitmap(cached);target.setVisibility(View.VISIBLE);return;}
        int epoch=renderEpoch,generation=iconGeneration;PackageManager pm=getPackageManager();
        appIcons.execute(()->{
            if(epoch!=renderEpoch||generation!=iconGeneration)return;
            Bitmap bitmap=iconCache.get(key);
            if(bitmap==null)try{
                android.graphics.drawable.Drawable art=app.info.activityInfo.loadBanner(pm);
                if(art==null)art=pm.getApplicationBanner(app.info.activityInfo.applicationInfo);
                boolean banner=art!=null&&art.getIntrinsicHeight()>0&&art.getIntrinsicWidth()/(float)art.getIntrinsicHeight()>=1.35f;
                if(!banner)art=app.info.loadIcon(pm);if(art==null)return;
                int width=320,height=180,limitW=banner?width:112,limitH=banner?height:112;
                int iw=Math.max(1,art.getIntrinsicWidth()),ih=Math.max(1,art.getIntrinsicHeight());
                float factor=Math.min(limitW/(float)iw,limitH/(float)ih);
                int w=Math.max(1,Math.round(iw*factor)),h=Math.max(1,Math.round(ih*factor));
                bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                art.setBounds((width-w)/2,(height-h)/2,(width-w)/2+w,(height-h)/2+h);art.draw(new Canvas(bitmap));
                synchronized(iconCache){if(generation==iconGeneration)iconCache.put(key,bitmap);}
            }catch(RuntimeException ignored){return;}
            Bitmap result=bitmap;ui.post(()->{if(epoch==renderEpoch&&generation==iconGeneration&&!isDestroyed()&&target.isAttachedToWindow()){
                // Hide the vector placeholder but keep the neutral fallback background.
                frame.getChildAt(0).setVisibility(View.INVISIBLE);target.setImageBitmap(result);target.setVisibility(View.VISIBLE);
            }});
        });
    }
    private String roomIcon(String name){
        String n=name.toLowerCase(ru);
        if(n.contains("сценар"))return "star";if(n.contains("гостин"))return "sofa";if(n.contains("спаль")||n.contains("детск"))return "bed";
        if(n.contains("кух"))return "kitchen";if(n.contains("ванн")||n.contains("туал")||n.contains("сануз"))return "bath";return "home";
    }
    private void finishBannerRow(LinearLayout list,LinearLayout row,int count,boolean details){
        final View first=row.getChildAt(0),last=row.getChildAt(count-1);
        first.setOnKeyListener((v,key,event)->{if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&(first!=last||key!=KeyEvent.KEYCODE_DPAD_RIGHT))return false;if(event.getAction()==KeyEvent.ACTION_DOWN)last.requestFocus();return true;});
        if(first!=last)last.setOnKeyListener((v,key,event)->{if(key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;if(event.getAction()==KeyEvent.ACTION_DOWN)first.requestFocus();return true;});
        for(int p=count;p<gridColumns();p++)addWeight(row,new View(this),bannerTileHeight(details),6);
        list.addView(row);spacer(list,10);
    }
    private void chipBannerStatus(LinearLayout card,String name,String value){
        TextView label=card.findViewWithTag("description");if(label!=null)updateText(label,value);
        String description=name+" · "+value;if(!description.contentEquals(card.getContentDescription()==null?"":card.getContentDescription()))card.setContentDescription(description);
    }
    private LinearLayout chip(String icon,String text,Runnable action){
        LinearLayout l=row();l.setPadding(u(17),u(8),u(17),u(8));Icons i=new Icons(this,icon);l.addView(i,new LinearLayout.LayoutParams(u(28),u(28)));TextView t=label("  "+text,19,true);l.addView(t);focus(l,24,action);return l;
    }
    private GradientDrawable homeShade(){return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xa5141825,0x15121420,0x29131623,0xec090d17});}
    private void renderHome(){
        header=row();header.setGravity(Gravity.TOP);header.setBaselineAligned(false);LinearLayout clockCol=column();
        clock=label("",70,false);clock.setTypeface(Typeface.create("sans-serif-light",0));date=label("",22,false);
        LinearLayout brand=row();ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.familynet_tv_clear);brand.addView(logo,new LinearLayout.LayoutParams(u(42),u(42)));brand.addView(label("  Nekovia TV",21,true));clockCol.addView(brand);spacer(clockCol,22);clockCol.addView(clock);clockCol.addView(date);
        header.addView(clockCol,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout wc=column();wc.setGravity(Gravity.END);
        LinearLayout controls=row();networkButtons=controls;
        controls.addView(systemButton("wifi","Wi-Fi",this::openNetworks),new LinearLayout.LayoutParams(u(50),u(46)));
        LinearLayout.LayoutParams in=new LinearLayout.LayoutParams(u(50),u(46));in.leftMargin=u(8);
        controls.addView(systemButton("source","Источник",this::openInputs),in);wc.addView(controls,new LinearLayout.LayoutParams(-2,-2));spacer(wc,22);
        LinearLayout wrow=row();Icons wi=new Icons(this,"cloud");wi.setTag("weather_icon");wrow.addView(wi,new LinearLayout.LayoutParams(u(49),u(49)));
        weather=label(" —°",70,false);weather.setTypeface(Typeface.create("sans-serif-light",0));wrow.addView(weather);wc.addView(wrow,new LinearLayout.LayoutParams(-2,-2));
        weatherDesc=label("Погода",22,false);weatherDesc.setGravity(Gravity.END);
        LinearLayout caption=row();caption.addView(weatherDesc);
        TextView credit=label("ⓘ",17,true);weatherCredit=credit;credit.setContentDescription("Прогноз Open-Meteo");
        credit.setGravity(Gravity.CENTER);focus(credit,8,this::openWeatherCredit);
        LinearLayout.LayoutParams creditBox=new LinearLayout.LayoutParams(u(27),u(27));creditBox.leftMargin=u(8);
        weatherCredit.setVisibility(View.GONE);caption.addView(weatherCredit,creditBox);wc.addView(caption,new LinearLayout.LayoutParams(-2,-2));LinearLayout.LayoutParams weatherBox=new LinearLayout.LayoutParams(u(320),-2);weatherBox.rightMargin=u(6);header.addView(wc,weatherBox);
        networkNext=0;refreshNetwork();
        body.addView(header,new LinearLayout.LayoutParams(-1,-2));pushSpace(body);
        quick=row();quick.setGravity(Gravity.END);String[] icons={"light","temp","moon"};String[] names={"Свет","Климат","Ночь"};
        if(haEnabled())for(int i=0;i<names.length;i++){final int index=i;LinearLayout c=chip(icons[i],names[i],()->{switch(index){case 0:go("lights");break;case 1:go("climate");break;case 2:runConfigured("night");break;}});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,u(61));lp.leftMargin=u(8);quick.addView(c,lp);if(i==1){TextView temp=(TextView)c.getChildAt(1);List<String> dependencies=new ArrayList<>();for(String id:allRoomDevices())if(id.startsWith("climate."))dependencies.add(id);live.add(new LiveBinding(()->dependencies,()->{String value="Климат";for(String id:dependencies){double t=ha.attrs(id).optDouble("current_temperature",Double.NaN);if(!Double.isNaN(t)){value=String.format(ru,"%.0f°",t);break;}}updateText(temp,"  "+value);}));}}
        updateChip=chip("apps","Обновить",this::downloadUpdate);quick.addView(updateChip,new LinearLayout.LayoutParams(-2,u(61)));refreshReleaseUi();
        body.addView(quick,new LinearLayout.LayoutParams(-1,-2));spacer(body,26);
        dock=row();
        int size=Math.max(75,Math.min(120,prefs.getInt("size",100)));int h=u(135*size/100f);int visible=favoriteCount();
        String order=movingOrder!=null?movingOrder:favoriteOrder();
        boolean showHome=haEnabled()||yandexEnabled();
        for(int position=0;position<visible+2;position++){
            final int index=position<visible?order.charAt(position)-'0':position==visible?DOCK_HOME:DOCK_APPS;
            boolean favorite=index<DockOrder.MAX;
            if(index==DOCK_HOME&&!showHome)continue;
            String fallback=defaultFavoriteIcon(index);
            String name=favorite?favoriteName(index):index==DOCK_HOME?"Мой дом":"Все приложения";
            String selection=favorite?prefs.getString("fav_icon_"+index,"auto"):fallback;
            App app=favorite?findApp(favoritePackage(index)):null;
            String icon=selection.equals("auto")?brandIcon(app,fallback):selection.equals("original")?fallback:selection;
            LinearLayout t=tile(icon,name,null,()->{if(movingFavorite>=0){if(index==movingFavorite)finishMove(true);return;}if(index==DOCK_HOME)go("house");else if(index==DOCK_APPS)go("apps");else launchFavorite(index);},true);
            t.setContentDescription(name);
            int iconDp=Math.round((visible>=7?46:54)*size/100f), pad=Math.round(6*size/100f);
            int padding=visible>=7?5:8;
            t.setPadding(u(padding),u(pad),u(padding),u(pad));
            t.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(u(iconDp),u(iconDp)));
            if(selection.equals("original")&&app!=null)setOriginal(t,app,iconDp);
            TextView title=(TextView)t.getChildAt(1);
            title.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(22));title.setMaxLines(2);title.setIncludeFontPadding(false);
            int min=u(10), max=Math.max(min+1,u(22));
            title.setAutoSizeTextTypeUniformWithConfiguration(min,max,1,TypedValue.COMPLEX_UNIT_PX);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(favorite)t.setOnLongClickListener(v->{if(movingFavorite<0)favoriteMenu(v,index);return true;});
            if(index==DOCK_APPS)t.setOnLongClickListener(v->{if(movingFavorite<0)go("settings");return true;});
            t.setTag("dock:"+index);t.setBackground(focusBackground(dockFocusSurface(icon,index==movingFavorite),surface(false,20)));t.setOnFocusChangeListener((v,f)->{if(f)dockFocus=index;});
            addWeight(dock,t,h,visible>=7?4:6);
        }
        if(movingFavorite>=0){
            TextView guidance=label("←  →  Переместить    ·    OK  Сохранить    ·    Назад  Отмена",16,false);
            guidance.setPadding(u(6),0,0,u(5));
            body.addView(guidance,new LinearLayout.LayoutParams(-1,-2));
        }
        body.addView(dock,new LinearLayout.LayoutParams(-1,-2));
        if(!panelCare.ambient){View last=dock.findViewWithTag("dock:"+dockFocus);if(last!=null)last.requestFocus();else if(dock.getChildCount()>0)dock.getChildAt(0).requestFocus();}
    }
    private GradientDrawable dockFocusSurface(String icon,boolean dragging){
        int color=dragging?0xff59472a:icon.equals("yt")?0xff54283e:0xff33304e;
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(u(20));d.setStroke(u(3),dragging?0xffffd78d:0xfff3e5ff);return d;
    }
    private LinearLayout systemButton(String icon,String name,Runnable action){
        LinearLayout b=row();b.setGravity(Gravity.CENTER);Icons i=new Icons(this,icon);
        if(icon.equals("wifi"))netIcon=i;
        b.addView(i,new LinearLayout.LayoutParams(u(26),u(26)));b.setContentDescription(name);focus(b,14,action);return b;
    }
    private void refreshNetwork(){
        long now=SystemClock.elapsedRealtime();if(netIcon==null||now<networkNext)return;networkNext=now+12000;
        String kind="wifi-off", description="Wi-Fi не подключён";
        try{
            ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            WifiManager wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            Network n=cm.getActiveNetwork();NetworkCapabilities cap=n==null?null:cm.getNetworkCapabilities(n);
            if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)){kind="ethernet";description="Ethernet подключён";}
            else {
                if(cap==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    for(Network candidate:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(candidate);if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){cap=c;break;}}
                }
                if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    WifiInfo wi=Build.VERSION.SDK_INT>=29&&cap.getTransportInfo() instanceof WifiInfo?(WifiInfo)cap.getTransportInfo():wifi.getConnectionInfo();
                    int strength=wi==null?1:Math.max(1,WifiManager.calculateSignalLevel(wi.getRssi(),4)+1);
                    kind="wifi"+strength;description="Wi-Fi: "+strength+" из 4";
                    if(!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)){kind+="!";description+=" · без интернета";}
                }
            }
        }catch(RuntimeException ignored){}
        netIcon.setKind(kind);if(netIcon.getParent() instanceof View){View parent=(View)netIcon.getParent();if(!description.contentEquals(parent.getContentDescription()==null?"":parent.getContentDescription()))parent.setContentDescription(description);}
    }
    private void openNetworks(){
        try{startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}
        catch(RuntimeException e){try{startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}catch(RuntimeException ignored){toast("Откройте настройки сети телевизора");}}
    }
    private void openInputs(){
        List<TvInputInfo> inputs=new ArrayList<>();List<String> names=new ArrayList<>();
        try{
            TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);
            if(manager!=null)for(TvInputInfo item:manager.getTvInputList()){
                if(item.getParentId()!=null||item.isHidden(this))continue;
                if(!item.isPassthroughInput()&&item.getType()!=TvInputInfo.TYPE_TUNER)continue;
                CharSequence custom=item.loadCustomLabel(this);
                names.add(custom==null?item.loadLabel(this).toString():custom.toString());inputs.add(item);
            }
        }catch(RuntimeException ignored){}
        if(inputs.isEmpty()){toast("Эта прошивка не передаёт список входов. Используйте кнопку «Источник» на пульте.");return;}
        launcherDialog().setTitle("Источник сигнала").setItems(names.toArray(new String[0]),(d,w)->{
            TvInputInfo item=inputs.get(w);Uri uri=item.isPassthroughInput()?TvContract.buildChannelUriForPassthroughInput(item.getId()):TvContract.buildChannelsUriForInput(item.getId());
            try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}
            catch(RuntimeException e){toast("Вход не открылся. Используйте кнопку «Источник» на пульте.");}
        }).show();
    }
    private void heading(String title){LinearLayout h=row();if(!isSmartScreen(screen)){LinearLayout back=chip("back","Назад",this::onBackPressed);if(screen.equals("settings"))back.setTag("setting:__back");h.addView(back);}TextView t=label((isSmartScreen(screen)?"":"  ")+title,36,true);h.addView(t,new LinearLayout.LayoutParams(0,-2,1));connection=label(status,18,false);h.addView(connection);body.addView(h);spacer(body,22);}
    private void renderHouse(){
        if(yandexEnabled()){renderYandexHouse();return;}
        heading("Мой дом");LinearLayout scenes=row();String[] labels={"Кино","Ночь","Выключить свет"};String[] icons={"movie","moon","light"};
        for(int i=0;i<3;i++){final int n=i;LinearLayout c=chip(icons[i],labels[i],()->{if(n==0)runConfigured("cinema");else if(n==1)runConfigured("night");else confirmLightsOff();});addWeight(scenes,smartView(c,"scene:"+n,false),u(68),5);}body.addView(scenes);spacer(body,24);
        if(!haRoomsLoaded){body.addView(label(haRoomsBusy?"Получаем комнаты…":"Комнаты не загружены",22,false));body.addView(smartView(chip("settings","Обновить комнаты",()->loadHaRooms(true)),"ha:refresh",false));return;}
        haRoomKeys=haOrderedRooms();
        if(haRoomKeys.isEmpty()){body.addView(label(haRoomsBusy?"Получаем комнаты…":"Комнаты не найдены",22,false));body.addView(smartView(chip("settings","Обновить комнаты",()->loadHaRooms(true)),"ha:refresh",false));return;}
        ScrollView scroll=new ScrollView(this);smartScroll=scroll;scroll.setFocusable(false);LinearLayout rows=column();scroll.addView(rows);
        for(int r=0;r<haRoomKeys.size();r+=gridColumns()){
            LinearLayout rr=row();int count=0;for(int j=0;j<gridColumns()&&r+j<haRoomKeys.size();j++){
                final int k=r+j;final String key=haRoomKeys.get(k);String name=roomTitle(key);
                LinearLayout t=bannerTile(roomIcon(name),name,"Нет данных",()->go("room:"+k));
                List<String> dependencies=roomDevices(key);live.add(new LiveBinding(()->dependencies,()->chipBannerStatus(t,name,roomSummary(dependencies))));
                addWeight(rr,smartView(t,"ha-room:"+key,true),bannerTileHeight(true),6);count++;
            }finishBannerRow(rows,rr,count,true);
        }
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void loadHaRooms(boolean force){
        String origin=haOrigin();
        if(!origin.equals(haRoomsOrigin)||haRoomRevision!=ha.catalogRevision){haRoomsOrigin=origin;haRoomRevision=ha.catalogRevision;haRooms.clear();haAssignments.clear();haRoomsLoaded=false;haRoomsBusy=false;}
        if(!ha.isOnline()||haRoomsBusy||(!force&&haRoomsLoaded))return;
        haRoomsBusy=true;int revision=haRoomRevision;ha.fetchRooms((rooms,assignments)->{
            if(!haEnabled()||!origin.equals(haRoomsOrigin)||revision!=ha.catalogRevision)return;haRoomsBusy=false;
            if(rooms!=null){haRooms=rooms;haAssignments=assignments;haRoomsLoaded=true;}else{haRoomsLoaded=false;if(force)toast(ha.roomsIssue.isEmpty()?"Не удалось получить комнаты HAOS":ha.roomsIssue);}
            if(screen.equals("home")||screen.equals("house")||screen.equals("lights")||screen.equals("climate")||screen.startsWith("room:")||screen.equals("settings")&&settingsSection==4)render();
        });
    }
    private String roomTitle(String key){return key.isEmpty()?"Без комнаты":haRooms.getOrDefault(key,"Комната");}
    private boolean autoHa(){return prefs.getBoolean("ha_auto_rooms",true);}
    private String roomSummary(List<String> ids){if(ids.isEmpty())return ha.isOnline()?"Нет устройств":"Нет соединения";int on=0;String temp="";for(String id:ids){if((id.startsWith("light.")||id.startsWith("switch."))&&ha.value(id).equals("on"))on++;if(id.startsWith("climate.")){double t=ha.attrs(id).optDouble("current_temperature",Double.NaN);if(!Double.isNaN(t))temp=String.format(ru,"%.0f° · ",t);}}return temp+ids.size()+" уст. · вкл. "+on;}
    private List<String> roomDevices(String key){
        ArrayList<String> ids=new ArrayList<>();
        Set<String> selected=prefs.getStringSet("ha_visible",Collections.emptySet());
        Set<String> hidden=prefs.getStringSet("ha_hidden",Collections.emptySet());
        for(String id:ha.states.keySet())if(supported(id)&&haAssignments.getOrDefault(id,"").equals(key)&&(autoHa()?!hidden.contains(id):selected.contains(id)))ids.add(id);
        ids.sort(Comparator.comparing(id->ha.name(id).toLowerCase(ru)));return ordered(ids,"ha_order_devices_"+key);
    }
    private boolean valid(String val){return val!=null&&!val.equals("unknown")&&!val.equals("unavailable")&&!val.isEmpty();}
    private boolean supported(String id){return !ha.hiddenEntities.contains(id)&&RoomCatalog.supported(id,ha.attrs(id));}
    private ArrayList<String> allRoomDevices(){LinkedHashSet<String> all=new LinkedHashSet<>();for(String key:haRooms.keySet())all.addAll(roomDevices(key));all.addAll(roomDevices(""));return new ArrayList<>(all);}
    private void renderRoom(int idx){if(yandexEnabled()){renderYandexRoom(idx);return;}if(!haRoomsLoaded){go("house");return;}if(idx<0||idx>=haRoomKeys.size()){go("house");return;}String key=haRoomKeys.get(idx);heading(roomTitle(key));List<String> ids=roomDevices(key);if(ids.isEmpty()){body.addView(label("Нет выбранных устройств",22,false));spacer(body,12);}else listDevices(ids);LinearLayout actions=row();addWeight(actions,smartView(chip("settings","Выбрать устройства",()->chooseHaEntries(key)),"ha:select",false),u(58),5);addWeight(actions,smartView(chip("settings","Порядок устройств",()->chooseOrder("ha_order_devices_"+key,roomDevices(key),ha::name)),"ha:order",false),u(58),5);body.addView(actions);}
    private void renderQuick(String which){heading(which.equals("lights")?"Освещение":"Климат");ArrayList<String> ids=new ArrayList<>();for(String id:allRoomDevices())if(which.equals("lights")?(id.startsWith("light.")||id.startsWith("switch.")):(id.startsWith("climate.")||id.startsWith("fan.")||id.startsWith("humidifier.")))ids.add(id);if(ids.isEmpty())body.addView(label("Нет привязанных устройств. Настройте комнаты.",22,false));else listDevices(ids);}
    private void listDevices(List<String> ids){
        ScrollView scroll=new ScrollView(this);smartScroll=scroll;scroll.setFocusable(false);scroll.setFillViewport(false);
        LinearLayout list=column();scroll.addView(list);LinearLayout rr=row();int count=0;
        for(String id:ids){
            String icon=id.startsWith("climate.")||id.startsWith("fan.")||id.startsWith("humidifier.")||id.startsWith("sensor.")||id.startsWith("binary_sensor.")?"temp":id.startsWith("cover.")?"door":"light";
            LinearLayout t=bannerTile(icon,ha.name(id),deviceStatus(id),()->control(id));
            TextView title=(TextView)t.getChildAt(1);
            live.add(new LiveBinding(()->Collections.singleton(id),()->{updateText(title,ha.name(id));chipBannerStatus(t,ha.name(id),deviceStatus(id));}));
            smartView(t,"ha-device:"+id,true);t.setOnLongClickListener(v->{rememberSmartFocus(v);controlAdvanced(id);return true;});
            addWeight(rr,t,bannerTileHeight(true),6);if(++count==gridColumns()){finishBannerRow(list,rr,count,true);rr=row();count=0;}
        }
        if(count>0)finishBannerRow(list,rr,count,true);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private String deviceStatus(String id){String s=ha.value(id);if(!valid(s))return "Недоступно";if(id.startsWith("climate.")){double t=ha.attrs(id).optDouble("temperature",Double.NaN);return (s.equals("off")?"Выкл.":s)+(Double.isNaN(t)?"":" · "+String.format(ru,"%.0f°",t));}
        if(id.startsWith("sensor."))return s+" "+ha.attrs(id).optString("unit_of_measurement","");if(id.startsWith("light.")&&s.equals("on")&&LightControls.haBrightness(ha.attrs(id))&&!ha.attrs(id).isNull("brightness")&&ha.attrs(id).has("brightness"))return "Включено · "+LightControls.brightnessPercent(ha.attrs(id))+"%";if(s.equals("on"))return "Включено";if(s.equals("off"))return "Выключено";if(s.equals("open"))return "Открыто";if(s.equals("closed"))return "Закрыто";return s;}
    private void control(String id){if(!ha.isOnline()||!valid(ha.value(id))){toast("Устройство недоступно");return;}String domain=id.split("\\.")[0];
        if(domain.equals("light")||domain.equals("switch")||domain.equals("fan")||domain.equals("humidifier"))ha.service(domain,ha.value(id).equals("on")?"turn_off":"turn_on",id,null);
        else if(!domain.equals("sensor")&&!domain.equals("binary_sensor"))controlAdvanced(id);}
    private void controlAdvanced(String id){if(!ha.isOnline()||!valid(ha.value(id))){toast("Устройство недоступно");return;}String domain=id.split("\\.")[0];
        if(domain.equals("sensor")||domain.equals("binary_sensor")){toast(deviceStatus(id));return;}
        if(domain.equals("cover")){launcherDialog().setTitle(ha.name(id)).setItems(new String[]{"Открыть","Закрыть","Остановить"},(d,w)->ha.service(domain,new String[]{"open_cover","close_cover","stop_cover"}[w],id,null)).show();return;}
        if(domain.equals("climate")){JSONObject attr=ha.attrs(id);ArrayList<String> opts=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();JSONArray modes=attr.optJSONArray("hvac_modes");if(modes!=null)for(int i=0;i<modes.length();i++){String mode=modes.optString(i);opts.add("Режим: "+mode);actions.add(()->ha.service("climate","set_hvac_mode",id,json("hvac_mode",mode)));}
            double now=attr.optDouble("temperature",Double.NaN),min=attr.optDouble("min_temp",16),max=attr.optDouble("max_temp",30),step=attr.optDouble("target_temp_step",1);if(!Double.isNaN(now)&&step>0){for(int n=-1;n<=1;n+=2){double next=now+step*n;if(next>=min&&next<=max){opts.add(String.format(ru,"Температура %.1f°",next));actions.add(()->ha.service("climate","set_temperature",id,json("temperature",next)));}}}if(opts.isEmpty()){toast("Устройство не предоставляет регулировку");return;}launcherDialog().setTitle(ha.name(id)).setItems(opts.toArray(new String[0]),(d,w)->actions.get(w).run()).show();return;}
        if(domain.equals("light")){showHaLightMenu(id);return;}
        launcherDialog().setTitle(ha.name(id)).setItems(new String[]{"Включить","Выключить"},(d,w)->ha.service(domain,w==0?"turn_on":"turn_off",id,null)).show();
    }
    private void showActions(String title,List<String> names,List<Runnable> actions){
        if(names.isEmpty()){toast("Устройство не предоставляет управление");return;}
        launcherDialog().setTitle(title).setItems(names.toArray(new String[0]),(dialog,index)->actions.get(index).run()).setNegativeButton("Закрыть",null).show();
    }
    private void showHaLightMenu(String id){
        JSONObject attrs=ha.attrs(id);ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        names.add("Включить");actions.add(()->ha.service("light","turn_on",id,null));
        names.add("Выключить");actions.add(()->ha.service("light","turn_off",id,null));
        int brightness=LightControls.brightnessPercent(attrs);
        if(LightControls.haBrightness(attrs)){
            names.add("Яркость · "+brightness+"%");actions.add(()->levelPicker("Яркость · "+ha.name(id),1,100,1,brightness,"%",value->ha.service("light","turn_on",id,json("brightness_pct",Math.round(value)))));
        }
        if(LightControls.haColor(attrs)){
            JSONArray hs=attrs.optJSONArray("hs_color");float[] hsv={0,0,brightness/100f};
            if(hs!=null&&hs.length()>=2){hsv[0]=(float)hs.optDouble(0,0);hsv[1]=(float)(hs.optDouble(1,0)/100);}
            else {JSONArray rgb=attrs.optJSONArray("rgb_color");if(rgb!=null&&rgb.length()>=3)Color.RGBToHSV(rgb.optInt(0),rgb.optInt(1),rgb.optInt(2),hsv);}
            names.add("Цвет");actions.add(()->colorPicker(ha.name(id),Math.round(hsv[0]),Math.round(hsv[1]*100),brightness,(h,s,v)->{
                int rgb=Color.HSVToColor(new float[]{h,s/100f,1f});
                JSONObject data=json("rgb_color",new JSONArray().put(Color.red(rgb)).put(Color.green(rgb)).put(Color.blue(rgb)));
                if(LightControls.haBrightness(attrs))try{data.put("brightness_pct",v);}catch(JSONException ignored){}
                ha.service("light","turn_on",id,data);
            }));
        }
        if(LightControls.haTemperature(attrs)){
            int min=LightControls.minKelvin(attrs),max=LightControls.maxKelvin(attrs),current=attrs.optInt("color_temp_kelvin",(min+max)/2);
            names.add("Температура белого · "+current+" K");actions.add(()->levelPicker("Температура белого · "+ha.name(id),min,max,100,current," K",value->ha.service("light","turn_on",id,json("color_temp_kelvin",Math.round(value)))));
        }
        JSONArray effects=attrs.optJSONArray("effect_list");if(effects!=null&&effects.length()>0){
            String[] options=new String[effects.length()];for(int i=0;i<options.length;i++)options[i]=effects.optString(i);
            names.add("Эффект");actions.add(()->launcherDialog().setTitle("Эффект · "+ha.name(id)).setItems(options,(dialog,index)->ha.service("light","turn_on",id,json("effect",options[index]))).setNegativeButton("Отмена",null).show());
        }
        showActions(ha.name(id),names,actions);
    }
    private void levelPicker(String title,double min,double max,double step,double current,String unit,java.util.function.DoubleConsumer send){
        if(!Double.isFinite(min)||!Double.isFinite(max)||!Double.isFinite(step)||max<min||step<=0){toast("Диапазон не поддерживается");return;}
        if(!Double.isFinite(current))current=(min+max)/2;
        final double quantum=step*Math.max(1,Math.ceil((max-min)/step/1000));
        final int steps=Math.max(0,(int)Math.ceil((max-min)/quantum));
        LinearLayout panel=column();panel.setPadding(u(24),u(12),u(24),u(8));
        TextView value=label("",25,true);value.setGravity(Gravity.CENTER);panel.addView(value);
        SeekBar slider=new SeekBar(this);slider.setMax(steps);slider.setKeyProgressIncrement(1);slider.setProgress(Math.max(0,Math.min(steps,(int)Math.round((current-min)/quantum))));slider.setFocusable(true);
        panel.addView(slider,new LinearLayout.LayoutParams(-1,u(54)));
        Runnable display=()->value.setText(LightControls.pretty(Math.min(max,min+slider.getProgress()*quantum))+unit);
        display.run();slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){display.run();}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        AlertDialog dialog=launcherDialog().setTitle(title).setView(panel).setNegativeButton("Отмена",null).setPositiveButton("Применить",(dlg,which)->send.accept(Math.min(max,min+slider.getProgress()*quantum))).create();dialog.show();slider.requestFocus();
    }
    private interface HsvAction{void send(int hue,int saturation,int brightness);}
    private SeekBar colorSlider(LinearLayout panel,TextView value,int max,int progress){
        panel.addView(value);SeekBar slider=new SeekBar(this);slider.setMax(max);slider.setProgress(Math.max(0,Math.min(max,progress)));slider.setKeyProgressIncrement(max>100?5:1);slider.setFocusable(true);panel.addView(slider,new LinearLayout.LayoutParams(-1,u(40)));return slider;
    }
    private void colorPicker(String title,int hue,int saturation,int brightness,HsvAction send){
        LinearLayout panel=column();panel.setPadding(u(20),u(10),u(20),u(6));
        View preview=new View(this);panel.addView(preview,new LinearLayout.LayoutParams(-1,u(42)));spacer(panel,6);
        TextView hueLabel=label("",18,true),satLabel=label("",18,true),brightnessLabel=label("",18,true);
        SeekBar h=colorSlider(panel,hueLabel,359,hue),s=colorSlider(panel,satLabel,100,saturation),v=colorSlider(panel,brightnessLabel,99,brightness-1);
        Runnable update=()->{int color=Color.HSVToColor(new float[]{h.getProgress(),s.getProgress()/100f,(v.getProgress()+1)/100f});
            preview.setBackground(bannerSurface(color));hueLabel.setText("Оттенок "+h.getProgress()+"°");satLabel.setText("Насыщенность "+s.getProgress()+"%");brightnessLabel.setText("Яркость "+(v.getProgress()+1)+"%");
        };
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar x,int p,boolean user){update.run();}public void onStartTrackingTouch(SeekBar x){}public void onStopTrackingTouch(SeekBar x){}};
        h.setOnSeekBarChangeListener(listener);s.setOnSeekBarChangeListener(listener);v.setOnSeekBarChangeListener(listener);
        LinearLayout palette=row();int[] hues={0,30,60,120,180,240,285,0};String[] colors={"Красный","Оранжевый","Жёлтый","Зелёный","Бирюзовый","Синий","Фиолетовый","Белый"};
        for(int i=0;i<hues.length;i++){final int index=i,sat=i==hues.length-1?0:100;int color=Color.HSVToColor(new float[]{hues[i],sat/100f,1f});
            View swatch=new View(this);swatch.setContentDescription(colors[i]);swatch.setFocusable(true);swatch.setClickable(true);
            GradientDrawable focused=bannerSurface(color);focused.setStroke(u(3),Color.WHITE);
            swatch.setBackground(focusBackground(focused,bannerSurface(color)));
            swatch.setOnClickListener(x->{h.setProgress(hues[index]);s.setProgress(sat);update.run();});addWeight(palette,swatch,u(34),3);
        }panel.addView(palette);update.run();
        AlertDialog dialog=launcherDialog().setTitle("Цвет · "+title).setView(panel).setNegativeButton("Отмена",null).setPositiveButton("Применить",(dlg,which)->send.send(h.getProgress(),s.getProgress(),v.getProgress()+1)).create();dialog.show();h.requestFocus();
    }
    private JSONObject json(String key,Object val){try{return new JSONObject().put(key,val);}catch(Exception e){return new JSONObject();}}
    private void confirmLightsOff(){launcherDialog().setTitle("Выключить освещение?").setMessage("Только привязанные светильники и выключатели, отмеченные как освещение.").setNegativeButton("Отмена",null).setPositiveButton("Выключить",(d,w)->{String configured=prefs.getString("scene_off","");if(valid(configured)){runConfigured("off");return;}List<String> lights=new ArrayList<>();for(String id:allRoomDevices())if(id.startsWith("light."))lights.add(id);if(lights.isEmpty()){toast("Настройте сценарий выключения света");return;}for(String id:lights)if(ha.value(id).equals("on"))ha.service("light","turn_off",id,null);}).show();}
    private void runConfigured(String kind){String eid=prefs.getString("scene_"+kind,"");if(eid.startsWith("scene.")||eid.startsWith("script.")){ha.service(eid.split("\\.")[0],"turn_on",eid,null);}else toast("Привяжите сценарий в настройках HAOS");}
    private void chooseHaEntries(String key){
        if(!haRoomsLoaded){loadHaRooms(true);return;}
        ArrayList<String> ids=new ArrayList<>();for(String id:ha.states.keySet())if(supported(id)&&(key==null||key.equals(haAssignments.getOrDefault(id,""))))ids.add(id);
        ids.sort(Comparator.comparing(id->roomTitle(haAssignments.getOrDefault(id,""))+" · "+ha.name(id)));
        if(ids.isEmpty()){toast("Нет доступных устройств");return;}
        Set<String> hidden=new HashSet<>(prefs.getStringSet("ha_hidden",Collections.emptySet())),selected=new HashSet<>(prefs.getStringSet("ha_visible",Collections.emptySet()));
        String[] names=new String[ids.size()];boolean[] checked=new boolean[ids.size()];
        for(int i=0;i<ids.size();i++){String id=ids.get(i);names[i]=roomTitle(haAssignments.getOrDefault(id,""))+" · "+ha.name(id);checked[i]=autoHa()?!hidden.contains(id):selected.contains(id);}
        launcherDialog().setTitle("Показывать устройства").setMultiChoiceItems(names,checked,(d,w,on)->{
            String id=ids.get(w);if(autoHa()){if(on)hidden.remove(id);else hidden.add(id);}else{if(on)selected.add(id);else selected.remove(id);}
        }).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{prefs.edit().putStringSet("ha_hidden",hidden).putStringSet("ha_visible",selected).apply();render();}).show();
    }
    private List<String> haOrderedRooms(){
        ArrayList<String> keys=new ArrayList<>(haRooms.keySet());keys.sort(Comparator.comparing(k->haRooms.get(k).toLowerCase(ru)));if(!roomDevices("").isEmpty())keys.add("");return ordered(keys,"ha_order_rooms");
    }
    private List<String> savedOrder(String pref){
        List<String> ids=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString(pref,"[]"));for(int i=0;i<a.length();i++)ids.add(a.getString(i));}catch(Exception ignored){}return ids;
    }
    private List<String> ordered(List<String> defaults,String pref){
        List<String> result=new ArrayList<>();for(String id:savedOrder(pref))if(defaults.contains(id)&&!result.contains(id))result.add(id);for(String id:defaults)if(!result.contains(id))result.add(id);return result;
    }
    private void chooseOrder(String pref,List<String> defaults,java.util.function.Function<String,String> display){
        List<String> ids=ordered(defaults,pref);
        if(ids.size()<2){toast("Недостаточно элементов для сортировки");return;}
        String[] names=new String[ids.size()];for(int i=0;i<ids.size();i++)names[i]=(i+1)+". "+display.apply(ids.get(i));
        launcherDialog().setTitle("Порядок элементов").setItems(names,(d,w)->{
            launcherDialog().setTitle(display.apply(ids.get(w))).setItems(new String[]{"В начало","Выше","Ниже","В конец"},(dd,action)->{
                String id=ids.remove(w);int to=action==0?0:action==1?Math.max(0,w-1):action==2?Math.min(ids.size(),w+1):ids.size();ids.add(to,id);
                // Keep unavailable items' existing order so a temporary disconnect never erases preferences.
                for(String missing:savedOrder(pref))if(!ids.contains(missing))ids.add(missing);
                prefs.edit().putString(pref,new JSONArray(ids).toString()).apply();render();
            }).setNegativeButton("Отмена",null).show();
        }).setNegativeButton("Отмена",null).show();
    }
    private void addHaRoomSettings(LinearLayout l){
        option(l,"Режим комнат",autoHa()?"Автоматический":"Ручной",()->{boolean auto=!autoHa();if(!auto&&!prefs.contains("ha_visible"))prefs.edit().putStringSet("ha_visible",new HashSet<>(allRoomDevices())).apply();prefs.edit().putBoolean("ha_auto_rooms",auto).apply();render();});
        option(l,"Обновить комнаты HAOS",haRooms.size()+" комнат",()->loadHaRooms(true));
        option(l,"Выбрать устройства","Скрыть или добавить",()->chooseHaEntries(null));
        option(l,"Порядок комнат","Изменить вручную",()->chooseOrder("ha_order_rooms",haOrderedRooms(),this::roomTitle));
    }

    private static final class App {final String pkg,name,sortKey;final ResolveInfo info;App(String p,String n,ResolveInfo i,Locale locale){pkg=p;name=n;info=i;sortKey=n.toLowerCase(locale);}}
    private List<App> installed(){
        if(appsCache!=null)return appsCache;
        PackageManager pm=getPackageManager();Map<String,App> found=new LinkedHashMap<>();
        for(String cat:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for(ResolveInfo info:pm.queryIntentActivities(query,0)){
                String pkg=info.activityInfo.packageName;
                if(pkg.equals(getPackageName())||found.containsKey(pkg))continue;
                found.put(pkg,new App(pkg,info.loadLabel(pm).toString(),info,ru));
            }
        }
        ArrayList<App> sorted=new ArrayList<>(found.values());
        sorted.sort(Comparator.comparing(app->app.sortKey));
        appsByPackage=found;appsCache=Collections.unmodifiableList(sorted);
        return appsCache;
    }
    private void renderApps(){
        LinearLayout title=row();
        TextView name=label("Все приложения",36,true);
        title.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(title);spacer(body,22);
        LinearLayout list=column();ScrollView scroll=new ScrollView(this);
        scroll.setFocusable(false);scroll.addView(list);
        List<App> apps=installed();LinearLayout r=row();int cur=0;
        LinearLayout settings=bannerTile("settings","Настройки",null,()->go("settings"));
        addWeight(r,settings,bannerTileHeight(false),6);cur++;
        for(App a:apps){
            LinearLayout t=bannerTile("apps",a.name,null,()->launch(a.pkg));
            setAppBanner(t,a);
            t.setOnLongClickListener(v->{launcherDialog().setTitle(a.name).setItems(new String[]{"Закрепить в нижнем меню","О приложении"},(d,w)->{if(w==0)assignFavorite(a);else appDetails(a.pkg);}).show();return true;});
            addWeight(r,t,bannerTileHeight(false),6);cur++;
            if(cur==gridColumns()){finishBannerRow(list,r,cur,false);r=row();cur=0;}
        }
        if(cur>0)finishBannerRow(list,r,cur,false);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(!settings.requestFocus()){
            int epoch=renderEpoch;
            settings.post(()->{if("apps".equals(screen)&&epoch==renderEpoch)settings.requestFocus();});
        }
    }
    private void assignFavorite(App a){launcherDialog().setTitle("Закрепить "+a.name).setItems(favoritePositions(),(d,w)->saveFavorite(favoriteOrder().charAt(w)-'0',a)).show();}
    private void saveFavorite(int index,App a){prefs.edit().putString("fav_pkg_"+index,a.pkg).putString("fav_label_"+index,a.name).apply();toast("Добавлено в избранное");if(screen.equals("home")){dockFocus=index;render();}else if(screen.equals("settings"))render();}
    private void chooseFavorite(int index){List<App> apps=installed();if(apps.isEmpty()){toast("Нет приложений");return;}String[] labels=new String[apps.size()];for(int i=0;i<apps.size();i++)labels[i]=apps.get(i).name;launcherDialog().setTitle("Выбрать приложение").setItems(labels,(d,w)->{saveFavorite(index,apps.get(w));}).show();}
    private String favoritePackage(int n){return prefs.getString("fav_pkg_"+n,n==0?"com.google.android.youtube.tv":n==3?"app.alextran.immich":"");}
    private String favoriteName(int n){
        String[] defaults={"YouTube","Кино","ТВ","Immich"};
        return prefs.getString("fav_label_"+n,n<defaults.length?defaults[n]:"Добавить");
    }
    private String defaultFavoriteIcon(int n){
        String[] defaults={"play","movie","tv","photo"};
        return n<defaults.length?defaults[n]:n==DOCK_HOME?"home":"apps";
    }
    private void launchFavorite(int n){String pkg=favoritePackage(n);if(pkg.isEmpty()||!launch(pkg))chooseFavorite(n);}
    private App findApp(String pkg){if(pkg.isEmpty())return null;installed();return appsByPackage.get(pkg);}
    private String brandIcon(App a,String fallback){
        if(a==null)return fallback.equals("play")?"yt":fallback;
        String x=(a.pkg+" "+a.name).toLowerCase(ru);
        if(x.contains("youtube"))return "yt";if(x.contains("kinopoisk")||x.contains("кинопоиск"))return "kp";
        if(x.contains("wink"))return "wink";if(x.contains("okko"))return "okko";
        if(x.contains(" ivi")||x.contains(".ivi")||x.contains("иви"))return "ivi";
        if(x.contains("vkvideo")||x.contains("vk видео"))return "vk";
        if(x.contains("anixart"))return "anixart";
        if(x.contains("byebyedpi"))return "byebyedpi";
        if(x.contains("tivimate"))return "tivimate";
        if(x.contains("seena"))return "seena";
        if(x.contains(".lift")||a.name.equalsIgnoreCase("Lift"))return "lift";
        if(a.name.equalsIgnoreCase("Anime"))return "anime";
        if(x.contains("immich"))return "photo";return fallback;
    }
    private void setOriginal(LinearLayout tile,App app,int size){
        final Icons target=(Icons)tile.getChildAt(0);
        target.setLayoutParams(new LinearLayout.LayoutParams(u(size),u(size)));
        final int edge=Math.max(40,Math.min(192,u(size)*2));
        final String key=app.pkg+":"+app.info.activityInfo.name+":"+edge;
        Bitmap cached=iconCache.get(key);
        if(cached!=null){target.setOriginal(cached);return;}
        final int epoch=renderEpoch,generation=iconGeneration;
        final PackageManager pm=getPackageManager();
        appIcons.execute(()->{
            if(epoch!=renderEpoch||generation!=iconGeneration)return;
            Bitmap image=iconCache.get(key);
            if(image==null){
                try{
                    android.graphics.drawable.Drawable drawable=app.info.loadIcon(pm);
                    if(drawable==null)return;
                    image=Bitmap.createBitmap(edge,edge,Bitmap.Config.ARGB_8888);
                    int iw=Math.max(1,drawable.getIntrinsicWidth()),ih=Math.max(1,drawable.getIntrinsicHeight());
                    int w=edge,h=edge;
                    if(iw>ih)h=Math.max(1,Math.round(edge*(float)ih/iw));
                    else if(ih>iw)w=Math.max(1,Math.round(edge*(float)iw/ih));
                    int left=(edge-w)/2,top=(edge-h)/2;
                    drawable.setBounds(left,top,left+w,top+h);drawable.draw(new Canvas(image));
                    synchronized(iconCache){if(generation==iconGeneration)iconCache.put(key,image);}
                }catch(RuntimeException ignored){return;}
            }
            final Bitmap result=image;
            ui.post(()->{if(epoch==renderEpoch&&generation==iconGeneration&&!isDestroyed()&&target.isAttachedToWindow())target.setOriginal(result);});
        });
    }
    private void appDetails(String pkg){if(pkg.isEmpty()){toast("Сначала выберите приложение");return;}
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",pkg,null)));}
        catch(RuntimeException e){toast("Экран приложения недоступен в прошивке");}}
    private void favoriteMenu(View anchor,int n){
        if(!anchor.isAttachedToWindow()||root.getWidth()<1||root.getHeight()<1)return;
        if(dockMenu!=null)dockMenu.dismiss();
        dockFocus=n;
        int[] app=new int[2],button=new int[2];root.getLocationOnScreen(app);anchor.getLocationOnScreen(button);
        int x=button[0]-app[0],y=button[1]-app[1];
        float density=getResources().getDisplayMetrics().density;
        int padding=u(8),gap=u(8);
        int itemHeight=television?u(52):Math.max(u(52),Math.round(42*density));
        int targetWidth=television?u(278):Math.max(u(278),Math.round(222*density));
        DockMenuPlacement geometry=DockMenuPlacement.near(root.getWidth(),root.getHeight(),x,y,anchor.getWidth(),anchor.getHeight(),targetWidth,4*itemHeight+2*padding,gap);
        LinearLayout panel=column();
        panel.setPadding(padding,padding,padding,padding);
        panel.setBackground(LauncherDialog.surface(scale));
        panel.setClipToOutline(true);
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout options=column();
        scroll.addView(options,new ScrollView.LayoutParams(-1,-2));
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,-1));

        PopupWindow popup=new PopupWindow(panel,geometry.width,geometry.height,true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(u(12));popup.setOutsideTouchable(true);popup.setOverlapAnchor(false);
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        String[] items={"Выбор приложения","Выбор иконки","Переместить","О приложении"};
        String[] glyph={"apps","photo","move","info"};
        View[] rows=new View[items.length];
        for(int i=0;i<items.length;i++){
            int action=i;
            LinearLayout option=row();
            option.setId(View.generateViewId());option.setFocusableInTouchMode(true);
            option.setPadding(u(12),0,u(10),0);
            Icons symbol=new Icons(this,glyph[i]);
            symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            option.addView(symbol,new LinearLayout.LayoutParams(u(24),u(24)));
            TextView title=label(items[i],20,true);
            if(!television)title.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.max(u(20),15*density));
            title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(u(9),0,0,0);
            option.addView(title,new LinearLayout.LayoutParams(0,-1,1));
            option.setOnFocusChangeListener((v,focused)->{
                v.setBackground(focused?dockFocusSurface("",false):null);
            });
            option.setOnClickListener(v->{
                popup.dismiss();
                ui.post(()->{switch(action){
                    case 0:chooseFavorite(n);break;
                    case 1:chooseFavoriteIcon(n);break;
                    case 2:beginMove(n);break;
                    case 3:appDetails(favoritePackage(n));break;
                    default:break;
                }});
            });
            options.addView(option,new LinearLayout.LayoutParams(-1,itemHeight));
            rows[i]=option;
        }
        for(int i=0;i<rows.length;i++){
            rows[i].setNextFocusUpId(rows[Math.max(0,i-1)].getId());
            rows[i].setNextFocusDownId(rows[Math.min(rows.length-1,i+1)].getId());
        }
        popup.setOnDismissListener(()->{
            if(dockMenu==popup)dockMenu=null;
            userAt=SystemClock.elapsedRealtime();scheduleWork();
            if(anchor.isAttachedToWindow())anchor.requestFocus();
        });
        dockMenu=popup;scheduleWork();
        popup.showAsDropDown(anchor,geometry.left-x,geometry.top-y-anchor.getHeight(),Gravity.LEFT);
        panel.post(()->{if(dockMenu==popup&&popup.isShowing())rows[0].requestFocus();});
    }
    private int favoriteCount(){return DockOrder.count(prefs.getInt("favorite_count",4));}
    private String[] favoritePositions(){return numberedPositions(favoriteCount());}
    private String[] numberedPositions(int count){String[] names=new String[count];for(int i=0;i<names.length;i++)names[i]=Integer.toString(i+1);return names;}
    private String favoriteOrder(){return DockOrder.normalized(prefs.getString("dock_order",DockOrder.DEFAULT));}
    private static boolean isMoveKey(int key){
        return key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_UP||
            key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||
            key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE;
    }
    private void beginMove(int n){
        if(favoriteCount()<2){toast("Добавьте ещё одну карточку, чтобы менять порядок");return;}
        dockFocus=n;
        String saved=favoriteOrder();
        if(!television){
            launcherDialog().setTitle("Место в нижнем меню")
                .setSingleChoiceItems(favoritePositions(),DockOrder.indexOf(saved,n),(d,w)->{
                    prefs.edit().putString("dock_order",DockOrder.moveTo(saved,n,w)).apply();
                    d.dismiss();render();
                }).setNegativeButton("Отмена",null).show();
            return;
        }
        movingFavorite=n;movingOrder=saved;userAt=SystemClock.elapsedRealtime();scheduleWork();render();
    }
    private void finishMove(boolean save){
        if(movingFavorite<0)return;
        if(save)prefs.edit().putString("dock_order",movingOrder).apply();
        dockFocus=movingFavorite;movingFavorite=-1;movingOrder=null;userAt=SystemClock.elapsedRealtime();scheduleWork();render();
    }
    private void chooseFavoriteIcon(int n){
        String[] keys={"auto","original","yt","kp","wink","okko","ivi","vk","movie","tv","photo","music","web","settings","home","apps","anixart","byebyedpi","tivimate","seena","lift","anime"};
        String[] names={"Автоматически (минималистичная)","Оригинальная иконка приложения","YouTube","Кинопоиск","Wink","Okko","Иви","VK Видео","Кино","ТВ","Фото","Музыка","Браузер","Настройки","Дом","Приложения","Anixart","ByeByeDPI","TiviMate","Seena","Lift","Anime"};
        LinearLayout page=column();ScrollView scroll=new ScrollView(this);scroll.addView(page);
        AlertDialog dialog=launcherDialog().setTitle("Иконка кнопки").setView(scroll).setNegativeButton("Отмена",null).create();
        for(int i=0;i<names.length;i++){final String key=keys[i];LinearLayout r=chip(i==0?"apps":i==1?"photo":key,names[i],()->{
            prefs.edit().putString("fav_icon_"+n,key).apply();dockFocus=n;dialog.dismiss();render();
        });page.addView(r,new LinearLayout.LayoutParams(-1,u(53)));}
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(u(550),u(570));
    }
    private boolean launch(String pkg){try{PackageManager pm=getPackageManager();Intent i=pm.getLeanbackLaunchIntentForPackage(pkg);if(i==null)i=pm.getLaunchIntentForPackage(pkg);if(i==null)return false;i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);return true;}catch(Exception e){toast("Не удалось запустить приложение");return false;}}

    private interface Accept{void set(String value);}
    private void edit(String title,String hint,String value,boolean secret,Accept a){EditText e=new EditText(this);e.setSingleLine(!title.startsWith("Устройства"));e.setHint(hint);e.setText(value);e.setInputType(secret?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);e.setSelection(e.length());launcherDialog().setTitle(title).setView(e).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->a.set(e.getText().toString().trim())).show();}
    private TextView option(LinearLayout list,String name,String value,Runnable action){LinearLayout r=row();r.setTag("setting:"+name);r.setId(View.generateViewId());if(settingsNavId!=View.NO_ID)r.setNextFocusLeftId(settingsNavId);r.setPadding(u(20),u(9),u(20),u(9));TextView title=label(name,23,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);r.addView(title,new LinearLayout.LayoutParams(0,-2,56));TextView text=label(value+"  ›",19,false);text.setMaxLines(2);text.setEllipsize(android.text.TextUtils.TruncateAt.END);text.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(0,-2,44);vp.leftMargin=u(12);r.addView(text,vp);focus(r,17,action);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,u(66));lp.leftMargin=u(3);lp.rightMargin=u(3);lp.topMargin=u(3);lp.bottomMargin=u(4);list.addView(r,lp);return text;}
    private void chooseInt(String name,String key,int[] values,String unit,int def){String[] str=new String[values.length];for(int i=0;i<values.length;i++)str[i]=values[i]+unit;launcherDialog().setTitle(name).setItems(str,(d,w)->{prefs.edit().putInt(key,values[w]).apply();render();}).show();}
    private void chooseOption(LinearLayout list,String name,String key,String[] options){
        option(list,name,prefs.getString(key,options[0]),()->launcherDialog().setTitle(name).setItems(options,(d,w)->{prefs.edit().putString(key,options[w]).apply();wallKey="";wallNext=0;render();}).show());
    }
    private GradientDrawable settingsSurface(int color,int edge,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(u(radius));bg.setStroke(u(1),edge);return bg;
    }
    private void paintSettingsRail(){
        for(int i=0;i<sectionButtons.length;i++){
            View v=sectionButtons[i];if(v!=null&&v.isSelected()!=(i==settingsSection))v.setSelected(i==settingsSection);
        }
    }
    private void showSettingsSection(int section,boolean options){
        if(settingsPanel==null||!screen.equals("settings"))return;
        if(section!=settingsSection){
            settingsSection=section;settingsY=0;settingsFocus="section:"+section;
            activateSettingsPane(section);
            if(settingsScroll!=null)settingsScroll.scrollTo(0,0);
        }
        paintSettingsRail();
        if(options&&firstSetting!=null)firstSetting.requestFocus();
    }
    private void renderSettings(){
        firstSetting=null;settingsPanel=null;settingsNavId=View.NO_ID;
        LinearLayout shell=row();shell.setGravity(Gravity.TOP);shell.setBaselineAligned(false);
        shell.setPadding(u(14),u(14),u(14),u(14));
        shell.setBackground(settingsSurface(0xc9212a44,0x88dfebff,28));
        LinearLayout rail=column();rail.setPadding(u(12),u(10),u(12),u(8));
        rail.addView(label("Nekovia TV",27,true));rail.addView(label("Настройки",18,false));spacer(rail,18);
        for(int n=0;n<SETTINGS_NAMES.length;n++){
            final int section=n;boolean active=n==settingsSection;
            LinearLayout entry=row();entry.setPadding(u(10),0,u(8),0);
            entry.setId(View.generateViewId());entry.setTag("section:"+n);entry.setFocusable(true);entry.setClickable(true);
            sectionButtons[n]=entry;if(active)settingsNavId=entry.getId();
            entry.addView(new Icons(this,SETTINGS_ICONS[n]),new LinearLayout.LayoutParams(u(24),u(24)));
            TextView name=label(SETTINGS_NAMES[n],20,true);name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams title=new LinearLayout.LayoutParams(0,-2,1);title.leftMargin=u(10);entry.addView(name,title);
            android.graphics.drawable.StateListDrawable sectionStyle=new android.graphics.drawable.StateListDrawable();
            sectionStyle.addState(new int[]{android.R.attr.state_focused},settingsSurface(0xdd315c98,0xffe6f0ff,12));
            sectionStyle.addState(new int[]{android.R.attr.state_selected},settingsSurface(0xa0395f98,Color.TRANSPARENT,12));
            sectionStyle.addState(new int[0],settingsSurface(Color.TRANSPARENT,Color.TRANSPARENT,12));
            entry.setBackground(sectionStyle);entry.setSelected(active);
            entry.setOnFocusChangeListener((v,f)->{if(f)showSettingsSection(section,false);else paintSettingsRail();});
            entry.setOnClickListener(v->showSettingsSection(section,true));
            entry.setOnKeyListener((v,key,e)->{if(key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)showSettingsSection(section,true);return true;});
            LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,u(53));ep.bottomMargin=u(5);rail.addView(entry,ep);
        }
        shell.addView(rail,new LinearLayout.LayoutParams(u(260),-1));
        FrameLayout host=new FrameLayout(this);host.setPadding(u(18),u(16),u(18),u(10));
        host.setBackground(settingsSurface(0xc5162037,0x37bbd2f3,20));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(0,-1,1);pp.leftMargin=u(8);shell.addView(host,pp);
        settingsPanel=host;
        activateSettingsPane(settingsSection);
        body.addView(shell,new LinearLayout.LayoutParams(-1,0,1));
        paintSettingsRail();
    }
    private void activateSettingsPane(int section){
        SettingsPane next=settingsPanes[section];
        if(next==null){
            settingsNavId=sectionButtons[section].getId();
            LinearLayout content=column();content.setVisibility(View.INVISIBLE);
            fillSettingsPanel(content);
            next=new SettingsPane(content,settingsScroll,firstSetting,remoteStatus,wallInfo);
            settingsPanes[section]=next;
            settingsPanel.addView(content,new FrameLayout.LayoutParams(-1,-1));
        }
        if(visibleSettingsSection>=0&&visibleSettingsSection!=section)
            settingsPanes[visibleSettingsSection].content.setVisibility(View.INVISIBLE);
        visibleSettingsSection=section;
        settingsNavId=sectionButtons[section].getId();
        settingsScroll=next.scroll;firstSetting=next.first;remoteStatus=next.update;wallInfo=next.wall;
        next.content.setVisibility(View.VISIBLE);
        if(wallInfo!=null)updateText(wallInfo,wallMenuStatus()+"  ›");
        refreshReleaseUi();
    }

    private void fillSettingsPanel(LinearLayout panel){
        firstSetting=null;remoteStatus=null;wallInfo=null;
        panel.addView(label(SETTINGS_NAMES[settingsSection],33,true));panel.addView(label(SETTINGS_HINTS[settingsSection],19,false));spacer(panel,12);
        ScrollView scroll=new ScrollView(this);settingsScroll=scroll;scroll.setFocusable(false);scroll.setClipToPadding(false);
        LinearLayout l=column();scroll.addView(l,new ScrollView.LayoutParams(-1,-2));
        switch(settingsSection){
        case 0:
        option(l,"Количество карточек избранного",String.valueOf(favoriteCount()),()->launcherDialog()
            .setTitle("Количество карточек избранного")
            .setSingleChoiceItems(numberedPositions(DockOrder.MAX),favoriteCount()-1,(d,w)->{
                prefs.edit().putInt("favorite_count",w+1).apply();d.dismiss();render();
            }).setNegativeButton("Отмена",null).show());
            option(l,"Выбрать приложение для карточки","Выбрать",()->chooseFavoriteSlot(false));
            option(l,"Выбрать иконку для карточки","Выбрать",()->chooseFavoriteSlot(true));
            option(l,"Все приложения","Открыть",()->go("apps"));
            break;
        case 1:
        option(l,"Прозрачность карточек",prefs.getInt("opacity",75)+"%",()->chooseInt("Непрозрачность","opacity",new int[]{25,40,55,75,90,100},"%",75));
        option(l,"Размер карточек",prefs.getInt("size",100)+"%",()->chooseInt("Размер","size",new int[]{75,85,100,110,120},"%",100));
        option(l,"Panel Care — скрыть меню",idleHide()+" мин",()->chooseInt("Скрытие меню","hide",new int[]{1,2,5,10}," мин",2));
        option(l,"Panel Care — затемнение",prefs.getInt("dim",5)+" мин",()->chooseInt("Затемнение","dim",new int[]{3,5,10,15}," мин",5));
        option(l,"Разрешить системный сон",prefs.getInt("sleep",15)+" мин",()->chooseInt("Таймер","sleep",new int[]{5,10,15,30,60}," мин",15));
        option(l,"Домашнее приложение","Системные настройки",()->{try{startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}catch(Exception e){toast("Выбор лаунчера недоступен в прошивке");}});
        option(l,"Настройки Google TV","Открыть",()->{try{startActivity(new Intent(Settings.ACTION_SETTINGS));}catch(Exception e){toast("Недоступно");}});
            break;
        case 2:
        String coords=prefs.getString("weather_coords",""),place=prefs.getString("weather_place","");
        option(l,"Место для интернет-погоды",!place.isEmpty()?place:coords.isEmpty()?"Не настроено":coords,this::chooseWeatherPlace);
            if(haEnabled())addWeatherSourceSettings(l);
            addOverlayClockSettings(l);
            break;
        case 3:
            wallInfo=option(l,"Наборы обоев",wallMenuStatus(),this::chooseWallpaperSource);
            if(WallpaperChoice.HA.equals(wallSelection())&&haEnabled()){
                chooseOption(l,"Режим обоев HAOS","wall_mode",WallpaperPolicy.MODES);
                chooseOption(l,"Сезон обоев","wall_season",WallpaperPolicy.SEASONS);
                chooseOption(l,"Время суток обоев","wall_time",WallpaperPolicy.TIMES);
                chooseOption(l,"Погода обоев","wall_weather",WallpaperPolicy.WEATHERS);
                option(l,"Обновить каталог HAOS",wallStatus,()->{wallStoreRefresh=true;wallKey="";wallNext=0;checkWallpaper();scheduleWork();toast("Обновление каталога");});
            }
            break;
        case 4:
        String[] providers={"Выключено","Home Assistant","Дом с Алисой"};
        option(l,"Источник умного дома",providers[homeProvider()],()->launcherDialog()
            .setTitle("Источник умного дома").setSingleChoiceItems(providers,homeProvider(),(d,w)->{
                d.dismiss();
                if(w==homeProvider())return;
                prefs.edit().putInt("home_provider",w).apply();
                yandexGeneration++;yandexBusy=false;yandexEntries=Collections.emptyList();
                haReadyUntil=SystemClock.elapsedRealtime()+8000;
                configureOnline(null);
                if(haEnabled()&&foreground)ha.resume();
                else{ha.pause();status="";}
                resetForecast();render();
                if(yandexEnabled())refreshYandex();
            }).setNegativeButton("Отмена",null).show());
        if(haEnabled())addHomeAssistantSettings(l);
        if(yandexEnabled())addYandexSettings(l);
            break;
        case 5:
        remoteStatus=option(l,"Обновить с GitHub","Проверить",()->{if(release!=null)downloadUpdate();else online.check(installedVersion(),true,this::toast);});
        option(l,"Канал обновлений",prefs.getBoolean("github_beta",false)?"Бета":"Стабильный",()->{
            if(downloading){toast("Дождитесь загрузки обновления");return;}
            launcherDialog().setTitle("Канал обновлений").setSingleChoiceItems(new String[]{"Стабильный","Бета"},prefs.getBoolean("github_beta",false)?1:0,(dlg,which)->{
                boolean beta=which==1;
                prefs.edit().putBoolean("github_beta",beta).apply();online.setBeta(beta);
                dlg.dismiss();render();online.check(installedVersion(),true,this::toast);
            }).setNegativeButton("Отмена",null).show();
        });
        option(l,"О Nekovia TV","Логотип и версия",this::about);
            break;
        }
        bindSettingsDpad(l);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private static boolean eligibleSetting(View v){
        return v.isFocusable()&&v.isEnabled()&&v.getVisibility()==View.VISIBLE;
    }

    private void bindSettingsDpad(LinearLayout list){
        for(int i=0;i<list.getChildCount();i++){
            View row=list.getChildAt(i);
            if(!eligibleSetting(row))continue;
            if(firstSetting==null)firstSetting=row;
            final int from=i;
            row.setOnKeyListener((v,key,event)->{
                if(key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
                if(event.getAction()==KeyEvent.ACTION_DOWN){
                    int step=key==KeyEvent.KEYCODE_DPAD_UP?-1:1;
                    int count=list.getChildCount();
                    int index=SettingsFocus.next(from,step,count);
                    while(index!=from){
                        View destination=list.getChildAt(index);
                        if(eligibleSetting(destination)&&destination.requestFocus()){
                            Rect bounds=new Rect();destination.getDrawingRect(bounds);
                            destination.requestRectangleOnScreen(bounds,true);
                            break;
                        }
                        int following=SettingsFocus.next(index,step,count);
                        if(following==index)break;
                        index=following;
                    }
                }
                // Consume at both boundaries. Left is still delegated to Android's explicit rail target.
                return true;
            });
        }
    }

    private void chooseFavoriteSlot(boolean icon){
        String order=favoriteOrder();String[] choices=new String[favoriteCount()];
        for(int pos=0;pos<choices.length;pos++)choices[pos]=(pos+1)+". "+favoriteName(order.charAt(pos)-'0');
        launcherDialog().setTitle(icon?"Иконка карточки":"Приложение для карточки").setItems(choices,(d,pos)->{
            int n=order.charAt(pos)-'0';if(icon)chooseFavoriteIcon(n);else chooseFavorite(n);
        }).setNegativeButton("Отмена",null).show();
    }
    private static final int OVERLAY_CLOCK_PERMISSION=6822;
    private void addOverlayClockSettings(LinearLayout l){
        boolean enabled=prefs.getBoolean(OverlayClockPolicy.ENABLED,false);
        String status=!enabled?"Выключены":!Settings.canDrawOverlays(this)?"Нет разрешения":OverlayClockService.didStartFail()?"Недоступно на устройстве":"Включены";
        option(l,"Часы поверх приложений",status,()->{
            if(enabled){
                prefs.edit().putBoolean(OverlayClockPolicy.ENABLED,false).apply();
                OverlayClockService.launcherResumed(this);render();return;
            }
            if(Settings.canDrawOverlays(this)){
                prefs.edit().putBoolean(OverlayClockPolicy.ENABLED,true).apply();render();return;
            }
            launcherDialog().setTitle("Часы поверх приложений")
                .setMessage("Для показа часов в других приложениях Android требуется разрешение «Поверх других приложений». Часы не перехватывают пульт или нажатия.")
                .setPositiveButton("Разрешить",(d,w)->{
                    try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY_CLOCK_PERMISSION);}
                    catch(RuntimeException e){toast("Разрешение наложения недоступно на этом телевизоре");}
                }).setNegativeButton("Отмена",null).show();
        });
        if(!enabled)return;
        option(l,"Размер часов",OverlayClockPolicy.size(prefs.getInt(OverlayClockPolicy.SIZE,OverlayClockPolicy.compactLegacySize(prefs.getInt(OverlayClockPolicy.LEGACY_SIZE,30))))+" sp",
            ()->chooseOverlayNumber("Размер часов",OverlayClockPolicy.SIZE,OverlayClockPolicy.SIZES," sp"));
        option(l,"Непрозрачность часов",OverlayClockPolicy.opacity(prefs.getInt(OverlayClockPolicy.OPACITY,OverlayClockPolicy.DEFAULT_OPACITY))+"%",
            ()->chooseOverlayNumber("Непрозрачность часов",OverlayClockPolicy.OPACITY,OverlayClockPolicy.OPACITIES,"%"));
        option(l,"Положение часов",OverlayClockPolicy.CORNERS[OverlayClockPolicy.corner(prefs.getInt(OverlayClockPolicy.CORNER,OverlayClockPolicy.DEFAULT_CORNER))],()->launcherDialog()
            .setTitle("Положение часов").setSingleChoiceItems(OverlayClockPolicy.CORNERS,OverlayClockPolicy.corner(prefs.getInt(OverlayClockPolicy.CORNER,OverlayClockPolicy.DEFAULT_CORNER)),(d,w)->{
                prefs.edit().putInt(OverlayClockPolicy.CORNER,w).apply();d.dismiss();render();
            }).setNegativeButton("Отмена",null).show());
    }
    private void chooseOverlayNumber(String title,String key,int[] values,String unit){
        String[] options=new String[values.length];for(int i=0;i<values.length;i++)options[i]=values[i]+unit;
        launcherDialog().setTitle(title).setItems(options,(d,w)->{prefs.edit().putInt(key,values[w]).apply();render();}).setNegativeButton("Отмена",null).show();
    }
    private void addWeatherSourceSettings(LinearLayout l){
        String[] weatherModes={WeatherSource.FALLBACK,WeatherSource.HA,WeatherSource.INTERNET};
        option(l,"Источник погоды",weatherMode(),()->launcherDialog().setTitle("Источник погоды").setItems(weatherModes,(d,w)->{
            if(haEnabled())prefs.edit().putString("weather_mode",weatherModes[w]).apply();resetForecast();render();
        }).show());
        option(l,"Источник погоды HAOS",prefs.getString("weather_entity","").isEmpty()?"Автоматически":prefs.getString("weather_entity",""),()->edit("Источник погоды HAOS","weather.example",prefs.getString("weather_entity",""),false,v->{if(!v.isEmpty()&&!v.matches("weather\\.[a-z0-9_]+")){toast("Укажите weather.*");return;}prefs.edit().putString("weather_entity",v).apply();wallKey="";render();}));
    }
    private void addHomeAssistantSettings(LinearLayout l){
        option(l,"Подключить HAOS по QR",online.paired()?"Подключено":legacyHaCredential()?"Требуется повторный вход":"Подключить",this::beginPairing);
        if(online.paired())option(l,"Отключить QR-подключение","Отвязать",this::detachPairing);
        option(l,"Адрес HAOS",haOrigin(),()->edit("Адрес HAOS","https://home.example",haOrigin(),false,v->{try{
            String next=HaOrigin.normalize(v);
            if(next.equals(haOrigin()))return;
            if(online.paired()){toast("Сначала отключите QR-подключение");return;}
            Runnable change=()->{if(Secrets.commitHa(prefs.edit().putString("ha_url",next),"")){configureOnline(null);render();}else toast("Не удалось сохранить адрес");};
            if(next.startsWith("http://"))warnHaCleartext(change);else change.run();
        }catch(Exception e){toast(e.getMessage());}}));
        if(!online.paired())option(l,"Токен HAOS (вручную)",haCredential()==null?"Не настроен":"Сохранён защищённо",()->edit("Токен длительного доступа HAOS","Вставьте токен отдельного пользователя","",true,v->{
            try{String origin=HaOrigin.normalize(haOrigin());Runnable change=()->{
                try{String data=v.isEmpty()?"":new HaCredentials(origin,"","",v).json();
                    if(Secrets.commitHa(prefs.edit().putString("ha_url",origin),data)){configureOnline(null);render();}else toast("Не удалось сохранить токен");
                }catch(Exception e){toast("Проверьте адрес HAOS");}
            };if(origin.startsWith("http://"))warnHaCleartext(change);else change.run();
            }catch(Exception e){toast("Сначала укажите адрес HAOS");}
        }));
        if(haCredential()!=null)option(l,"Переподключиться к HAOS","Повторить подключение",()->{online.refreshIfDue();ha.reconnectNow();toast("Повторяю подключение к HAOS");});
        addHaRoomSettings(l);
        String[] kinds={"cinema","night","off"};String[] sceneNames={"Кино","Ночь","Выключить свет"};
        for(int i=0;i<kinds.length;i++){String key=kinds[i],name=sceneNames[i];String current=prefs.getString("scene_"+key,"");option(l,"Сценарий: "+name,current.isEmpty()?"Не настроен":current,()->edit("Сценарий: "+name,"scene.example / script.example",current,false,v->{if(!v.isEmpty()&&!v.matches("(scene|script)\\.[a-z0-9_]+")){toast("Укажите scene или script");return;}prefs.edit().putString("scene_"+key,v).apply();render();}));}
        option(l,"Media player телевизора",prefs.getString("tv_entity","").isEmpty()?"Не настроен":prefs.getString("tv_entity",""),()->edit("Media player телевизора","media_player.example",prefs.getString("tv_entity",""),false,v->{if(!v.isEmpty()&&!v.matches("media_player\\.[a-z0-9_]+")){toast("Укажите media_player.*");return;}prefs.edit().putString("tv_entity",v).apply();render();}));
        option(l,"Выключать ТВ по таймеру",prefs.getBoolean("auto_standby",false)?"Да":"Нет",()->{boolean enable=!prefs.getBoolean("auto_standby",false);Runnable set=()->{prefs.edit().putBoolean("auto_standby",enable).apply();render();};if(enable)launcherDialog().setTitle("Автовыключение").setMessage("Телевизор может выключиться по истечении таймера. Проверьте media_player в HAOS.").setNegativeButton("Отмена",null).setPositiveButton("Включить",(d,w)->set.run()).show();else set.run();});
    }
    @Override public void onConnection(String status,boolean online){if(!haEnabled())return;this.status=status;if(status.equals("Токен отклонён"))this.online.unauthorized();if(connection!=null)connection.setText(status);if(online){firstFetch=true;loadHaRooms(true);}refreshLive();refreshClock();checkForecast();checkWallpaper();scheduleWork();}
    @Override public void onStates(Set<String> ids){if(!haEnabled())return;boolean catalogChanged=!ha.hiddenEntities.equals(lastHaVisibility);
        if(catalogChanged)lastHaVisibility=new HashSet<>(ha.hiddenEntities);
        boolean membershipChanged=false;
        if(firstFetch||catalogChanged||ids==null){
            Set<String> current=new HashSet<>();for(String id:ha.states.keySet())if(supported(id))current.add(id);
            membershipChanged=!current.equals(lastSupported);lastSupported=current;
        }else for(String id:ids){
            boolean present=ha.states.containsKey(id)&&supported(id);
            membershipChanged|=present?lastSupported.add(id):lastSupported.remove(id);
        }
        if((firstFetch||catalogChanged||membershipChanged)&&(screen.equals("home")||screen.equals("house")||screen.equals("settings")||screen.startsWith("room:")||screen.equals("lights")||screen.equals("climate"))){firstFetch=false;render();}else refreshLive(ids);
        boolean weatherChanged=ids==null;boolean sunChanged=ids==null;
        if(ids!=null)for(String id:ids){if(id.startsWith("weather."))weatherChanged=true;if(id.equals("sun.sun"))sunChanged=true;}
        if(weatherChanged){refreshClock();checkForecast();}
        if(weatherChanged||sunChanged)checkWallpaper();
        scheduleWork();}
    @Override public void onCommand(boolean ok,String message){if(!ok)toast(message);}
    private void refreshLive(){refreshLive(null);}
    private void refreshLive(Set<String> ids){for(LiveBinding binding:live){try{if(LauncherTiming.intersects(ids,binding.dependencies.get()))binding.update.run();}catch(Exception ignored){}}}
    private AlertDialog.Builder launcherDialog(){return new LauncherDialog(this,scale,ownedDialogs::add);}
    private void dismissOwnedDialogs(){for(AlertDialog dialog:new ArrayList<>(ownedDialogs))if(dialog!=null&&dialog.isShowing())dialog.dismiss();ownedDialogs.clear();}
    private void toast(String message){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(()->toast(message));return;}
        if(root==null||!foreground||isDestroyed())return;
        if(transientStatus==null){
            transientStatus=label("",19,true);
            transientStatus.setGravity(Gravity.CENTER);
            transientStatus.setPadding(u(20),u(11),u(20),u(11));
            transientStatus.setBackground(LauncherDialog.surface(scale));
            transientStatus.setElevation(u(10));
            transientStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin=u(18);root.addView(transientStatus,lp);
        }
        transientStatus.setMaxWidth(Math.max(u(170),root.getWidth()*3/4));
        transientStatus.setText(message);
        transientStatus.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideStatus);ui.postDelayed(hideStatus,2800);
    }
    private String weatherId(){String conf=prefs.getString("weather_entity","");if(conf.startsWith("weather.")&&ha.state(conf)!=null)return conf;for(String id:ha.states.keySet())if(id.startsWith("weather.")&&valid(ha.value(id)))return id;return "";}
    private void chooseWeatherPlace(){
        launcherDialog().setTitle("Место для погоды").setItems(
            new String[]{"Найти город или посёлок","Ввести координаты"},(d,w)->{
                if(w==0){weatherPlaceQuery();return;}
                edit("Координаты для прогноза","Широта, долгота",prefs.getString("weather_coords",""),false,v->{
                    try{WeatherSource.coords(v);setWeatherPlace(v,"");}
                    catch(IllegalArgumentException e){toast("Введите широту и долготу через запятую");}
                });
            }).show();
    }
    private void weatherPlaceQuery(){
        EditText city=new EditText(this);
        city.setSingleLine(true);city.setHint("Например, Люберцы");
        city.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        city.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        LinearLayout form=column();form.setPadding(u(24),u(8),u(24),u(8));form.addView(city,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=launcherDialog().setTitle("Город или посёлок").setView(form)
            .setNegativeButton("Отмена",null).setPositiveButton("Найти",null).create();
        dialog.show();
        View.OnClickListener submit=v->{
            try{String query=WeatherPlaces.query(city.getText().toString());dialog.dismiss();searchWeatherPlace(query);}
            catch(IllegalArgumentException e){city.setError("Введите не менее двух символов");}
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(submit);
        city.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        city.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){submit.onClick(v);return true;}return false;});
    }
    private void searchWeatherPlace(String query){
        AlertDialog progress=launcherDialog().setTitle("Ищу населённый пункт").setMessage(query)
            .setNegativeButton("Отмена",null).show();
        forecastIo.execute(()->{
            List<WeatherPlaces.Place> found=null;
            try{found=WeatherPlaces.search(query);}catch(Exception ignored){}
            final List<WeatherPlaces.Place> result=found;
            ui.post(()->{
                if(!progress.isShowing()||isDestroyed())return;
                progress.dismiss();
                if(!foreground)return;
                if(result==null){toast("Не удалось выполнить поиск. Проверьте интернет или введите координаты.");return;}
                if(result.isEmpty()){toast("Ничего не найдено. Попробуйте добавить регион.");return;}
                String[] names=new String[result.size()];
                for(int n=0;n<names.length;n++)names[n]=result.get(n).label;
                launcherDialog().setTitle("Выберите населённый пункт").setItems(names,(d,w)->{
                    WeatherPlaces.Place match=result.get(w);setWeatherPlace(match.coords,match.label);
                }).setNegativeButton("Отмена",null).show();
            });
        });
    }
    private void setWeatherPlace(String coords,String place){
        prefs.edit().putString("weather_coords",coords).putString("weather_place",place).apply();
        resetForecast();render();if(foreground)checkForecast();
    }
    private int homeProvider(){return Math.max(0,Math.min(2,prefs.getInt("home_provider",prefs.getBoolean("ha_enabled",false)?1:0)));}
    private boolean haEnabled(){return homeProvider()==1;}
    private boolean yandexEnabled(){return homeProvider()==2;}

    private void showYandexQrLogin(){
        if(!yandexEnabled())return;
        final YandexQrLogin.Session session;
        final Bitmap bitmap;
        try{
            session=YandexQrLogin.begin();
            com.google.zxing.common.BitMatrix m=new com.google.zxing.qrcode.QRCodeWriter()
                .encode(session.authorizationUrl,com.google.zxing.BarcodeFormat.QR_CODE,528,528);
            int w=m.getWidth(),h=m.getHeight();
            int[] pixels=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
            bitmap=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        }catch(Exception e){toast("Не удалось создать QR для входа в Яндекс");return;}
        LinearLayout page=column();
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(u(24),u(8),u(24),u(16));
        ImageView qr=new ImageView(this);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setImageBitmap(bitmap);
        qr.setContentDescription("QR для авторизации на oauth.yandex.ru");
        page.addView(qr,new LinearLayout.LayoutParams(u(228),u(228)));
        TextView instructions=label("Отсканируйте QR телефоном. На странице Яндекса подтвердите доступ и введите полученный код на ТВ.",19,false);
        instructions.setGravity(Gravity.CENTER);
        page.addView(instructions,new LinearLayout.LayoutParams(-1,-2));
        boolean[] continued={false};
        AlertDialog qrDialog=launcherDialog().setTitle("Войти в Яндекс по QR").setView(page)
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Ввести код",(d,w)->{
                continued[0]=true;
                showYandexQrCodeEntry(session);
            }).create();
        qrDialog.setOnDismissListener(d->{if(!continued[0])session.cancel();});
        qrDialog.show();
        qrDialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
    }

    private void showYandexQrCodeEntry(YandexQrLogin.Session session){
        if(!yandexEnabled()){session.cancel();return;}
        final int generation=yandexGeneration;
        LinearLayout page=column();
        page.setPadding(u(24),u(8),u(24),u(16));
        TextView status=label("Введите код подтверждения со страницы Яндекса целиком. Буквы и цифры можно вводить. Не вводите пароль или код из СМС.",19,false);
        page.addView(status);
        EditText code=new EditText(this);
        code.setSingleLine(true);
        code.setHint("Код подтверждения");
        code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        code.setSaveEnabled(false);
        page.addView(code,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=launcherDialog().setTitle("Код со страницы Яндекса").setView(page)
            .setNegativeButton("Отмена",null).setPositiveButton("Подключить",null).create();
        dialog.setOnDismissListener(d->{code.setText("");session.cancel();});
        dialog.show();
        Button connect=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        connect.setOnClickListener(v->{
            if(!yandexEnabled()||generation!=yandexGeneration){dialog.dismiss();return;}
            final String entered=code.getText().toString().trim();
            if(!YandexQrLogin.acceptsCode(entered)){code.setError("Введите код без ссылки и пробелов");code.requestFocus();return;}
            connect.setEnabled(false);code.setEnabled(false);code.setText("");
            status.setText("Проверяю код и доступ к устройствам…");
            yandexIo.execute(()->{
                YandexQrLogin.Credential credential=null;
                java.util.List<YandexHome.Entry> entries=null;
                String error=null;
                try{
                    credential=session.exchange(entered);
                    entries=YandexHome.load(credential.accessToken);
                }catch(YandexQrLogin.Failure e){error=e.userMessage;}
                catch(SecurityException e){error="Яндекс не дал доступ к устройствам. Проверьте права приложения.";}
                catch(Exception e){error="Не удалось проверить доступ к устройствам. Попробуйте снова.";}
                final YandexQrLogin.Credential result=credential;
                final java.util.List<YandexHome.Entry> devices=entries;
                final String message=error;
                ui.post(()->{
                    if(!dialog.isShowing()||isDestroyed()||generation!=yandexGeneration||!yandexEnabled())return;
                    if(message!=null){
                        status.setText(message+" Откройте QR заново.");
                        connect.setText("Новый QR");
                        connect.setOnClickListener(b->{dialog.dismiss();showYandexQrLogin();});
                        connect.setEnabled(true);
                        connect.requestFocus();
                        return;
                    }
                    if(result==null||devices==null||result.expiresAtMs<=System.currentTimeMillis()||!Secrets.write(prefs,YandexHome.TOKEN,result.stored())){
                        status.setText("Не удалось защитить токен. Закройте окно и откройте QR заново.");
                        return;
                    }
                    rememberYandexInventory(devices,true);prefs.edit().remove("yandex_auth_rejected").apply();
                    yandexGeneration++;yandexBusy=false;yandexEntries=devices;yandexStatus="Найдено: "+devices.size();
                    dialog.dismiss();render();toast("Яндекс подключён. Выберите устройства для «Моего дома».");
                });
            });
        });
        code.requestFocus();
    }

    private YandexQrLogin.Stored yandexCredential(){return YandexQrLogin.Stored.decode(Secrets.read(prefs,YandexHome.TOKEN));}
    private String yandexAuthProblem(YandexQrLogin.Stored credential){
        if(credential.token.isEmpty())return prefs.contains(YandexHome.TOKEN)?"Не удалось прочитать токен Яндекса. Войдите заново.":"Подключите аккаунт Яндекса в настройках";
        if(credential.expired(System.currentTimeMillis()))return "Срок входа в Яндекс истёк. Войдите заново по QR.";
        if(prefs.getBoolean("yandex_auth_rejected",false))return "Яндекс отклонил токен. Войдите заново по QR.";
        return null;
    }
    private void refreshYandexAuthUi(){
        if(!yandexEnabled()||!prefs.contains(YandexHome.TOKEN))return;
        if(!screen.equals("house")&&!screen.startsWith("room:")&&!(screen.equals("settings")&&settingsSection==4))return;
        String problem=yandexAuthProblem(yandexCredential());
        if(problem!=null){yandexStatus=problem;yandexEntries=Collections.emptyList();render();}
    }
    private void rememberYandexInventory(List<YandexHome.Entry> entries,boolean login){
        Set<String> next=YandexHome.inventoryIdentity(entries);if(next.isEmpty())return;
        Set<String> old=new HashSet<>(prefs.getStringSet("yandex_inventory_identity",Collections.emptySet()));
        if(old.isEmpty()){
            old.addAll(YandexHome.inventoryIdentity(yandexEntries));
            old.addAll(prefs.getStringSet("yandex_visible",Collections.emptySet()));old.addAll(prefs.getStringSet("yandex_hidden",Collections.emptySet()));
            String household=prefs.getString("yandex_household","");if(!household.isEmpty())old.add("household:"+household);
        }
        SharedPreferences.Editor editor=prefs.edit().putStringSet("yandex_inventory_identity",next);
        // Keep previous stable-ID filters, including those for another account. If after
        // a verified login the inventories are disjoint, default to the new account's
        // automatic view instead of inheriting an apparently empty manual panel.
        if(login&&YandexHome.disjointInventories(old,next))editor.putBoolean("yandex_auto_rooms",true);
        editor.apply();
    }
    private boolean renderYandexAuthProblem(){
        String problem=yandexAuthProblem(yandexCredential());
        if(problem==null)return false;
        yandexEntries=Collections.emptyList();yandexStatus=problem;
        if(connection!=null)connection.setText(problem);
        body.addView(smartView(chip("settings","Войти в Яндекс по QR",this::showYandexQrLogin),"yandex:login",false));
        return true;
    }
    private void addYandexSettings(LinearLayout l){
        boolean configured=prefs.contains(YandexHome.TOKEN);
        String authProblem=configured?yandexAuthProblem(yandexCredential()):null;
        option(l,"Войти в Яндекс по QR",authProblem!=null?authProblem:configured?"Подключить другой аккаунт":"Без ручного токена",this::showYandexQrLogin);
        option(l,"Ввести токен вручную","Запасной способ",()->
            edit("Подключить аккаунт Яндекса","Отладочный токен iot:view и iot:control","",true,v->{
                connectYandexManual(v);
            }));
        option(l,"Как получить токен","Инструкция Яндекса",()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(YandexHome.DOC)));}
            catch(ActivityNotFoundException e){launcherDialog().setTitle("Инструкция Яндекса").setMessage(YandexHome.DOC).setPositiveButton("Закрыть",null).show();}
        });
        if(!configured)return;
        option(l,"Обновить список из Яндекса",yandexStatus,this::refreshYandex);
        option(l,"Режим комнат",autoYandex()?"Автоматический":"Ручной",()->{boolean auto=!autoYandex();if(!auto&&!prefs.contains("yandex_visible")){Set<String> selected=new HashSet<>();for(YandexHome.Entry e:yandexEntries)if(yandexVisible(e))selected.add(e.key());prefs.edit().putStringSet("yandex_visible",selected).apply();}prefs.edit().putBoolean("yandex_auto_rooms",auto).apply();render();});
        if(yandexHomes().size()>1)option(l,"Дом Яндекса",yandexHomes().getOrDefault(yandexHousehold(),"Выбрать дом"),this::chooseYandexHousehold);
        option(l,"Порядок комнат","Изменить вручную",()->{Map<String,String> rooms=yandexRoomNames();chooseOrder("yandex_order_rooms_"+yandexHousehold(),ordered(new ArrayList<>(rooms.keySet()),"yandex_order_rooms_"+yandexHousehold()),rooms::get);});
        option(l,"Что показывать в «Моём доме»","Устройства и сценарии",this::chooseYandexEntries);
        option(l,"Отключить аккаунт Яндекса","Удалить токен с ТВ",()->launcherDialog()
            .setTitle("Отключить аккаунт Яндекса?").setMessage("Токен и выбор устройств будут удалены с этого ТВ.")
            .setNegativeButton("Отмена",null).setPositiveButton("Отключить",(d,w)->{
                Secrets.write(prefs,YandexHome.TOKEN,"");prefs.edit().remove("yandex_auth_rejected").remove("yandex_inventory_identity").remove("yandex_visible").remove("yandex_hidden").remove("yandex_household").apply();
                yandexGeneration++;yandexBusy=false;yandexEntries=Collections.emptyList();yandexStatus="Не подключено";render();
            }).show());
    }
    private void connectYandexManual(String token){
        if(!YandexHome.plausibleToken(token)){toast("Введите действительный токен OAuth");return;}
        if(yandexBusy){toast("Подождите завершения текущего запроса");return;}
        final int generation=yandexGeneration;
        final String oldStatus=yandexStatus;
        yandexBusy=true;yandexStatus="Проверка токена…";render();
        yandexIo.execute(()->{
            List<YandexHome.Entry> entries=null;String error=null;
            try{entries=YandexHome.load(token);}catch(SecurityException e){error="Яндекс отклонил новый токен. Прежнее подключение сохранено.";}catch(Exception e){error="Не удалось проверить новый токен. Прежнее подключение сохранено.";}
            final List<YandexHome.Entry> loaded=entries;final String message=error;
            ui.post(()->{
                if(generation!=yandexGeneration||isDestroyed()||!yandexEnabled())return;
                yandexBusy=false;
                if(loaded==null||!Secrets.write(prefs,YandexHome.TOKEN,token)){yandexStatus=oldStatus;toast(message==null?"Не удалось защитить новый токен":message);render();return;}
                rememberYandexInventory(loaded,true);prefs.edit().remove("yandex_auth_rejected").apply();yandexGeneration++;yandexEntries=loaded;yandexStatus="Найдено: "+loaded.size();render();
            });
        });
    }
    private void refreshYandex(){
        if(!yandexEnabled()||yandexBusy||!prefs.contains(YandexHome.TOKEN))return;
        runYandex(null);
    }
    private void runYandex(YandexHome.Entry action){runYandex(action,null);}
    private void runYandex(YandexHome.Entry action,YandexHome.Action chosen){
        if(!yandexEnabled())return;
        if(yandexBusy){if(action!=null)toast("Дождитесь обновления устройства");return;}
        if(action!=null&&!yandexEntries.contains(action)){toast("Список устройств обновился. Выберите действие ещё раз.");return;}
        final int generation=yandexGeneration;
        final YandexQrLogin.Stored credential=yandexCredential();
        String authProblem=yandexAuthProblem(credential);
        if(authProblem!=null){yandexStatus=authProblem;yandexEntries=Collections.emptyList();if(action!=null){toast(authProblem);render();}return;}
        final String token=credential.token;
        yandexBusy=true;yandexStatus="Обновление…";
        yandexIo.execute(()->{
            List<YandexHome.Entry> loaded=null;String error=null;boolean sent=false,rejected=false;
            try{
                if(credential.expired(System.currentTimeMillis()))throw new YandexHome.AuthFailure(401);
                if(action!=null){YandexHome.send(token,action,chosen);sent=true;}
                loaded=YandexHome.load(token);
            }catch(YandexHome.AuthFailure e){
                rejected=e.status==401;
                error=sent?"Команда подтверждена; для обновления данных войдите заново":rejected?"Яндекс отклонил токен. Войдите заново по QR.":"Доступ запрещён. Проверьте права в Яндексе.";
            }
            catch(Exception e){error=sent?"Команда принята, статус не обновлён":action==null?"Список Яндекса недоступен":"Яндекс не подтвердил команду";}
            List<YandexHome.Entry> next=loaded;String message=error;final boolean authRejected=rejected;
            ui.post(()->{
                if(generation!=yandexGeneration||isDestroyed()||!yandexEnabled())return;
                yandexBusy=false;
                if(authRejected)prefs.edit().putBoolean("yandex_auth_rejected",true).apply();
                if(next!=null){rememberYandexInventory(next,false);yandexEntries=next;yandexStatus="Найдено: "+next.size();}
                else{yandexEntries=Collections.emptyList();yandexStatus=message;}
                if(screen.equals("house")||screen.startsWith("room:")||screen.equals("settings")&&settingsSection==4)render();
                if(message!=null)toast(message);
            });
        });
    }
    private boolean autoYandex(){return prefs.getBoolean("yandex_auto_rooms",true);}
    private Map<String,String> yandexHomes(){Map<String,String> homes=new LinkedHashMap<>();for(YandexHome.Entry e:yandexEntries)if(!e.homeId.isEmpty())homes.put(e.homeId,e.homeName.isEmpty()?e.homeId:e.homeName);return homes;}
    private String yandexHousehold(){Map<String,String> homes=yandexHomes();String saved=prefs.getString("yandex_household","");return homes.containsKey(saved)?saved:homes.size()==1?homes.keySet().iterator().next():"";}
    private boolean inYandexHome(YandexHome.Entry e){String home=yandexHousehold();return e.homeId.equals(home)||e.kind.equals("scene")&&e.homeId.isEmpty()||home.isEmpty()&&yandexHomes().isEmpty();}
    private boolean yandexVisible(YandexHome.Entry e){return inYandexHome(e)&&(autoYandex()?!prefs.getStringSet("yandex_hidden",Collections.emptySet()).contains(e.key()):prefs.getStringSet("yandex_visible",Collections.emptySet()).contains(e.key()));}
    private void chooseYandexHousehold(){Map<String,String> homes=yandexHomes();List<String> ids=new ArrayList<>(homes.keySet());String[] names=new String[ids.size()];for(int i=0;i<ids.size();i++)names[i]=homes.get(ids.get(i));launcherDialog().setTitle("Выберите дом").setItems(names,(d,w)->{prefs.edit().putString("yandex_household",ids.get(w)).apply();render();}).show();}
    private void chooseYandexEntries(){
        if(yandexEntries.isEmpty()){toast(yandexBusy?"Дождитесь загрузки":"Сначала обновите список из Яндекса");refreshYandex();return;}
        if(yandexHomes().size()>1&&yandexHousehold().isEmpty()){chooseYandexHousehold();return;}
        String pref=autoYandex()?"yandex_hidden":"yandex_visible";Set<String> selection=new HashSet<>(prefs.getStringSet(pref,Collections.emptySet()));
        List<YandexHome.Entry> entries=new ArrayList<>();for(YandexHome.Entry e:yandexEntries)if(inYandexHome(e))entries.add(e);
        String[] names=new String[entries.size()];boolean[] checked=new boolean[entries.size()];
        for(int i=0;i<entries.size();i++){YandexHome.Entry e=entries.get(i);names[i]=e.room+" · "+e.name;checked[i]=yandexVisible(e);}
        launcherDialog().setTitle("Показывать в «Моём доме»").setMultiChoiceItems(names,checked,(d,w,on)->{
            if(on!=autoYandex())selection.add(entries.get(w).key());else selection.remove(entries.get(w).key());
        }).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
            prefs.edit().putStringSet(pref,selection).apply();render();
        }).show();
    }
    private void controlYandex(YandexHome.Entry e){
        YandexHome.Action power=e.powerAction();
        if(power!=null){runYandex(e,power);return;}
        chooseYandexAction(e);
    }
    private void chooseYandexAction(YandexHome.Entry e){
        ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        for(YandexHome.Action action:e.actions){
            if(e.brightness!=null&&"brightness".equals(action.instance))continue;
            names.add(action.name);actions.add(()->runYandex(e,action));
        }
        if(e.brightness!=null){
            YandexHome.Range range=e.brightness;
            names.add("Яркость"+(Double.isFinite(range.current)?" · "+LightControls.pretty(range.current)+"%":""));
            actions.add(()->levelPicker("Яркость · "+e.name,range.min,range.max,range.step,range.current,"%",value->sendYandexLight(e,e.brightnessAction(value))));
        }
        if(!e.colorModel.isEmpty()){
            names.add("Цвет");actions.add(()->colorPicker(e.name,e.colorH,e.colorS,e.colorV>0?e.colorV:100,(h,s,v)->sendYandexLight(e,e.colorAction(h,s,v))));
        }
        if(e.minKelvin>0&&e.maxKelvin>=e.minKelvin){
            names.add("Температура белого"+(e.currentKelvin>0?" · "+e.currentKelvin+" K":""));
            actions.add(()->levelPicker("Температура белого · "+e.name,e.minKelvin,e.maxKelvin,100,e.currentKelvin>0?e.currentKelvin:(e.minKelvin+e.maxKelvin)/2.0," K",value->sendYandexLight(e,e.temperatureAction((int)Math.round(value)))));
        }
        if(names.isEmpty()){toast(e.details.isEmpty()?"Устройство не предоставляет управление":e.details);return;}
        showActions(e.name,names,actions);
    }
    private void sendYandexLight(YandexHome.Entry entry,YandexHome.Action action){if(action!=null)runYandex(entry,action);else toast("Команда не поддерживается устройством");}
    private void renderYandexHouse(){
        heading("Мой дом · Алиса");connection.setText(yandexStatus);if(renderYandexAuthProblem())return;
        LinearLayout tools=row();tools.addView(smartView(chip("settings","Выбрать устройства",this::chooseYandexEntries),"yandex:select",false));
        tools.addView(smartView(chip("settings","Обновить",this::refreshYandex),"yandex:refresh",false));if(yandexHomes().size()>1)tools.addView(smartView(chip("door","Выбрать дом",this::chooseYandexHousehold),"yandex:home",false));body.addView(tools);spacer(body,12);
        Map<String,String> rooms=yandexRoomNames();
        boolean chooseHome=yandexHomes().size()>1&&yandexHousehold().isEmpty();
        yandexRoomKeys=ordered(new ArrayList<>(rooms.keySet()),"yandex_order_rooms_"+yandexHousehold());
        if(yandexRoomKeys.isEmpty()){body.addView(label(yandexBusy?"Загружаем устройства…":
            prefs.contains(YandexHome.TOKEN)?chooseHome?"Выберите дом Яндекса":"Выберите устройства для этой панели.":"Подключите аккаунт в настройках «Умный дом».",22,false));return;}
        ScrollView scroll=new ScrollView(this);smartScroll=scroll;scroll.setFocusable(false);LinearLayout rows=column();scroll.addView(rows);
        for(int r=0;r<yandexRoomKeys.size();r+=gridColumns()){LinearLayout rr=row();int cells=0;
            for(int j=0;j<gridColumns()&&r+j<yandexRoomKeys.size();j++){
                final int k=r+j;String key=yandexRoomKeys.get(k);int count=0;for(YandexHome.Entry e:yandexEntries)if(yandexVisible(e)&&yandexRoomKey(e).equals(key))count++;
                String name=rooms.get(key);LinearLayout t=bannerTile(roomIcon(name),name,count+" уст.",()->go("room:"+k));
                addWeight(rr,smartView(t,"yandex-room:"+key,true),bannerTileHeight(true),6);cells++;
            }finishBannerRow(rows,rr,cells,true);
        }
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private Map<String,String> yandexRoomNames(){Map<String,String> rooms=new LinkedHashMap<>();if(!(yandexHomes().size()>1&&yandexHousehold().isEmpty()))for(YandexHome.Entry e:yandexEntries)if(yandexVisible(e))rooms.put(yandexRoomKey(e),e.room);return rooms;}
    private String yandexRoomKey(YandexHome.Entry e){return e.homeId+":"+(e.kind.equals("scene")?"scenario":e.kind.equals("group")&&e.roomId.isEmpty()?"__groups__":e.roomId);}
    private Map<String,YandexHome.Entry> yandexRoomDevices(String key){Map<String,YandexHome.Entry> entries=new LinkedHashMap<>();for(YandexHome.Entry e:yandexEntries)if(yandexVisible(e)&&key.equals(yandexRoomKey(e)))entries.put(e.key(),e);return entries;}
    private void renderYandexRoom(int idx){
        if(idx<0||idx>=yandexRoomKeys.size()){go("house");return;}
        String key=yandexRoomKeys.get(idx),title="Комната";
        for(YandexHome.Entry e:yandexEntries)if(yandexRoomKey(e).equals(key)){title=e.room;break;}
        heading(title);connection.setText(yandexStatus);if(renderYandexAuthProblem())return;
        ScrollView scroll=new ScrollView(this);smartScroll=scroll;scroll.setFocusable(false);LinearLayout list=column();scroll.addView(list);
        Map<String,YandexHome.Entry> entries=yandexRoomDevices(key);
        LinearLayout rr=row();int cells=0;
        for(String id:ordered(new ArrayList<>(entries.keySet()),"yandex_order_devices_"+key)){
            YandexHome.Entry e=entries.get(id);LinearLayout t;
            if(e.kind.equals("scene"))t=bannerTile("star",e.name,"Сценарий",()->launcherDialog().setTitle("Запустить сценарий?").setMessage(e.name).setNegativeButton("Отмена",null).setPositiveButton("Запустить",(d,w)->runYandex(e)).show());
            else {
                String value=e.on==null?"":e.on?"Включено":"Выключено";if(!e.details.isEmpty())value+=(value.isEmpty()?"":" · ")+e.details;
                String icon=e.type.contains("sensor")||e.type.contains("thermostat")?"temp":e.type.contains("curtain")?"door":"light";
                t=bannerTile(icon,e.name,value.trim(),()->controlYandex(e));t.setOnLongClickListener(v->{rememberSmartFocus(v);chooseYandexAction(e);return true;});
            }
            addWeight(rr,smartView(t,"yandex-device:"+id,true),bannerTileHeight(true),6);if(++cells==gridColumns()){finishBannerRow(list,rr,cells,true);rr=row();cells=0;}
        }
        if(cells>0)finishBannerRow(list,rr,cells,true);
        if(list.getChildCount()==0)list.addView(label("Нет доступных устройств",22,false));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body.addView(smartView(chip("settings","Порядок устройств",()->chooseOrder("yandex_order_devices_"+key,new ArrayList<>(entries.keySet()),id->entries.get(id).name)),"yandex:order",false),new LinearLayout.LayoutParams(-1,u(58)));
    }
    private String weatherMode(){return WeatherSource.mode(haEnabled(),prefs.getString("weather_mode",WeatherSource.FALLBACK));}
    private WeatherSource.Sample haWeather(){
        if(!haEnabled()||!ha.isOnline())return null;
        String id=weatherId(), c=id.isEmpty()?"":ha.value(id);double t=id.isEmpty()?Double.NaN:ha.attrs(id).optDouble("temperature",Double.NaN);
        if(!valid(c)||!Double.isFinite(t))return null;
        String unit=ha.attrs(id).optString("temperature_unit","°C");
        return new WeatherSource.Sample(unit.contains("F")?(t-32)*5/9:t,c);
    }
    private void resetForecast(){nextForecast=0;weatherCache=null;webWeather=null;forecastBusy=false;forecastGeneration++;wallKey="";wallNext=0;scheduleWork();}
    private void checkForecast(){
        if(!foreground)return;
        String mode=weatherMode();long now=SystemClock.elapsedRealtime();
        if(prefs.getString("weather_coords","").isEmpty())return;
        if(forecastBusy||now<nextForecast||!WeatherSource.useInternet(mode,haWeather()!=null,now>=haReadyUntil))return;
        forecastBusy=true;nextForecast=now+60000;final int g=forecastGeneration;String coords=prefs.getString("weather_coords","");
        forecastIo.execute(()->{
            WeatherSource.Sample next=null;try{next=WeatherSource.fetch(coords);}catch(Exception ignored){}
            final WeatherSource.Sample result=next;ui.post(()->{if(g!=forecastGeneration||isDestroyed())return;forecastBusy=false;
                if(result!=null){webWeather=result;nextForecast=SystemClock.elapsedRealtime()+1800000;}
                refreshClock();checkWallpaper();scheduleWork();});
        });
    }
    private WeatherSource.Sample weatherCache;
    private WeatherSource.Sample effectiveWeather(){
        String mode=weatherMode();
        WeatherSource.Sample value=WeatherSource.pick(mode,haWeather(),webWeather);
        if(value!=null)weatherCache=value;
        return value!=null?value:weatherCache;
    }
    private void openWeatherCredit(){
        launcherDialog().setTitle("Прогноз Open-Meteo").setMessage("open-meteo.com · CC BY 4.0\nТемпература округлена, обозначения погоды переведены.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Открыть сайт",(d,w)->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://open-meteo.com/en/license")));}
                catch(RuntimeException e){toast("open-meteo.com/en/license");}
            }).show();
    }
    private String weatherCondition(){WeatherSource.Sample s=effectiveWeather();return s==null?"":s.condition;}
    private String weatherRussian(String c){if(c.contains("snow"))return "Снег";if(c.contains("rain")||c.contains("pour"))return "Дождь";if(c.equals("sunny"))return "Ясно";if(c.equals("clear-night"))return "Ясная ночь";if(c.equals("partlycloudy"))return "Переменная облачность";if(c.contains("cloud"))return "Облачно";if(c.equals("fog"))return "Туман";if(c.contains("lightning"))return "Гроза";return "Погода";}
    private void updateText(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private void refreshClock(){if(clock==null)return;
        long now=System.currentTimeMillis(),minute=now/60000;
        if(minute!=formattedMinute){
            Date current=new Date(now);TimeZone zone=TimeZone.getDefault();
            timeFormat.setTimeZone(zone);dayFormat.setTimeZone(zone);
            clockLabel=timeFormat.format(current);dateLabel=dayFormat.format(current);formattedMinute=minute;
        }
        updateText(clock,clockLabel);updateText(date,dateLabel);
        WeatherSource.Sample sample=effectiveWeather();String c=sample==null?"":sample.condition;
        updateText(weather,sample==null?" —°":String.format(ru," %.0f°",sample.celsius).replace('-', '−'));
        updateText(weatherDesc,weatherRussian(c));
        if(weatherCredit!=null){int visibility=!panelCare.ambient&&sample!=null&&sample==webWeather?View.VISIBLE:View.GONE;if(weatherCredit.getVisibility()!=visibility)weatherCredit.setVisibility(visibility);}
        View old=((View)weather.getParent()).findViewWithTag("weather_icon");
        String ico=c.contains("snow")?"snow":c.contains("rain")||c.contains("pour")?"rain":c.equals("sunny")?"sun":c.equals("clear-night")?"moon":"cloud";
        if(old instanceof Icons)((Icons)old).setKind(ico);
    }
    private static final String WALL_SELECTION="wall_selection_v2",OWN_TOKEN="wall_own_token";
    private static final int WALL_PICK=6821;
    private String wallSelection(){
        boolean legacyHa=haEnabled()&&!prefs.getString("ha_url","").isEmpty()
            &&WallpaperPolicy.SOURCES[0].equals(prefs.getString("wall_source",WallpaperPolicy.SOURCES[0]));
        return WallpaperChoice.resolve(prefs.getString(WALL_SELECTION,""),prefs.getBoolean("personal_wall",true),
            prefs.getBoolean("wall_pack_enabled",false),legacyHa);
    }
    private String wallMenuStatus(){
        if(packBusy)return "Подготовка…";
        switch(wallSelection()){
            case WallpaperChoice.FUJI:return fujiReady?WallpaperPack.FUJI_TITLE:"Фудзи · нужно скачать";
            case WallpaperChoice.AURORA:return auroraReady?WallpaperPack.TITLE:"Сияние · нужно скачать";
            case WallpaperChoice.HA:return haEnabled()?"HAOS · "+wallStatus:"HAOS выключен · стандартный фон";
            case WallpaperChoice.LOCAL:return localWalls.ready(prefs.getString(OWN_TOKEN,""))?"Свои обои · офлайн":"Выберите файл";
            default:return "Стандартный фон";
        }
    }
    private void selectWall(String source){
        prefs.edit().putString(WALL_SELECTION,source).apply();
        wallKey="";wallWanted="";wallNext=0;wallHoldUntil=0;wallStatus="Ожидание";
        render();
    }

    private void chooseWallpaperSource(){
        if(packBusy){toast("Дождитесь подготовки обоев");return;}
        boolean hasHa=haEnabled();
        String[] options=hasHa?new String[]{"Скачать с GitHub","Home Assistant (HAOS)","Свой ZIP или картинка"}:
            new String[]{"Скачать с GitHub","Свой ZIP или картинка"};
        launcherDialog().setTitle("Наборы обоев").setItems(options,(dialog,index)->{
            if(index==0){showGithubWallpacks();return;}
            if(hasHa&&index==1){
                if(prefs.getString("ha_url","").trim().isEmpty()){toast("Сначала подключите Home Assistant");return;}
                selectWall(WallpaperChoice.HA);return;
            }
            showOwnWallOptions();
        }).setNeutralButton("Стандартный фон",(d,w)->selectWall(WallpaperChoice.BUILTIN))
            .setNegativeButton("Закрыть",null).show();
    }
    private void showGithubWallpacks(){
        String[] choices={WallpaperPack.FUJI_TITLE+(fujiReady?" · скачан":" · 1,35 МБ"),WallpaperPack.TITLE+(auroraReady?" · скачан":" · 85 КБ")};
        launcherDialog().setTitle("Скачать с GitHub").setItems(choices,(d,w)->openGithubWallpack(w==0))
            .setNegativeButton("Назад",(d,w)->chooseWallpaperSource()).show();
    }
    private void openGithubWallpack(boolean fuji){
        String source=fuji?WallpaperChoice.FUJI:WallpaperChoice.AURORA;
        WallpaperPack pack=fuji?fujiPack:wallPack;
        if(fuji?fujiReady:auroraReady){selectWall(source);return;}
        packBusy=true;render();toast("Скачиваю набор обоев");
        wallpaperImports.execute(()->{
            boolean ok=false;
            try{pack.install();ok=true;}catch(Exception ignored){}
            final boolean done=ok;
            ui.post(()->{
                if(isDestroyed())return;packBusy=false;
                if(done){
                    if(fuji)fujiReady=true;else auroraReady=true;
                    selectWall(source);toast("Обои готовы и работают без интернета");
                }else{render();toast("Не удалось скачать или проверить набор");}
            });
        });
    }
    private void showOwnWallOptions(){
        boolean ready=localWalls.ready(prefs.getString(OWN_TOKEN,""));
        if(!ready){pickWallpaperFile();return;}
        launcherDialog().setTitle("Свои обои").setItems(new String[]{"Использовать сохранённый файл","Выбрать другой файл"},(d,w)->{
            if(w==0)selectWall(WallpaperChoice.LOCAL);else pickWallpaperFile();
        }).setNegativeButton("Отмена",null).show();
    }
    private void pickWallpaperFile(){
        String[] types={"application/zip","application/x-zip-compressed","image/webp","image/jpeg","image/png"};
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,types).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(intent,WALL_PICK);}
        catch(ActivityNotFoundException e){
            intent.setAction(Intent.ACTION_GET_CONTENT);
            try{startActivityForResult(intent,WALL_PICK);}
            catch(ActivityNotFoundException unavailable){toast("На телевизоре нет приложения для выбора файлов");}
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==OVERLAY_CLOCK_PERMISSION){
            boolean granted=Settings.canDrawOverlays(this);
            prefs.edit().putBoolean(OverlayClockPolicy.ENABLED,granted).apply();
            if(!granted)toast("Часы отключены: разрешение не выдано");
            render();return;
        }
        if(request!=WALL_PICK||result!=RESULT_OK||data==null||data.getData()==null||packBusy)return;
        Uri uri=data.getData();
        String old=prefs.getString(OWN_TOKEN,"");
        packBusy=true;render();
        wallpaperImports.execute(()->{
            String ref=null;
            try{ref=localWalls.importUri(uri);}catch(Exception ignored){}
            final String next=ref;
            ui.post(()->{
                if(isDestroyed()){if(next!=null)localWalls.delete(next);return;}
                packBusy=false;
                if(next==null){render();toast("Выберите ZIP с WebP или JPG, PNG, WebP");return;}
                if(prefs.edit().putString(OWN_TOKEN,next).putString(WALL_SELECTION,WallpaperChoice.LOCAL).commit()){
                    if(!old.isEmpty()&&!old.equals(next))pictures.execute(()->localWalls.delete(old));
                    selectWall(WallpaperChoice.LOCAL);toast("Свои обои готовы");
                }else{
                    pictures.execute(()->localWalls.delete(next));
                    render();toast("Не удалось сохранить обои");
                }
            });
        });
    }
    private void checkWallpaper(){
        if(wallpaper==null||!foreground||pictures.isShutdown())return;
        if(!wallDisplayed.isEmpty()&&!wallStoreRefresh&&SystemClock.elapsedRealtime()<wallHoldUntil)return;
        Calendar now=Calendar.getInstance();int hour=now.get(Calendar.HOUR_OF_DAY);
        String mode=prefs.getString("wall_mode",WallpaperPolicy.DYNAMIC);
        String season=WallpaperPolicy.season(now.get(Calendar.MONTH)+1,prefs.getString("wall_season",WallpaperPolicy.AUTO));
        JSONObject sun=haEnabled()?ha.attrs("sun.sun"):new JSONObject();
        String period=WallpaperPolicy.time(hour,ha.isOnline()?sun.optDouble("elevation",Double.NaN):Double.NaN,sun.optBoolean("rising",hour<12),prefs.getString("wall_time",WallpaperPolicy.AUTO),mode);
        String weather=WallpaperPolicy.weather(weatherCondition(),season,prefs.getString("wall_weather",WallpaperPolicy.AUTO),mode);
        String url=prefs.getString("ha_url","");
        String source=wallSelection(),token=prefs.getString(OWN_TOKEN,"");
        boolean remote=WallpaperChoice.HA.equals(source)&&haEnabled()&&!url.isEmpty();
        int targetWidth=Math.max(1,root.getWidth()>0?root.getWidth():getResources().getDisplayMetrics().widthPixels),targetHeight=Math.max(1,root.getHeight()>0?root.getHeight():getResources().getDisplayMetrics().heightPixels);
        String suffix=WallpaperPolicy.seasonalAsset(season,hour,prefs.getString("personal_wall_phase",WallpaperPolicy.AUTO));
        String fujiKey=suffix.substring("seasonal/".length(),suffix.length()-".webp".length());
        String fallback=WallpaperPolicy.fallback(weather,period);
        long halfHour=now.getTimeInMillis()/1_800_000L;
        String key=source+"|"+(WallpaperChoice.FUJI.equals(source)?fujiKey:WallpaperChoice.LOCAL.equals(source)?token+"|"+season+"|"+hour+"|"+halfHour:
            WallpaperChoice.AURORA.equals(source)?fallback:remote?url+"|"+WallpaperPolicy.key(season,weather,period):fallback);
        key+="|"+targetWidth+"x"+targetHeight;
        final String requestKey=key;
        wallWanted=key;
        long elapsed=SystemClock.elapsedRealtime();
        if(wallBusy||(!wallStoreRefresh&&key.equals(wallKey)&&elapsed<wallNext))return;
        wallKey=key;wallNext=remote?elapsed+60_000L:LauncherTiming.NEVER;wallBusy=true;
        boolean refresh=wallStoreRefresh;wallStoreRefresh=false;
        String displayed=wallDisplayed;
        pictures.execute(()->{
            WallpaperStore.Result initial=null;
            if(remote&&displayed.isEmpty())initial=wallStore.bundled(fallback,"");
            if(initial!=null){
                final WallpaperStore.Result preview=initial;
                ui.post(()->{if(foreground&&!isDestroyed()&&requestKey.equals(wallWanted)&&SystemClock.elapsedRealtime()>=wallHoldUntil)showWallpaper(preview);else if(preview.bitmap!=null)preview.bitmap.recycle();});
            }
            String current=initial==null?displayed:initial.id;
            WallpaperStore.Result loaded=null;
            try{
                if(WallpaperChoice.FUJI.equals(source))loaded=fujiPack.load(fujiKey,current,targetWidth,targetHeight);
                else if(WallpaperChoice.AURORA.equals(source))loaded=wallPack.load(fallback,current,targetWidth,targetHeight);
                else if(WallpaperChoice.LOCAL.equals(source))loaded=localWalls.load(token,season,hour,halfHour,current,targetWidth,targetHeight);
                else if(remote){if(refresh)wallStore.forceRefresh();loaded=wallStore.load(url,true,season,weather,period,current,foreground,targetWidth,targetHeight);}
            }catch(Exception ignored){}
            final WallpaperStore.Result selected=loaded!=null?loaded:wallStore.bundled(fallback,current);
            ui.post(()->{
                wallBusy=false;
                if(!isDestroyed()&&foreground&&requestKey.equals(wallWanted)&&SystemClock.elapsedRealtime()>=wallHoldUntil){showWallpaper(selected);if(!WallpaperChoice.BUILTIN.equals(source)&&selected.id.startsWith("bundled:"))wallNext=SystemClock.elapsedRealtime()+60_000L;}
                else{if(selected.bitmap!=null)selected.bitmap.recycle();wallNext=0;}
                if(!requestKey.equals(wallWanted))checkWallpaper();scheduleWork();
            });
        });
    }
    private void showWallpaper(WallpaperStore.Result result){
        if(result.bitmap!=null){wallpaper.setImageBitmap(result.bitmap);wallDisplayed=result.id;wallpaper.setAlpha(0.7f);wallpaper.animate().alpha(1f).setDuration(450).start();}
        wallStatus=result.status;if(wallInfo!=null)updateText(wallInfo,wallMenuStatus()+"  ›");
    }
    private int idleHide(){return prefs.getInt("hide",2);}
    private void resetIdle(){
        if(!screen.equals("home"))return;
        panelCare.reset();
        restoreIdlePresentation();
    }
    // Rendering new Views must never change the session's idle state or send a standby command.
    private void restoreIdlePresentation(){
        if(!screen.equals("home"))return;
        boolean hidden=panelCare.ambient;
        int visibility=hidden?View.INVISIBLE:View.VISIBLE;
        if(dock!=null)dock.setVisibility(visibility);
        if(quick!=null)quick.setVisibility(visibility);
        if(networkButtons!=null)networkButtons.setVisibility(visibility);
        refreshReleaseUi();
        if(header!=null){
            header.animate().cancel();
            header.setTranslationX(0);
            header.setTranslationY(panelCare.position==1?u(125):panelCare.position==2?u(235):0);
        }
        if(hidden)root.clearFocus();
        shade.setBackground(panelCare.dimmed?new android.graphics.drawable.ColorDrawable(0x77000000):homeShade());
        if(television){
            if(panelCare.standbyRequested)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        refreshClock();
        refreshLive();
    }
    private void applyIdle(){
        if(!screen.equals("home")||dockMenu!=null||movingFavorite>=0||!HomeViewport.allowsPanelCare(television))return;
        boolean wasAmbient=panelCare.ambient,wasDimmed=panelCare.dimmed,wasStandby=panelCare.standbyRequested;
        int oldPosition=panelCare.position;
        boolean requestStandby=panelCare.advance(SystemClock.elapsedRealtime()-userAt,idleHide(),prefs.getInt("dim",5),prefs.getInt("sleep",15));
        if(wasAmbient!=panelCare.ambient){
            int visibility=panelCare.ambient?View.INVISIBLE:View.VISIBLE;
            if(dock!=null)dock.setVisibility(visibility);
            if(quick!=null)quick.setVisibility(visibility);
            if(networkButtons!=null)networkButtons.setVisibility(visibility);
            refreshReleaseUi();refreshClock();refreshLive();root.clearFocus();
        }
        if(oldPosition!=panelCare.position&&header!=null){
            header.animate().translationY(panelCare.position==1?u(125):panelCare.position==2?u(235):0).setDuration(500).start();
        }
        if(wasDimmed!=panelCare.dimmed)shade.setBackgroundColor(0x77000000);
        if(!wasStandby&&requestStandby){
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            String tv=prefs.getString("tv_entity","");
            if(haEnabled()&&ha.isOnline()&&prefs.getBoolean("auto_standby",false)&&tv.startsWith("media_player."))ha.service("media_player","turn_off",tv,null);
        }
    }
    private void about(){
        ImageView brand=new ImageView(this);brand.setAdjustViewBounds(true);
        brand.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.setImageResource(R.drawable.familynet_brand);
        brand.setContentDescription("Логотипы экосистемы Nekovia");
        String version="";
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
        android.app.Dialog dialog=launcherDialog().setTitle("Nekovia TV "+version)
            .setView(brand).setPositiveButton("Закрыть",null).create();
        dialog.show();
    }
    private String haOrigin(){String raw=prefs.getString("ha_url","");try{return HaOrigin.normalize(raw);}catch(Exception e){return "";}}
    private long installedVersion(){if(cachedVersion!=Long.MIN_VALUE)return cachedVersion;try{return cachedVersion=ApkValidation.versionCode(getPackageManager().getPackageInfo(getPackageName(),0));}catch(Exception e){return Long.MAX_VALUE;}}
    private HaCredentials haCredential(){return HaCredentials.read(Secrets.read(prefs,HaCredentials.ENTRY),haOrigin());}
    private boolean legacyHaCredential(){return haCredential()==null&&(prefs.contains("token_encrypted")||prefs.contains(REFRESH));}
    private void configureOnline(Pairing.Credential credential){
        if(!haEnabled()){online.configure("","","",null,"");ha.configure("","");return;}
        HaCredentials stored=haCredential();
        online.configure(haOrigin(),stored==null?"":stored.refresh,stored==null?"":stored.manual,credential,stored==null?"":stored.client);ha.configure(haOrigin(),online.access());online.refreshIfDue();
    }
    private boolean savePairCredential(String origin,Pairing.Credential c){
        try{return Secrets.commitHa(prefs.edit().putString("ha_url",origin).putString("pair_origin",origin).putBoolean("ha_enabled",true),new HaCredentials(origin,c.refresh,c.client,"").json());}catch(Exception e){return false;}
    }
    @Override public void onCredential(Pairing.Credential c){
        HaCredentials old=haCredential();
        if(old==null||old.refresh.isEmpty())return;
        if((!old.refresh.equals(c.refresh)||!old.client.equals(c.client))&&!savePairCredential(old.origin,c)){
            online.configure("","","",null,"");ha.configure("","");toast("Не удалось безопасно сохранить обновлённый вход HAOS. Подключитесь заново.");return;
        }
        ha.configure(old.origin,c.access);
    }
    @Override public void onAuthExpired(){if(Secrets.commitHa(prefs.edit(),""))configureOnline(null);else{online.configure("","","",null,"");ha.configure("","");}if(haEnabled()){toast("Вход в HAOS истёк. Подключитесь по QR заново.");if(screen.equals("settings"))render();}}
    private void warnHaCleartext(Runnable next){
        launcherDialog().setTitle("Локальный HTTP без шифрования").setMessage("Пароль и токены могут быть доступны участнику домашней сети. Используйте HTTP только в доверенной локальной сети; для внешнего подключения используйте HTTPS.")
            .setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,w)->next.run()).show();
    }
    @Override public void onRelease(ReleaseUpdate.Info next){release=next;refreshReleaseUi();}
    private void refreshReleaseUi(){
        if(updateChip!=null)updateChip.setVisibility(release!=null&&!panelCare.ambient?View.VISIBLE:View.GONE);
        if(remoteStatus!=null)updateText(remoteStatus,(downloading?"Загрузка…":release==null?"Проверить":release.name)+"  ›");
    }
    private void beginPairing(){
        final LinkedHashMap<String,String> found=new LinkedHashMap<>();
        if(!haOrigin().isEmpty())found.put(haOrigin(),"Сохранённый адрес");
        LinearLayout page=column();TextView hint=label("Ищу Home Assistant в локальной сети…",18,false);page.addView(hint);
        ScrollView scroll=new ScrollView(this);LinearLayout list=column();scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,u(240)));
        AlertDialog dialog=launcherDialog().setTitle("Подключить HAOS по QR").setView(page)
            .setNegativeButton("Отмена",null).setNeutralButton("Ввести адрес", (d,w)->{
                edit("Адрес Home Assistant","Локальный HTTP/HTTPS или внешний HTTPS",haOrigin(),false,v->{
                    try{showPairing(RemoteHttp.origin(v));}catch(Exception e){toast("Проверьте адрес. Внешнее подключение требует HTTPS.");}
                });
            }).create();
        HaDiscovery discovery=new HaDiscovery(this,(name,url)->ui.post(()->{if(!dialog.isShowing()||found.containsKey(url))return;found.put(url,name);
            Button button=new Button(this);button.setAllCaps(false);button.setText(name+" · "+url);button.setOnClickListener(v->{dialog.dismiss();showPairing(url);});list.addView(button);
            hint.setText("Выберите Home Assistant");
        }));
        for(Map.Entry<String,String> entry:found.entrySet()){
            String url=entry.getKey();Button button=new Button(this);button.setAllCaps(false);button.setText(entry.getValue()+" · "+url);button.setOnClickListener(v->{dialog.dismiss();showPairing(url);});list.addView(button);
        }
        dialog.setOnDismissListener(d->discovery.close());dialog.show();discovery.start();
        ui.postDelayed(()->{discovery.close();if(dialog.isShowing())hint.setText(found.isEmpty()?"Не найдено. Введите адрес вручную.":"Выберите Home Assistant");},12000L);
    }
    private void showPairing(String origin){
        if(origin.startsWith("http://"))warnHaCleartext(()->startPairing(origin));else startPairing(origin);
    }
    private void startPairing(String origin){
        closePairing();
        LinearLayout page=column();page.setGravity(Gravity.CENTER_HORIZONTAL);page.setPadding(u(24),u(12),u(24),u(20));
        ImageView code=new ImageView(this);code.setScaleType(ImageView.ScaleType.FIT_CENTER);
        page.addView(code,new LinearLayout.LayoutParams(u(240),u(240)));code.setVisibility(View.GONE);
        pairStatus=label("Связываюсь с Home Assistant…",19,false);pairStatus.setGravity(Gravity.CENTER);
        page.addView(pairStatus,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog.Builder builder=launcherDialog().setTitle("Подключение Nekovia TV").setView(page)
            .setNegativeButton("Отмена",null);
        if(!television)builder.setNeutralButton("Открыть вход",null);
        AlertDialog dialog=builder.create();
        pairDialog=dialog;dialog.setOnDismissListener(d->{if(pairDialog==dialog)closePairing();});
        dialog.show();
        Button browser=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if(browser!=null){browser.setEnabled(false);browser.setOnClickListener(v->{
            Pairing.Session session=pairSession;if(session==null||pairDialog!=dialog)return;
            if(session.expired()){session.cancel();pairStatus.setText("Код истёк. Создайте новый.");return;}
            pairStatus.setText("Завершите вход в браузере, затем вернитесь в Nekovia TV.");
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(session.phoneUrl())));}
            catch(RuntimeException e){pairStatus.setText("Нет браузера. Отсканируйте код другим устройством.");}
        });}
        online.io.execute(()->{
            try{
                Pairing.Session session=new Pairing.Session(origin);Bitmap qr;try{qr=session.qr(640);}catch(Exception e){session.cancel();throw e;}
                ui.post(()->{if(pairDialog!=dialog){session.cancel();return;}pairSession=session;code.setImageBitmap(qr);code.setVisibility(View.VISIBLE);
                    if(browser!=null)browser.setEnabled(true);
                    pairStatus.setText((television?"Отсканируйте код телефоном. ":"Нажмите «Открыть вход» или отсканируйте код другим устройством. ")+
                        "Телефон должен быть в одной сети с телевизором. Войдите в Home Assistant обычным пользователем. Код действует 5 минут.");
                    pollPairing(dialog,session);});
            }catch(Exception e){ui.post(()->{if(pairDialog==dialog)pairStatus.setText("Не удалось открыть локальное подключение. Проверьте адрес HAOS и сеть.");});}
        });
    }
    private void pollPairing(AlertDialog dialog,Pairing.Session session){
        if(pairSession!=session||pairDialog!=dialog)return;
        if(session.expired()){session.cancel();pairStatus.setText("Код истёк или отменён. Создайте новый.");return;}
        online.io.execute(()->{
            try {
                Pairing.Credential credential=session.pollVerified();
                ui.post(()->{if(pairDialog!=dialog||pairSession!=session||session.expired()){
                        session.cancel();if(pairDialog==dialog&&pairSession==session)pairStatus.setText("Код истёк. Создайте новый.");return;
                    }
                    if(credential==null){ui.postDelayed(()->pollPairing(dialog,session),2200);return;}
                    HaCredentials old=haCredential();
                    if(!session.commit(credential,()->savePairCredential(session.origin,credential))){pairStatus.setText("Код истёк или не удалось безопасно сохранить подключение.");return;}
                    configureOnline(credential);if(foreground)ha.resume();resetForecast();
                    if(old!=null&&!old.refresh.isEmpty()&&!old.refresh.equals(credential.refresh))revokeLater(old.origin,old.refresh);
                    closePairing();render();toast("Home Assistant подключён.");
                });
            }catch(RemoteHttp.Status e){
                if(e.code>=500||e.code==429){schedulePairRetry(dialog,session);return;}
                ui.post(()->{if(pairDialog!=dialog||pairSession!=session)return;
                    Button browser=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);if(browser!=null)browser.setEnabled(false);
                    pairStatus.setText(e.code==403?"Подключение не разрешено. Создайте новый QR и войдите обычным пользователем HAOS без прав администратора.":
                        "Лаунчер не смог завершить вход (HTTP "+e.code+"). Создайте новый код.");
                });}
            catch(Exception e){schedulePairRetry(dialog,session);}
        });
    }
    private void schedulePairRetry(AlertDialog dialog,Pairing.Session session){
        ui.post(()->{if(pairDialog!=dialog||pairSession!=session)return;
            if(session.expired()){pairStatus.setText("Не удалось завершить одноразовый вход. Создайте новый QR.");return;}
            pairStatus.setText("Связь с HAOS прервалась. Повторяю попытку…");
            ui.postDelayed(()->pollPairing(dialog,session),3000);
        });
    }
    private void revokeLater(String origin,String refresh){Pairing.cleanup(origin,refresh);}
    private void closePairing(){
        AlertDialog dialog=pairDialog;Pairing.Session session=pairSession;pairDialog=null;pairSession=null;pairStatus=null;
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
        if(session!=null)session.cancel();
    }
    private void detachPairing(){
        launcherDialog().setTitle("Отключить Home Assistant?").setMessage("Настройки телевизора сохранятся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Отключить",(d,w)->{
                HaCredentials old=haCredential();
                if(!Secrets.commitHa(prefs.edit(),"")){toast("Не удалось удалить подключение");return;}configureOnline(null);render();
                if(old!=null&&!old.refresh.isEmpty())revokeLater(old.origin,old.refresh);
            }).show();
    }
    private void downloadUpdate(){
        if(downloading||release==null)return;
        if(!getPackageManager().canRequestPackageInstalls()){
            launcherDialog().setTitle("Разрешение обновления").setMessage("Разрешите Nekovia TV устанавливать приложения, затем нажмите «Обновить» ещё раз.")
                .setNegativeButton("Отмена",null).setPositiveButton("Открыть настройки",(d,w)->{
                    try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
                    catch(Exception e){toast("Откройте настройки безопасности Google TV");}
                }).show();return;
        }
        final ReleaseUpdate.Info expected=release;
        downloading=true;refreshReleaseUi();toast("Скачиваю "+expected.name);
        online.downloadIo.execute(()->{
            String error=null;
            try{ReleaseUpdate.download(getApplicationContext(),expected);}
            catch(Exception e){error="Не удалось скачать или проверить APK";}
            final String result=error;
            ui.post(()->{if(isDestroyed())return;downloading=false;refreshReleaseUi();
                if(!foreground)return;
                if(result!=null){toast(result);return;}
                installUpdate();
            });
        });
    }
    private void installUpdate(){try{Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(Uri.parse("content://"+getPackageName()+".update/apk"),"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){toast("Не удалось открыть системный установщик Android");}}
}
