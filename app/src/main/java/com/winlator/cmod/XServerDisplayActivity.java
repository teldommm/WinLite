package com.winlator.cmod;

import com.winlator.cmod.ui.UiStrings;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.graphics.Rect;
import android.util.Rational;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.compose.ui.platform.ComposeView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.preference.PreferenceManager;

import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.container.SaveProfiles;
import com.winlator.cmod.container.SaveRegistry;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.contentdialog.DXVKConfig;
import com.winlator.cmod.contentdialog.DebugDialog;
import com.winlator.cmod.contentdialog.GraphicsDriverConfig;
import com.winlator.cmod.contentdialog.WineD3DConfig;
import com.winlator.cmod.contents.ContentProfile;
import com.winlator.cmod.contents.ContentsManager;
import com.winlator.cmod.contents.AdrenotoolsManager;
import com.winlator.cmod.core.AppUtils;
import com.winlator.cmod.core.DebugLogFile;
import com.winlator.cmod.core.DefaultVersion;
import com.winlator.cmod.core.GpuTurbo;
import com.winlator.cmod.core.EnvVars;
import com.winlator.cmod.core.GpuSpoof;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.ShortcutCompanionProgram;
import com.winlator.cmod.core.GPUInformation;
import com.winlator.cmod.core.GameSaveManager;
import com.winlator.cmod.core.KeyValueSet;
import com.winlator.cmod.core.OnExtractFileListener;
import com.winlator.cmod.core.OpenGLDriverDefaults;
import com.winlator.cmod.core.OpenGLDriverLoader;
import com.winlator.cmod.core.PreloaderDialog;
import com.winlator.cmod.core.ProcessHelper;
import com.winlator.cmod.core.StringUtils;
import com.winlator.cmod.core.ThreadPlacementController;
import com.winlator.cmod.core.TarCompressorUtils;
import com.winlator.cmod.core.WineInfo;
import com.winlator.cmod.core.WineRegistryEditor;
import com.winlator.cmod.core.WineRequestHandler;
import com.winlator.cmod.core.WineStartMenuCreator;
import com.winlator.cmod.core.WineThemeManager;
import com.winlator.cmod.core.WineUtils;
import com.winlator.cmod.core.WinlatorLogcatLogger;
import com.winlator.cmod.inputcontrols.ControlsProfile;
import com.winlator.cmod.inputcontrols.ExternalController;
import com.winlator.cmod.inputcontrols.InputControlsManager;
import com.winlator.cmod.math.Mathf;
import com.winlator.cmod.math.XForm;
import com.winlator.cmod.midi.MidiHandler;
import com.winlator.cmod.midi.MidiManager;
import com.winlator.cmod.ui.GraphicsPanelCallbacks;
import com.winlator.cmod.ui.GraphicsPanelState;
import com.winlator.cmod.ui.GraphicsSidebarPanelHost;
import com.winlator.cmod.ui.GraphicsSidebarPanelKt;
import com.winlator.cmod.ui.HudPanelCallbacks;
import com.winlator.cmod.ui.toast.WinToast;
import com.winlator.cmod.ui.inputcontrols.ControlsEditorController;
import com.winlator.cmod.ui.HudPanelState;
import com.winlator.cmod.ui.HudSidebarPanelHost;
import com.winlator.cmod.ui.InputPanelCallbacks;
import com.winlator.cmod.ui.InputPanelState;
import com.winlator.cmod.ui.InputProfileOption;
import com.winlator.cmod.ui.InputSidebarPanelHost;
import com.winlator.cmod.ui.ScreenPanelCallbacks;
import com.winlator.cmod.ui.ScreenSidebarPanelHost;
import com.winlator.cmod.ui.ThemedLoadingOverlayHost;
import com.winlator.cmod.ui.SidebarRailCallbacks;
import com.winlator.cmod.ui.IngameSidebarController;
import com.winlator.cmod.ui.IngameSidebarHost;
import com.winlator.cmod.ui.SidebarRailItemData;
import com.winlator.cmod.ui.SidebarRailState;
import com.winlator.cmod.ui.TaskManagerCallbacks;
import com.winlator.cmod.ui.TaskManagerPanelHost;
import com.winlator.cmod.ui.TaskManagerPanelState;
import com.winlator.cmod.ui.ThemedAlertHost;
import com.winlator.cmod.ui.WfgSettings;
import com.winlator.cmod.widget.FrameRating;
import com.winlator.cmod.widget.WinlatorHUD;
import com.winlator.cmod.widget.InputControlsView;
import com.winlator.cmod.widget.MagnifierView;
import com.winlator.cmod.widget.TouchpadView;
import com.winlator.cmod.widget.XServerRendererView;
import com.winlator.cmod.widget.VulkanXServerView;
import com.winlator.cmod.winhandler.GamepadMode;
import com.winlator.cmod.winhandler.MouseEventFlags;
import com.winlator.cmod.winhandler.TaskManagerSidebar;
import com.winlator.cmod.winhandler.WinHandler;
import com.winlator.cmod.xconnector.UnixSocketConfig;
import com.winlator.cmod.xenvironment.ImageFs;
import com.winlator.cmod.xenvironment.XEnvironment;
import com.winlator.cmod.xenvironment.components.ALSAServerComponent;
import com.winlator.cmod.directaudio.DirectAudioDriver;
import com.winlator.cmod.xenvironment.components.GuestProgramLauncherComponent;
import com.winlator.cmod.xenvironment.components.PulseAudioComponent;
import com.winlator.cmod.xenvironment.components.SysVSharedMemoryComponent;
import com.winlator.cmod.xenvironment.components.XServerComponent;
import com.winlator.cmod.xserver.Pointer;
import com.winlator.cmod.xserver.ScreenInfo;
import com.winlator.cmod.xserver.SurfaceFormat;
import com.winlator.cmod.xserver.XServer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cn.sherlock.com.sun.media.sound.SF2Soundbank;
import com.winlator.cmod.core.AppDefaults;

public class XServerDisplayActivity extends AppCompatActivity {

    private static final HashMap<String, Boolean> WINE_XRANDR_SUPPORT_CACHE = new HashMap<>();
    private final AtomicBoolean exiting = new AtomicBoolean(false);
    // The running session, for the notification's Exit action. Set in onCreate, cleared in onDestroy.
    private static volatile XServerDisplayActivity current;
    // Exit() ends the process instead of coming back to the library (the Exit action).
    private volatile boolean quitAfterExit;

    public static String NOTIFICATION_CHANNEL_ID = "Winlator";
    public static int NOTIFICATION_ID = -1;
    private XServerRendererView xServerView;
    private InputControlsView inputControlsView;
    private TouchpadView touchpadView;
    private XEnvironment environment;
    private DrawerLayout drawerLayout;
    private ContainerManager containerManager;
    protected Container container;
    private XServer xServer;
    private InputControlsManager inputControlsManager;
    private ImageFs imageFs;
    private FrameRating classicHud = null;
    private WinlatorHUD modernHud = null;
    private Runnable editInputControlsCallback;
    // Profile id the controls editor reported on exit (-1: none, e.g. the Input Controls screen).
    private int editorResultProfileId = -1;
    private Runnable refreshInputPanel;
    // In-game controls editor: grid + floating toolbar over the running game (see
    // startInGameControlsEditor). Non-null exactly while it is open.
    private ControlsEditorController controlsEditor;
    private FrameLayout controlsEditorHost;
    // True when the editor froze a game that was running, so closing it thaws exactly that.
    private boolean controlsEditorFroze = false;
    private Shortcut shortcut;
    private boolean graphicsUpscalerEnabled;
    private int graphicsUpscalerModeIndex;
    private int graphicsPostFxModeIndex;
    private int graphicsSharpnessPercent = 50;
    private int graphicsReshadeStrength = 65;
    // WFG frame generation: the quality index is what gets saved (never reorder);
    // GraphicsSidebarPanel lists the same positions. Mode and target FPS settings live in WfgSettings.
    private static final int[] WFG_FLOW_SIDES = {180, 220};
    // Per quality index as well: Fast also takes the cheaper interpolation (bilinear warp, one
    // source step), Balanced the Catmull-Rom warp with two.
    private static final boolean[] WFG_FAST_INTERP = {true, false};
    // Id of the bundled assets/graphics_driver/wrapper_wl.tzst; bump it with every new wrapper build.
    private static final String WRAPPER_BUILD_ID = "becf2a03";
    private String graphicsDriver = Container.DEFAULT_GRAPHICS_DRIVER;
    private HashMap<String, String> graphicsDriverConfig;
    private String audioDriver = Container.DEFAULT_AUDIO_DRIVER;
    private String emulator = Container.DEFAULT_EMULATOR;
    private String dxwrapper = Container.DEFAULT_DXWRAPPER;
    private KeyValueSet dxwrapperConfig;
    private String startupSelection;
    private WineInfo wineInfo;
    private final EnvVars envVars = new EnvVars();
    private boolean firstTimeBoot = false;
    private SharedPreferences preferences;
    private OnExtractFileListener onExtractFileListener;
    private WinHandler winHandler;
    private TaskManagerSidebar taskManagerSidebar;
    private SidebarRailState sidebarRailState;
    private IngameSidebarController ingameSidebar;
    private WineRequestHandler wineRequestHandler;
    // Cursor Speed (pref "cursor_speed"): one shared speed for the finger on the touch area,
    // Trackpad elements, mouse-move buttons and a captured physical mouse (nobody plays with
    // both at once). The active profile doesn't multiply it.
    private float globalCursorSpeed = 1.0f;
    private final com.winlator.cmod.math.MotionAccumulator capturedMouseMotion = new com.winlator.cmod.math.MotionAccumulator();
    // Touch surface mode (sidebar "Touch Mode"); starts from the shortcut's Touch Mode
    // (stored as simTouchScreen). Sidebar changes last for this session only — the shortcut is never rewritten
    // from in-game (its editor's Input tab stays the one place that sets the default).
    private int touchMode = TouchpadView.MODE_TRACKPAD;
    private float refreshRate = 60.0f;
    private MagnifierView magnifierView;
    private DebugDialog debugDialog;
    private WinlatorLogcatLogger winlatorLogcatLogger;
    private String rendererLogPath;
    private short taskAffinityMask = 0;
    private short taskAffinityMaskWoW64 = 0;
    /** Windows PID -> mask already sent by assignTaskAffinity. */
    private final HashMap<Integer, Integer> assignedAffinity = new HashMap<>();
    private String wineCpuTopologyValue = "";
    private int frameRatingWindowId = -1;

    private int activeRendererWindowId = -1;
    private String lastRendererName = null;
    private String lastGpuName = null;
    private boolean cursorLock;
    private final float[] xform = XForm.getInstance();
    private ContentsManager contentsManager;
    private boolean navigationFocused = false;
    private MidiHandler midiHandler;
    private String midiSoundFont = "";
    private String lc_all = "";
    private String vkbasaltConfig = "";
    PreloaderDialog preloaderDialog = null;
    private Runnable configChangedCallback = null;
    // Manual pause from the sidebar. Outranks the background suspend: coming back to the app must
    // not wake a game the player paused.
    private boolean isPaused = false;
    // True only while onPause() actually froze the game (setting on, not PiP, not already paused),
    // so onResume() thaws exactly what it froze.
    private boolean backgroundSuspended = false;
    private boolean isRelativeMouseMovement = false;
    private boolean isMouseDisabled = false;
    // Like Relative/Disable Mouse: starts from the shortcut ("tapToClick", on unless "0"),
    // the sidebar changes it for the session only.
    private boolean isTapToClickEnabled = true;
    // Per-game "hideCursor" extra: keep the mouse input but draw no cursor at all (games with
    // their own software cursor, titles that never hide the Windows one). Composes with the
    // touch-mode rules in isDrawnCursorVisible().
    private boolean hideCursor = false;
    // Touchscreen Timeout: controls fade out after 5 s idle, the next touch only brings them
    // back. Global pref like its Controls-card neighbours (show controls, haptics): the sidebar
    // switch saves it.
    private boolean isTouchscreenTimeout = false;
    // Resolved once in onCreate; drives the Wine joystick registry keys and whether any fake
    // gamepad node is created at all (GamepadMode.NONE).
    private int gamepadMode = GamepadMode.BOTH;
    private boolean simulateTouchScreen = false;

    private SensorManager sensorManager;

    private long startTime;
    private SharedPreferences playtimePrefs;
    private String shortcutName;
    private Handler handler;
    private boolean ownsPrefixLease;
    private volatile boolean ownsSteamSessionPause;
    public void markSteamSessionPaused() { ownsSteamSessionPause = true; }
    public void exitSteamLaunchFailure() { exitSteamLaunchFailure(false); }
    /** [relaunch] starts the same game again once Wine has been torn down (Steam Cloud "Retry" / "Launch without syncing"). */
    public void exitSteamLaunchFailure(boolean relaunch) {
        relaunchAfterExit = relaunch;
        exit();
    }
    private volatile boolean relaunchAfterExit;
    private Runnable savePlaytimeRunnable;
    private static final long SAVE_INTERVAL_MS = 1000;

    private boolean isDarkMode;

    private String screenEffectProfile;

    private GuestProgramLauncherComponent guestProgramLauncherComponent;
    private ThreadPlacementController threadPlacementController;
    private EnvVars overrideEnvVars;

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (configChangedCallback != null) {
            configChangedCallback.run();
            configChangedCallback = null;
        }
    }

    private android.hardware.display.DisplayManager.DisplayListener randrDisplayListener;

    private void advertisePanelRefreshRates() {
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode[] modes = display.getSupportedModes();
        if (modes == null || modes.length == 0) return;

        java.util.TreeSet<Short> distinct =
                new java.util.TreeSet<>(java.util.Collections.reverseOrder());
        for (android.view.Display.Mode mode : modes) {
            short hz = (short)Math.round(mode.getRefreshRate());
            if (hz > 0) distinct.add(hz);
        }
        if (distinct.isEmpty()) return;

        short[] rates = new short[distinct.size()];
        int index = 0;
        for (short hz : distinct) rates[index++] = hz;

        short activeRate = (short)Math.round(display.getRefreshRate());
        xServer.setRefreshRates(rates, activeRate);

        // Keep the current rate in step with the panel: its mode changes with the system setting
        // and with the modes WinLite asks for (WFG, FPS limit).
        if (randrDisplayListener == null) {
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager)
                    getSystemService(DISPLAY_SERVICE);
            if (dm != null) {
                final int displayId = display.getDisplayId();
                randrDisplayListener = new android.hardware.display.DisplayManager.DisplayListener() {
                    @Override public void onDisplayAdded(int id) {}
                    @Override public void onDisplayRemoved(int id) {}
                    @Override public void onDisplayChanged(int id) {
                        if (id != displayId || xServer == null) return;
                        android.view.Display d = dm.getDisplay(id);
                        if (d != null) xServer.setActiveRate((short)Math.round(d.getRefreshRate()));
                    }
                };
                dm.registerDisplayListener(randrDisplayListener,
                        new android.os.Handler(android.os.Looper.getMainLooper()));
            }
        }
        Log.d("XServerDisplayActivity", "RandR advertising refresh rates "
                + java.util.Arrays.toString(rates) + ", active=" + activeRate);
    }

    private float pickHighestRefreshRate() {
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode[] modes = display.getSupportedModes();

        float maxRefresh = 0f;

        for (android.view.Display.Mode mode : modes) {
            if (mode.getRefreshRate() > maxRefresh)
                maxRefresh = mode.getRefreshRate();
        }

        Log.d("XServerDisplayActivity", "Picking refresh rate " + maxRefresh);

        return maxRefresh;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = this;
        AppUtils.hideSystemUI(this);
        AppUtils.keepScreenOn(this);

        setContentView(R.layout.xserver_display_activity);

        preloaderDialog = new PreloaderDialog(this);
        preferences = PreferenceManager.getDefaultSharedPreferences(this);

        if (preferences.getBoolean("high_refresh_rate_mode", false)) {
            android.view.WindowManager.LayoutParams params = getWindow().getAttributes();
            params.preferredRefreshRate = pickHighestRefreshRate();
            refreshRate = params.preferredRefreshRate;
            getWindow().setAttributes(params);
        } else {
            android.view.Display display = getWindowManager().getDefaultDisplay();
            refreshRate = display.getRefreshRate();
        }

        cursorLock = preferences.getBoolean("cursor_lock", true);

        isDarkMode = preferences.getBoolean("dark_mode", false);

        boolean isOpenWithAndroidBrowser = preferences.getBoolean("open_with_android_browser", false);
        boolean isShareAndroidClipboard = preferences.getBoolean("share_android_clipboard", false);

        startTime = System.currentTimeMillis();

        handler = new Handler(Looper.getMainLooper());
        savePlaytimeRunnable = new Runnable() {
            @Override
            public void run() {
                savePlaytimeData();
                handler.postDelayed(this, SAVE_INTERVAL_MS);
            }
        };
        handler.postDelayed(savePlaytimeRunnable, SAVE_INTERVAL_MS);

        contentsManager = new ContentsManager(this);
        contentsManager.syncContents();

        drawerLayout = findViewById(R.id.DrawerLayout);
        drawerLayout.setOnApplyWindowInsetsListener(
                (view, windowInsets) -> windowInsets.replaceSystemWindowInsets(0, 0, 0, 0));
        drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        // The default scrim is 60% black, heavy for a panel that covers a small part of the game.
        drawerLayout.setScrimColor(0x52000000);
        drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            // The panel fades with the slide, but faster than the slide itself (fully visible at
            // ~55% of the way): opening, it is solid before it stops; closing, it is gone well
            // before the slide ends, so closing reads as quicker than DrawerLayout's fixed
            // ~500ms settle (not configurable).
            @Override
            public void onDrawerSlide(View drawerView, float slideOffset) {
                drawerView.setAlpha(Math.min(1f, slideOffset * 1.8f));
            }

            @Override
            public void onDrawerOpened(View drawerView) {
                openSidebarPanel(activeSidebarPanelId);
            }

            @Override
            public void onDrawerClosed(View drawerView) {
                onSidebarClosed();
            }
        });

        boolean enableLogs = preferences.getBoolean("enable_wine_debug", false)
                || preferences.getBoolean("enable_box64_logs", false);

        wireSidebarListeners(enableLogs);

        imageFs = ImageFs.find(this);

        File devInputDir = new File(imageFs.getRootDir(), "dev/input");
        if (devInputDir.exists() || devInputDir.mkdirs()) {
            for (int i = 0; i < 4; i++) {
                File eventFile = new File(devInputDir, "event" + i);
                if (eventFile.exists())
                    eventFile.delete();
            }
        }

        winHandler = new WinHandler(this);
        wineRequestHandler = new WineRequestHandler(this);
        winHandler.setFakeInputPath(devInputDir.getAbsolutePath());

        String screenSize = Container.DEFAULT_SCREEN_SIZE;
        containerManager = new ContainerManager(this);
        container = containerManager.getContainerById(getIntent().getIntExtra("container_id", 0));

        String shortcutPath = getIntent().getStringExtra("shortcut_path");
        Log.d("XServerDisplayActivity", "Shortcut Path: " + shortcutPath);

        int containerId = getIntent().getIntExtra("container_id", 0);
        Log.d("XServerDisplayActivity", "Container ID from Intent: " + containerId);
        if (containerId == 0) {
            Log.d("XServerDisplayActivity", "Container ID is 0, attempting to parse from .desktop file");

        }

        if (containerId == 0 && shortcutPath != null && !shortcutPath.isEmpty()) {
            File shortcutFile = new File(shortcutPath);
            containerId = parseContainerIdFromDesktopFile(shortcutFile);
            Log.d("XServerDisplayActivity", "Parsed Container ID from .desktop file: " + containerId);
        }

        playtimePrefs = getSharedPreferences("playtime_stats", MODE_PRIVATE);
        shortcutName = getIntent().getStringExtra("shortcut_name");

        if (shortcutPath != null && !shortcutPath.isEmpty()) {
            if (shortcutName == null || shortcutName.isEmpty()) {
                shortcutName = parseShortcutNameFromDesktopFile(new File(shortcutPath));
                Log.d("XServerDisplayActivity", "Parsed Shortcut Name from .desktop file: " + shortcutName);
            }
        } else {
            Log.d("XServerDisplayActivity", "No shortcut path provided, skipping shortcut parsing.");
        }

        incrementPlayCount();

        Log.d("XServerDisplayActivity", "Final Container ID: " + containerId);

        container = containerManager.getContainerById(containerId);

        if (container == null) {
            Log.e("XServerDisplayActivity", "Failed to retrieve container with ID: " + containerId);
            finish();
            return;
        }

        if (!com.winlator.cmod.core.ContainerSessionGate.start(container.id)) {
            android.widget.Toast.makeText(this, "This container is busy applying components.", android.widget.Toast.LENGTH_LONG).show();
            finish(); return;
        }
        ownsPrefixLease = true;
        containerManager.activateContainer(container);

        if (shortcutPath != null && !shortcutPath.isEmpty()) {
            File shortcutFile = new File(shortcutPath);
            if (!shortcutFile.isFile()) {
                finish();
                return;
            }
            shortcut = new Shortcut(container, shortcutFile);
            if (!com.winlator.cmod.steam.SteamLaunch.canLaunch(this, shortcut)) {
                android.widget.Toast.makeText(this, "Configure the Steam game first, then enable Steam and sign in if required.", android.widget.Toast.LENGTH_LONG).show();
                finish(); return;
            }
        }

        taskAffinityMask = (short) ProcessHelper.getAffinityMask(container.getCPUList(true));
        taskAffinityMaskWoW64 = (short) ProcessHelper.getAffinityMask(container.getCPUListWoW64(true));

        String affinityCpuList = container.getCPUList(true);

        if (shortcut != null) {
            affinityCpuList = shortcut.getExtra("cpuList", container.getCPUList(true));
            taskAffinityMask = (short) ProcessHelper.getAffinityMask(affinityCpuList);
            taskAffinityMaskWoW64 = taskAffinityMask;
        }

        boolean syncCpuTopology = shortcut != null
                ? shortcut.getExtra("syncCpuTopology", container.isSyncCpuTopology() ? "1" : "").equals("1")
                : container.isSyncCpuTopology();

        wineCpuTopologyValue = "";
        if (syncCpuTopology && affinityCpuList != null && !affinityCpuList.isEmpty()) {
            int coreCount = affinityCpuList.split(",").length;
            wineCpuTopologyValue = coreCount + ":" + affinityCpuList;
        }

        String wmClass = shortcut != null ? shortcut.getExtra("wmClass", "") : "";
        Log.d("XServerDisplayActivity", "Startup wmClass: " + wmClass);

        firstTimeBoot = container.getExtra("imgVersion").isEmpty();

        String wineVersion = container.getWineVersion();
        wineInfo = WineInfo.fromIdentifier(this, contentsManager, wineVersion);

        imageFs.setWinePath(wineInfo.path);

        ProcessHelper.removeAllDebugCallbacks();
        boolean enableWinlatorLogs = preferences.getBoolean("enable_winlator_logs", false);
        if (enableLogs || enableWinlatorLogs) DebugLogFile.setFilename(getExecutable());
        if (enableLogs) {
            ProcessHelper.addDebugCallback(debugDialog = new DebugDialog(this));
        }
        if (enableWinlatorLogs) {
            winlatorLogcatLogger = new WinlatorLogcatLogger(DebugLogFile.getWinlatorLogFile(this));
            winlatorLogcatLogger.start();
            ProcessHelper.addDebugCallback(winlatorLogcatLogger);
        }

        graphicsDriver = container.getGraphicsDriver();
        String graphicsDriverConfig = container.getGraphicsDriverConfig();
        audioDriver = Container.normalizeAudioDriver(container.getAudioDriver());
        emulator = container.getEmulator();
        midiSoundFont = container.getMIDISoundFont();
        dxwrapper = container.getDXWrapper();
        String dxwrapperConfig = container.getDXWrapperConfig();
        screenSize = container.getScreenSize();
        // Gamepad API (Exclusive Input + Enable XInput/DInput, shortcut overrides container).
        gamepadMode = GamepadMode.resolve(container, shortcut);
        winHandler.setGamepadEnabled(gamepadMode != GamepadMode.NONE);
        lc_all = container.getLC_ALL();

        Intent intent = getIntent();
        Log.d("XServerDisplayActivity", "Intent Extras: " + intent.getExtras());

        if (shortcut != null) {
            shortcut.putExtra("lastRunAt", String.valueOf(System.currentTimeMillis()));
            shortcut.saveData();

            graphicsDriver = shortcut.getExtra("graphicsDriver", container.getGraphicsDriver());
            graphicsDriverConfig = shortcut.getExtra("graphicsDriverConfig", container.getGraphicsDriverConfig());
            audioDriver = Container.normalizeAudioDriver(shortcut.getExtra("audioDriver", container.getAudioDriver()));
            emulator = shortcut.getExtra("emulator", container.getEmulator());
            dxwrapper = shortcut.getExtra("dxwrapper", container.getDXWrapper());
            dxwrapperConfig = shortcut.getExtra("dxwrapperConfig", container.getDXWrapperConfig());
            screenSize = shortcut.getExtra("screenSize", container.getScreenSize());
            lc_all = shortcut.getExtra("lc_all", container.getLC_ALL());
            midiSoundFont = shortcut.getExtra("midiSoundFont", container.getMIDISoundFont());
            String sharpnessEffect = shortcut.getExtra("sharpnessEffect", "None");
            if (!sharpnessEffect.equals("None")) {
                double sharpnessLevel = Double.parseDouble(shortcut.getExtra("sharpnessLevel", "100"));
                double sharpnessDenoise = Double.parseDouble(shortcut.getExtra("sharpnessDenoise", "100"));
                vkbasaltConfig = "effects=" + sharpnessEffect.toLowerCase() + ";" + "casSharpness="
                        + sharpnessLevel / 100 + ";" + "dlsSharpness=" + sharpnessLevel / 100 + ";" + "dlsDenoise="
                        + sharpnessDenoise / 100 + ";" + "enableOnLaunch=True";
            }

            simulateTouchScreen = shortcut.getExtra("simTouchScreen").equals("1");
            isRelativeMouseMovement = shortcut.getExtra("enableRelativeMouse").equals("1");
            isMouseDisabled = shortcut.getExtra("disableMouse").equals("1");
            isTapToClickEnabled = !shortcut.getExtra("tapToClick").equals("0");
            hideCursor = shortcut.getExtra("hideCursor").equals("1");
        }

        this.graphicsDriverConfig = GraphicsDriverConfig.parseGraphicsDriverConfig(graphicsDriverConfig);
        this.dxwrapperConfig = DXVKConfig.parseConfig(dxwrapperConfig);

        // Architecture guard: DXVK/VKD3D builds with "arm64ec" in the name only run on
        // arm64 (WoW) Wine. A shortcut moved from an arm64 container keeps its own
        // dxwrapperConfig extra, so on an x86 container it would name an arm build that
        // cannot work there. Fall back to the container's own choice, then to the default.
        boolean arm64Wine = container.getWineVersion().toLowerCase().contains("arm64ec");
        if (!arm64Wine) {
            KeyValueSet containerWrapperConfig = DXVKConfig.parseConfig(container.getDXWrapperConfig());
            String[] versionKeys = {"version", "vkd3dVersion"};
            for (String key : versionKeys) {
                if (this.dxwrapperConfig.get(key).toLowerCase().contains("arm64ec")) {
                    String fallback = containerWrapperConfig.get(key);
                    if (fallback.toLowerCase().contains("arm64ec") || fallback.isEmpty())
                        fallback = key.equals("version") ? DefaultVersion.DXVK : DefaultVersion.VKD3D;
                    this.dxwrapperConfig.put(key, fallback);
                }
            }
        }

        // Same carryover guard for the audio driver: DirectAudio ships arm64ec-only builds
        // (proton-9/11-*-arm64ec). A shortcut moved from an arm64 container keeps its own
        // audioDriver extra, which on any other Wine cannot load — and the registry would
        // still name it, leaving the game silent.
        if (DirectAudioDriver.INSTANCE.isSelected(audioDriver)
                && DirectAudioDriver.INSTANCE.flavorOf(wineInfo.identifier()) == null) {
            audioDriver = container.getAudioDriver();
            if (DirectAudioDriver.INSTANCE.isSelected(audioDriver)) audioDriver = Container.DEFAULT_AUDIO_DRIVER;
        }

        if (!wineInfo.isWin64()) {
            onExtractFileListener = (file, size) -> {
                String path = file.getPath();
                if (path.contains("system32/"))
                    return null;
                return new File(path.replace("syswow64/", "system32/"));
            };
        }

        boolean removeLoadingBarWhenBootingGames = PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("remove_loading_bar_when_booting_games", false);
        if (!removeLoadingBarWhenBootingGames) preloaderDialog.show(R.string.starting_up);

        inputControlsManager = new InputControlsManager(this);
        // Vulkan is now the only X-server renderer; XServer only needs the surface format
        // (still driven by the container/shortcut's surfaceFormat setting).
        xServer = new XServer(new ScreenInfo(screenSize), getSelectedSurfaceFormat());
        xServer.setWinHandler(winHandler);
        xServer.setRelativeMouseMovement(isRelativeMouseMovement);
        // Touch Mode Off: no mouse input at all, from any source (see XServer.setMouseDisabled).
        xServer.setMouseDisabled(isMouseDisabled);
        advertisePanelRefreshRates();

        boolean[] winStarted = { false };

        xServer.addListener(new XServer.Listener() {
            @Override
            public void onUpdateWindowContent(int window, int frames, long timeNs) {
                if (!winStarted[0] && xServer.isApplicationWindow(window)) {
                    if (isDrawnCursorVisible()) {
                        xServerView.setCursorVisible(true);
                    }
                    preloaderDialog.closeOnUiThread();
                    winStarted[0] = true;
                }

                if (frameRatingWindowId == window) {
                    if (classicHud != null) classicHud.update(frames, timeNs, false);
                    if (modernHud != null) modernHud.onFrames(frames, timeNs, false);
                } else if (frameRatingWindowId == -1 && lastRendererName != null
                        && xServer.isApplicationWindow(window)
                        && ((modernHud != null && modernHud.isUserEnabled())
                         || (classicHud != null && classicHud.getVisibility() == View.VISIBLE))) {

                    frameRatingWindowId = window;
                    activeRendererWindowId = window;
                    if (xServerView != null) xServerView.setFpsWindowId(window);
                    if (classicHud != null) classicHud.update(frames, timeNs, false);
                    if (modernHud != null) modernHud.onFrames(frames, timeNs, false);
                    syncClassicHudRenderer();
                    syncModernHudRenderer();
                }
            }

            @Override
            public void onMapWindow(int window) {
                assignTaskAffinity(window);
            }

            @Override
            public void onModifyWindowProperty(int window, int atom) {
                changeFrameRatingVisibility(window, xServer.getAtomName(atom));
            }

            @Override
            public void onDestroyWindow(int window) {
                changeFrameRatingVisibility(window, null);
            }
        });

        if (!midiSoundFont.equals("")) {
            try {
                final InputStream in;
                if (midiSoundFont.equals(MidiManager.DEFAULT_SF2_FILE)) {
                    in = getAssets().open(MidiManager.SF2_ASSETS_DIR + "/" + midiSoundFont);
                } else {
                    in = null;
                }
                MidiManager.OnMidiLoadedCallback callback = new MidiManager.OnMidiLoadedCallback() {
                    @Override
                    public void onSuccess(SF2Soundbank soundbank) {
                        midiHandler = new MidiHandler();
                        midiHandler.setSoundBank(soundbank);
                        midiHandler.start();
                    }

                    @Override
                    public void onFailed(Exception e) {
                        if (in != null) {
                            try {
                                in.close();
                            } catch (Exception e2) {
                            }
                        }
                    }
                };
                if (midiSoundFont.equals(MidiManager.DEFAULT_SF2_FILE)) {
                    MidiManager.load(in, callback);
                } else {
                    MidiManager.load(new File(MidiManager.getSoundFontDir(this), midiSoundFont), callback);
                }
            } catch (Exception e) {
            }
        }

        String controlsProfile = shortcut != null ? shortcut.getExtra("controlsProfile", "") : "";

        // Keep the keep-alive foreground service running for the whole session and switch its
        // (single) notification to the game. It used to be stopped here and replaced by a plain
        // notification, which left a minimized game unprotected. exit() restarts the process,
        // which ends the session mode with it.
        com.winlator.cmod.services.NotificationService.startSession(this);

        Runnable runnable = () -> {
            setupUI();
            if (controlsProfile.isEmpty()) {
                simulateConfirmInputControlsDialog();
            }
            setupSidebarInputControls();
            Executors.newSingleThreadExecutor().execute(() -> {
                // Before Wine starts: link this game's save profile (Winlator/saves) into the container.
                SaveProfiles.apply(this, container, shortcut);
                setupWineSystemFiles();
                extractGraphicsDriverFiles();
                // After the prefix is ready (the driver is staged into it), before the
                // registry names the backend.
                installDirectAudio();
                changeWineAudioDriver();
                applyGameRefreshRateUnlock();
                try {
                    setupXEnvironment();
                } catch (GuestProgramLauncherComponent.TranslatorSetupException e) {
                    Log.e("XServerDisplayActivity", "Cannot configure the ARM64EC translator", e);
                    runOnUiThread(() -> ThemedAlertHost.requiredInfo(
                            this, getString(R.string.ui_translator_launch_failed), this::exit
                    ));
                } catch (IOException e) {
                    Log.e("XServerDisplayActivity", "Cannot load OpenGL driver " + getSelectedOpenGLDriver(), e);
                    runOnUiThread(() -> ThemedAlertHost.requiredInfo(
                            this,
                            getString(R.string.opengl_driver_launch_failed, getSelectedOpenGLDriver()),
                            this::exit
                    ));
                } catch (PackageManager.NameNotFoundException e) {
                    throw new RuntimeException(e);
                }
            });
        };

        if (xServer.screenInfo.height > xServer.screenInfo.width) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            configChangedCallback = runnable;
        } else
            runnable.run();
    }

    private int parseContainerIdFromDesktopFile(File desktopFile) {
        int containerId = 0;
        if (desktopFile.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(desktopFile))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("container_id:")) {
                        containerId = Integer.parseInt(line.split(":")[1].trim());
                        break;
                    }
                }
            } catch (IOException | NumberFormatException e) {
                Log.e("XServerDisplayActivity", "Error parsing container_id from .desktop file", e);
            }
        }
        return containerId;
    }

    // The drawn cursor is only shown in Trackpad mode, where it is the thing the finger moves
    // indirectly. Touchscreen: the finger is the cursor, so the drawn one is hidden. Off: mouse
    // input is disabled altogether (XServer.setMouseDisabled), so there is no cursor to show.
    // isMouseDisabled wins over simulateTouchScreen: Off keeps the last Touchscreen/Trackpad
    // choice in simulateTouchScreen, and a shortcut can store both disableMouse and simTouchScreen.
    // hideCursor (per-game opt-in) wins over everything: input stays, the drawn cursor goes.
    private boolean isDrawnCursorVisible() {
        return !isMouseDisabled && !simulateTouchScreen && !hideCursor;
    }

    private void handleCapturedPointer(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_BUTTON_PRESS: {
                int button = event.getActionButton();
                if (button == MotionEvent.BUTTON_PRIMARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.LEFTDOWN, 0, 0, 0);
                    else xServer.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT);
                } else if (button == MotionEvent.BUTTON_SECONDARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.RIGHTDOWN, 0, 0, 0);
                    else xServer.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT);
                } else if (button == MotionEvent.BUTTON_TERTIARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.MIDDLEDOWN, 0, 0, 0);
                    else xServer.injectPointerButtonPress(Pointer.Button.BUTTON_MIDDLE);
                }
                break;
            }
            case MotionEvent.ACTION_BUTTON_RELEASE: {
                int button = event.getActionButton();
                if (button == MotionEvent.BUTTON_PRIMARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.LEFTUP, 0, 0, 0);
                    else xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_LEFT);
                } else if (button == MotionEvent.BUTTON_SECONDARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.RIGHTUP, 0, 0, 0);
                    else xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
                } else if (button == MotionEvent.BUTTON_TERTIARY) {
                    if (xServer.isRelativeMouseMovement()) winHandler.mouseEvent(MouseEventFlags.MIDDLEUP, 0, 0, 0);
                    else xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_MIDDLE);
                }
                break;
            }
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_HOVER_MOVE: {
                // Captured pointer: getX()/getY() are the device's relative counts. Scale them by
                // Cursor Speed and carry the fraction, so fine motion isn't rounded away.
                // Relative samples may arrive batched: every historical sample is a delta too.
                float rawDx = event.getX(), rawDy = event.getY();
                for (int h = 0, n = event.getHistorySize(); h < n; h++) {
                    rawDx += event.getHistoricalX(h);
                    rawDy += event.getHistoricalY(h);
                }
                float[] p = XForm.transformPoint(xform, rawDx, rawDy);
                capturedMouseMotion.add(p[0] * globalCursorSpeed, p[1] * globalCursorSpeed);
                int dx = capturedMouseMotion.x();
                int dy = capturedMouseMotion.y();
                if (dx == 0 && dy == 0) break;
                if (xServer.isRelativeMouseMovement())
                    winHandler.mouseEvent(MouseEventFlags.MOVE, dx, dy, 0);
                else
                    xServer.injectPointerMoveDelta(dx, dy);
                break;
            }
            case MotionEvent.ACTION_SCROLL: {
                // Same wheel path as an uncaptured mouse: accumulated, 120 per notch.
                touchpadView.injectWheel(event.getAxisValue(MotionEvent.AXIS_VSCROLL));
                break;
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == MainActivity.EDIT_INPUT_CONTROLS_REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            if (editInputControlsCallback != null) {
                editInputControlsCallback.run();
                editInputControlsCallback = null;
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if (environment != null) xServerView.onResume();
        if (environment != null) startThreadPlacement();
        if (gpuTurboWanted) GpuTurbo.apply(true);

        // Thaw only what onPause() froze, and never a game the player paused by hand.
        if (backgroundSuspended && !isPaused) resumeGame();
        backgroundSuspended = false;

        startTime = System.currentTimeMillis();
        handler.removeCallbacks(savePlaytimeRunnable);
        if (!isPaused) handler.postDelayed(savePlaytimeRunnable, SAVE_INTERVAL_MS);
    }

    @Override
    public void onPause() {
        if (taskManagerSidebar != null) taskManagerSidebar.stop();
        stopThreadPlacement(false);
        if (!isInPictureInPictureMode()) GpuTurbo.revert();
        super.onPause();

        if (!isInPictureInPictureMode()) {
            if (environment != null) xServerView.onPause();

            // "Suspend Wine when app is in background" (Settings, on by default). Off = the game
            // keeps running behind the app. Already paused by hand = already frozen.
            if (!isPaused && !controlsEditorFroze && preferences.getBoolean("pause_resume_wine", true)) {
                suspendGame();
                backgroundSuspended = true;
            }
        }

        savePlaytimeData();
        handler.removeCallbacks(savePlaytimeRunnable);
    }

    // The one freeze path, used by both the background suspend and the sidebar Pause: guest
    // process + audio (XEnvironment), every Wine process, and the controller rumble (a frozen
    // game can't send its own rumble "stop").
    private void suspendGame() {
        if (environment != null) environment.onPause();
        ProcessHelper.pauseAllWineProcesses();
        com.winlator.cmod.widget.TouchHaptics.shared(this).stopAllRumble();
    }

    private void resumeGame() {
        if (environment != null) environment.onResume();
        ProcessHelper.resumeAllWineProcesses();
    }

    private void enterPipMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        int w = xServer.screenInfo.width;
        int h = xServer.screenInfo.height;
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(w, h));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && xServerView != null) {
            int[] loc = new int[2];
            xServerView.getLocationOnScreen(loc);
            Rect hint = new Rect(loc[0], loc[1],
                    loc[0] + xServerView.getWidth(), loc[1] + xServerView.getHeight());
            builder.setSourceRectHint(hint);
        }
        enterPictureInPictureMode(builder.build());
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode,
            Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (xServerView == null) return;
        xServerView.setPipMode(isInPictureInPictureMode);
        if (!isInPictureInPictureMode) {
            xServerView.post(() -> {
                if (xServerView == null) return;
                int w = xServerView.getWidth();
                int h = xServerView.getHeight();
                if (w > 0 && h > 0) xServerView.onSurfaceChanged(w, h);
            });
        }
    }

    private void savePlaytimeData() {
        long endTime = System.currentTimeMillis();
        long playtime = isPaused ? 0 : endTime - startTime;

        if (playtime < 0) {
            playtime = 0;
        }

        SharedPreferences.Editor editor = playtimePrefs.edit();
        String playtimeKey = shortcutName + "_playtime";

        long totalPlaytime = playtimePrefs.getLong(playtimeKey, 0) + playtime;
        editor.putLong(playtimeKey, totalPlaytime);
        editor.apply();

        startTime = System.currentTimeMillis();
    }

    private void incrementPlayCount() {
        SharedPreferences.Editor editor = playtimePrefs.edit();
        String playCountKey = shortcutName + "_play_count";
        int playCount = playtimePrefs.getInt(playCountKey, 0) + 1;
        editor.putInt(playCountKey, playCount);
        editor.apply();
    }

    /**
     * The notification's Exit action: the usual shutdown (Wine stopped, save registry and the
     * automatic backup done), then the app quits. False when there is no session to shut down.
     */
    public static boolean requestQuit() {
        final XServerDisplayActivity activity = current;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
        activity.runOnUiThread(() -> {
            activity.quitAfterExit = true;
            activity.exit();
        });
        return true;
    }

    private void exit() {
        if (!exiting.compareAndSet(false, true)) return;
        boolean removeLoadingBar = PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("remove_loading_bar_when_booting_games", false);
        View shutdownOverlay = removeLoadingBar ? null : ThemedLoadingOverlayHost.show(this, getString(R.string.shutdown));

        savePlaytimeData();
        handler.removeCallbacks(savePlaytimeRunnable);

        // The genuine Steam client must flush Cloud saves while Wine, network and audio are still up.
        if (shortcut != null && "RealSteam".equals(shortcut.getExtra("steamLaunchMode")) && !shortcut.getExtra("steamAppId").isEmpty()) {
            new Thread(() -> {
                com.winlator.cmod.steam.SteamCloud.awaitShutdown(this, shortcut);
                runOnUiThread(() -> finishExitAfterSteam(shutdownOverlay));
            }, "SteamCloudShutdown").start();
        } else finishExitAfterSteam(shutdownOverlay);
    }

    private void finishExitAfterSteam(View shutdownOverlay) {
        if (xServerView != null) {
            xServerView.forceCleanup();
        }

        stopThreadPlacement(true);
        gpuTurboWanted = false;
        GpuTurbo.revert();

        if (midiHandler != null)
            midiHandler.stop();

        if (environment != null)
            environment.stopEnvironmentComponents();
        if (winHandler != null)
            winHandler.stop();
        if (wineRequestHandler != null)
            wineRequestHandler.stop();
        Executors.newSingleThreadExecutor().execute(() -> {

            // A SIGSTOPped process (paused by hand, or still frozen from the background) never
            // acts on SIGTERM until it is continued: exiting from the pause menu used to wait out
            // the whole 1.5 s and then SIGKILL Wine, with no chance to shut down cleanly.
            ProcessHelper.resumeAllWineProcesses();
            ProcessHelper.terminateAllWineProcesses();

            long start = System.currentTimeMillis();
            while (!ProcessHelper.listRunningWineProcesses().isEmpty()) {
                long elapsed = System.currentTimeMillis() - start;
                if (elapsed >= 1500) {

                    for (String pid : ProcessHelper.listRunningWineProcesses()) {
                        ProcessHelper.killProcess(Integer.parseInt(pid));
                    }
                    break;
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
            // Wine is stopped by now, so the save files are no longer being written.
            // The game's registry keys go to its save profile first, so a backup includes them.
            SaveRegistry.finishSession(this);
            if (shortcut != null && GameSaveManager.shouldAutoBackup(shortcut)) {
                GameSaveManager.BackupResult saveResult = GameSaveManager.backup(shortcut, true);
                if (saveResult.ok) {
                    Log.i("GameSaveManager", "Auto backup completed: " + saveResult.fileCount + " files");
                } else {
                    Log.w("GameSaveManager", "Auto backup skipped/failed: " + saveResult.error);
                }
            }

            runOnUiThread(() -> {
                if (ownsPrefixLease) {
                    com.winlator.cmod.core.ContainerSessionGate.stop(container.id);
                    ownsPrefixLease = false;
                }
                ThemedLoadingOverlayHost.dismiss(shutdownOverlay);
            });
            if (quitAfterExit) {
                runOnUiThread(() -> {
                    stopService(new Intent(getApplicationContext(),
                            com.winlator.cmod.services.NotificationService.class));
                    finishAndRemoveTask();
                    android.os.Process.killProcess(android.os.Process.myPid());
                });
            } else if (relaunchAfterExit) {
                // Same launch intent in a fresh process: Wine/native state of this one is not reusable.
                runOnUiThread(() -> AppUtils.restartApplication(getApplicationContext(), new Intent(getIntent())));
            } else {
                runOnUiThread(() -> AppUtils.restartApplication(getApplicationContext()));
            }
        });
    }

    @Override
    protected void onDestroy() {
        releaseInGameControlsEditor();
        if (current == this) current = null;
        if (randrDisplayListener != null) {
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager)
                    getSystemService(DISPLAY_SERVICE);
            if (dm != null) dm.unregisterDisplayListener(randrDisplayListener);
            randrDisplayListener = null;
        }
        if (winlatorLogcatLogger != null) {
            ProcessHelper.removeDebugCallback(winlatorLogcatLogger);
            winlatorLogcatLogger.stop();
            winlatorLogcatLogger = null;
        }
        if (taskManagerSidebar != null) taskManagerSidebar.stop();
        stopThreadPlacement(true);
        gpuTurboWanted = false;
        GpuTurbo.revert();
        if (ownsPrefixLease && container != null) {
            com.winlator.cmod.core.ContainerSessionGate.stop(container.id);
            ownsPrefixLease = false;
        }
        if (ownsSteamSessionPause) {
            ownsSteamSessionPause = false;
            if (shortcut != null && !shortcut.getExtra("steamAppId").isEmpty()) {
                com.winlator.cmod.steam.SteamSocial.closeGuest();
                com.winlator.cmod.steam.SteamAchievements.stop();
            }
            com.winlator.cmod.steam.SteamSession.endGame(getApplicationContext());
        }
        super.onDestroy();
    }

    @Override
    protected void onStop() {
        super.onStop();
        savePlaytimeData();
        handler.removeCallbacks(savePlaytimeRunnable);
    }

    @Override
    public void onBackPressed() {
        // Controls editor over the game: Back closes its settings panel first, then the editor.
        if (controlsEditor != null) {
            if (controlsEditor.isSettingsOpen()) controlsEditor.closeSettings();
            else closeInGameControlsEditor();
            return;
        }
        if (environment != null) {
            if (!drawerLayout.isDrawerOpen(GravityCompat.START)) {
                drawerLayout.openDrawer(GravityCompat.START);
            } else
                drawerLayout.closeDrawers();
        }
    }

    private void showVibrationDialog() {
        if (winHandler == null)
            return;

        int maxControllers = winHandler.getMaxControllers();
        ArrayList<String> items = new ArrayList<>();
        ArrayList<Boolean> initiallyChecked = new ArrayList<>();

        for (int i = 0; i < maxControllers; i++) {
            items.add(getString(R.string.vibration_slot, i + 1));
            initiallyChecked.add(winHandler.isVibrationEnabledForSlot(i));
        }

        ThemedAlertHost.multiChoice(
                this,
                getString(R.string.vibration),
                items,
                getString(R.string.ok),
                positions -> {
                    for (int i = 0; i < maxControllers; i++) {
                        winHandler.setVibrationEnabledForSlot(i, positions.contains(i));
                    }
                },
                initiallyChecked
        );
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        if (hasFocus && cursorLock)
            touchpadView.requestPointerCapture();
        else if (!hasFocus)
            touchpadView.releasePointerCapture();
    }

    private void setupWineSystemFiles() {
        String imgVersion = String.valueOf(imageFs.getVersion());
        boolean containerDataChanged = false;

        if (!container.getExtra("imgVersion").equals(imgVersion)) {
            applyGeneralPatches(container);
            container.putExtra("imgVersion", imgVersion);
            containerDataChanged = true;
        }

        String dxwrapper = this.dxwrapper;

        if (dxwrapper.contains("dxvk")) {
            String dxvkWrapper = "dxvk-" + dxwrapperConfig.get("version");
            String vkd3dWrapper = "vkd3d-" + dxwrapperConfig.get("vkd3dVersion");
            String ddrawrapper = dxwrapperConfig.get("ddrawrapper");
            dxwrapper = dxvkWrapper + ";" + vkd3dWrapper + ";" + ddrawrapper;
        }

        if (!dxwrapper.equals(container.getExtra("dxwrapper"))) {
            extractDXWrapperFiles(dxwrapper);
            container.putExtra("dxwrapper", dxwrapper);
            containerDataChanged = true;
        }

        String wincomponents = shortcut != null ? shortcut.getExtra("wincomponents", container.getWinComponents())
                : container.getWinComponents();
        if (!wincomponents.equals(container.getExtra("wincomponents"))) {
            extractWinComponentFiles();
            container.putExtra("wincomponents", wincomponents);
            containerDataChanged = true;
        }

        String desktopTheme = container.getDesktopTheme();
        if (!(desktopTheme + "," + xServer.screenInfo).equals(container.getExtra("desktopTheme"))) {
            WineThemeManager.apply(this, new WineThemeManager.ThemeInfo(desktopTheme), xServer.screenInfo);
            container.putExtra("desktopTheme", desktopTheme + "," + xServer.screenInfo);
            containerDataChanged = true;
        }

        WineStartMenuCreator.create(this, container);
        WineUtils.createDosdevicesSymlinks(container);

        WineUtils.setJoystickRegistryKeys(container, gamepadMode);

        if (shortcut != null)
            startupSelection = shortcut.getExtra("startupSelection", String.valueOf(container.getStartupSelection()));
        else
            startupSelection = String.valueOf(container.getStartupSelection());

        if (!startupSelection.equals(container.getExtra("startupSelection"))) {
            WineUtils.changeServicesStatus(container, startupSelection);
            container.putExtra("startupSelection", startupSelection);
            containerDataChanged = true;
        }
        if (containerDataChanged)
            container.saveData();
    }

    private void setupXEnvironment() throws PackageManager.NameNotFoundException, IOException {

        envVars.put("LC_ALL", lc_all);
        envVars.put("WINEPREFIX", imageFs.wineprefix);

        boolean enableWineDebug = preferences.getBoolean("enable_wine_debug", false);
        String wineDebugChannels = preferences.getString("wine_debug_channels",
                AppDefaults.DEFAULT_WINE_DEBUG_CHANNELS);
        envVars.put("WINEDEBUG", enableWineDebug && !wineDebugChannels.isEmpty()
                ? "+" + wineDebugChannels.replace(",", ",+")
                : "-all");

        String rootPath = imageFs.getRootDir().getPath();
        FileUtils.clear(imageFs.getTmpDir());

        guestProgramLauncherComponent = new GuestProgramLauncherComponent(
                contentsManager,
                contentsManager.getProfileByEntryName(container.getWineVersion()),
                shortcut);
        guestProgramLauncherComponent.setGamepadEnabled(gamepadMode != GamepadMode.NONE);

        if (container != null) {
            guestProgramLauncherComponent.setContainer(this.container);
            guestProgramLauncherComponent.setWineInfo(this.wineInfo);

            String guestExecutable = "wine explorer /desktop=shell," + xServer.screenInfo + " " + getWineStartCommand();

            guestProgramLauncherComponent.setGuestExecutable(guestExecutable);

            // A shortcut's own list replaces the container's one.
            envVars.putAll(OpenGLDriverDefaults.effectiveEnvironment(container, shortcut));

            applyOpenGLDriverEnvVars();

            if (!wineCpuTopologyValue.isEmpty()) {
                envVars.put("WINE_CPU_TOPOLOGY", wineCpuTopologyValue);
            }

            if (!envVars.has("WINEESYNC")) {
                envVars.put("WINEESYNC", "1");
            }
            if (!envVars.has("WINE_FAST_YIELD")) {
                envVars.put("WINE_FAST_YIELD", "1");
            }

            ArrayList<String> bindingPaths = new ArrayList<>();
            for (String[] drive : container.drivesIterator()) {
                bindingPaths.add(drive[1]);
            }

            guestProgramLauncherComponent.setBindingPaths(bindingPaths.toArray(new String[0]));

            guestProgramLauncherComponent.setBox64Preset(
                    shortcut != null
                            ? shortcut.getExtra("box64Preset", container.getBox64Preset())
                            : container.getBox64Preset());

            guestProgramLauncherComponent.setFEXCorePreset(
                    shortcut != null
                            ? shortcut.getExtra("fexcorePreset", container.getFEXCorePreset())
                            : container.getFEXCorePreset());
        }

        if (overrideEnvVars != null) {
            envVars.putAll(overrideEnvVars);
            overrideEnvVars.clear();
        }

        environment = new XEnvironment(this, imageFs);
        environment.addComponent(
                new SysVSharedMemoryComponent(
                        UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.SYSVSHM_SERVER_PATH)));
        environment.addComponent(
                new XServerComponent(
                        xServer,
                        UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.XSERVER_PATH)));

        if (audioDriver.equals("alsa")) {
            envVars.put("ANDROID_ALSA_SERVER", rootPath + UnixSocketConfig.ALSA_SERVER_PATH);
            envVars.put("ANDROID_ASERVER_USE_SHM", "true");
            environment.addComponent(
                    new ALSAServerComponent(
                            UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.ALSA_SERVER_PATH),
                            ALSAServerComponent.Options.fromEnvVars(envVars)));
        } else if (audioDriver.equals("pulse-audio-gn")) {
            envVars.put("PULSE_SERVER", rootPath + UnixSocketConfig.PULSE_SERVER_PATH);
            environment.addComponent(
                    new PulseAudioComponent(
                            UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.PULSE_SERVER_PATH)));
        } else if (DirectAudioDriver.INSTANCE.isSelected(audioDriver)) {
            // No daemon or socket: the driver talks to AAudio from Wine's unixlib.
            boolean micRequested = DirectAudioDriver.INSTANCE.isMicEnabled(shortcut != null
                    ? shortcut.getExtra(DirectAudioDriver.EXTRA_MIC, container.getExtra(DirectAudioDriver.EXTRA_MIC, "0"))
                    : container.getExtra(DirectAudioDriver.EXTRA_MIC, "0"));
            boolean micExposed = DirectAudioDriver.INSTANCE.shouldExposeMic(this, micRequested);
            if (micExposed) envVars.put(DirectAudioDriver.ENV_MIC, "1");
            if (micRequested && !micExposed) {
                runOnUiThread(() -> WinToast.show(this,
                        "DirectAudio: microphone permission not granted, microphone disabled", Toast.LENGTH_LONG));
            }
            Log.d("XServerDisplayActivity", "DirectAudio: micRequested=" + micRequested + " micExposed=" + micExposed);
        }

        // The wrapper must hand out swapchain images in the order of the X server's buffers.
        envVars.put("WRAPPER_SURFACE_FORMAT", xServer.getSurfaceFormat().id);
        // UBWC-compressed swapchain buffers (proprietary Adreno only; the wrapper checks that).
        if (xServer.getSurfaceFormat() == SurfaceFormat.RGBA && isSelectedSurfaceUbwc()) {
            envVars.put("WRAPPER_AHB_UBWC", "1");
        }

        guestProgramLauncherComponent.setEnvVars(envVars);
        environment.addComponent(guestProgramLauncherComponent);
        guestProgramLauncherComponent.prepareX64Translator();
        com.winlator.cmod.steam.SteamLaunch.apply(this, shortcut, envVars);
        guestProgramLauncherComponent.setTerminationCallback((status) -> runOnUiThread(this::exit));

        File devInputDir = new File(imageFs.getRootDir(), "dev/input");
        if (devInputDir.exists() || devInputDir.mkdirs()) {

        }

        // Create the pad slots on the UI thread before Wine starts enumerating /dev/input.
        java.util.concurrent.CountDownLatch gamepadsLatch = new java.util.concurrent.CountDownLatch(1);
        runOnUiThread(() -> {
            try {
                winHandler.prepareGamepadsForWine();
            } finally {
                gamepadsLatch.countDown();
            }
        });
        try {
            if (!gamepadsLatch.await(3, java.util.concurrent.TimeUnit.SECONDS)) {
                Log.w("XServerDisplayActivity", "prepareGamepadsForWine timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        String companionCommand = prepareShortcutCompanion();
        environment.startEnvironmentComponents();

        winHandler.start();
        // WinHandler sends queued commands after the guest has started the primary executable.
        if (companionCommand != null) winHandler.exec(companionCommand);

        if (wineRequestHandler != null)
            wineRequestHandler.start();

        startThreadPlacement();

        dxwrapperConfig = null;

    }

    private String prepareShortcutCompanion() {
        if (shortcut == null) return null;
        String path = shortcut.getExtra(ShortcutCompanionProgram.EXTRA_PATH);
        if (path.isEmpty()) return null;
        String prefix = envVars.get("WINEPREFIX");
        File driveC = new File(prefix.isEmpty() ? imageFs.wineprefix : prefix, "drive_c");
        try {
            return ShortcutCompanionProgram.stage(container, driveC, path, envVars);
        } catch (IOException e) {
            Log.w("XServerDisplayActivity", "Could not start companion executable", e);
            runOnUiThread(() -> WinToast.show(this, UiStrings.get(R.string.ui_companion_executable_failed), Toast.LENGTH_LONG));
            return null;
        }
    }

    private SurfaceFormat getSelectedSurfaceFormat() {
        if (shortcut != null) return shortcut.getSurfaceFormat();
        return container != null ? container.getSurfaceFormat() : SurfaceFormat.DEFAULT;
    }

    private boolean isSelectedSurfaceUbwc() {
        if (shortcut != null) return shortcut.isSurfaceUbwc();
        return container != null && container.isSurfaceUbwc();
    }

    /** Builds the Vulkan renderer view (driver, present mode, filter) and makes it the activity's. */
    private XServerRendererView createRendererView() {
        VulkanXServerView.loadNativeLibrary();
        final VulkanXServerView view = new VulkanXServerView(this, xServer);
        xServerView = view;
        view.setCursorVisible(false);
        configureVulkanRenderer(view);

        if (shortcut != null) {
            view.setUnviewableWMClasses("explorer.exe");
        }
        return view;
    }

    /** Gives the classic HUD what the guest has already reported (a HUD armed after the fact). */
    private void syncClassicHudRenderer() {
        final FrameRating hud = classicHud;
        if (hud == null) return;
        final String name = lastRendererName, gpu = lastGpuName;
        if (name == null && gpu == null) return;
        runOnUiThread(() -> {
            if (name != null) hud.setRenderer(name);
            if (gpu != null) hud.setGpuName(gpu);
        });
    }

    /** Same for the modern HUD. */
    private void syncModernHudRenderer() {
        final WinlatorHUD hud = modernHud;
        if (hud == null) return;
        final String name = lastRendererName, gpu = lastGpuName;
        runOnUiThread(() -> hud.onRendererDetected(name));
        if (gpu != null) hud.setGpuName(gpu);
    }

    private void configureVulkanRenderer(VulkanXServerView vkRenderer) {
        // Opt-in Vulkan validation layer: WINLATOR_VULKAN_VALIDATION=1 in the container or
        // shortcut environment variables (needs libVkLayer_khronos_validation.so in the app).
        EnvVars vulkanStartupVars = new EnvVars();
        if (shortcut != null) vulkanStartupVars.putAll(shortcut.getEffectiveEnvVars(container));
        else if (container != null) vulkanStartupVars.putAll(container.getEnvVars());
        String validationValue = vulkanStartupVars.get("WINLATOR_VULKAN_VALIDATION");
        boolean validationEnabled = "1".equals(validationValue)
                || "true".equalsIgnoreCase(validationValue)
                || "yes".equalsIgnoreCase(validationValue);
        vkRenderer.setValidationEnabled(validationEnabled, AppUtils.getNativeLibDir(this));

        String rendererDriverId = shortcut != null ? shortcut.getRendererDriverId()
                : (container != null ? container.getRendererDriverId() : "");
        if (rendererDriverId == null || rendererDriverId.isEmpty()) {
            rendererDriverId = graphicsDriverConfig != null ? graphicsDriverConfig.get("version") : null;
        }
        if (rendererDriverId != null && !rendererDriverId.isEmpty() && !rendererDriverId.equalsIgnoreCase("system")) {
            try {
                String driverPath = getFilesDir().getAbsolutePath() + "/contents/adrenotools/" + rendererDriverId + "/";
                AdrenotoolsManager adrenotoolsManager = new AdrenotoolsManager(this);
                if (adrenotoolsManager.isFromResources(rendererDriverId) &&
                        !new File(driverPath).isDirectory()) {
                    adrenotoolsManager.extractDriverFromResources(rendererDriverId);
                }
                String libraryName = adrenotoolsManager.getLibraryName(rendererDriverId);
                String nativeLibDir = AppUtils.getNativeLibDir(this);
                if (!libraryName.isEmpty())
                    vkRenderer.setDriverInfo(driverPath, libraryName, nativeLibDir);
            } catch (Exception ignored) {
            }
        }

        String presentMode = shortcut != null ? shortcut.getRendererPresentMode()
                : (container != null ? container.getRendererPresentMode() : "fifo");
        vkRenderer.setVkPresentMode(com.winlator.cmod.contentdialog.RendererOptions.toVkPresentMode(presentMode));
        vkRenderer.setFilterMode(shortcut != null ? shortcut.getRendererFilterMode()
                : (container != null ? container.getRendererFilterMode() : 0));
        vkRenderer.setPerfHintEnabled(shortcut != null ? shortcut.isPerfHintEnabled()
                : (container != null && container.isPerfHintEnabled()));
    }

    private void setupUI() {
        FrameLayout rootView = findViewById(R.id.FLXServerDisplay);

        xServerView = createRendererView();
        final XServerRendererView renderer = xServerView;

        rootView.addView(xServerView);

        globalCursorSpeed = clampSpeedPercent(Math.round(preferences.getFloat("cursor_speed", 1.0f) * 100f)) / 100f;
        touchpadView = new TouchpadView(this, xServer);
        touchpadView.setSensitivity(globalCursorSpeed);
        touchpadView.setTapToClickEnabled(isTapToClickEnabled);
        touchpadView.setMouseEnabled(!isMouseDisabled);
        touchpadView.setFourFingersTapCallback(() -> {
            if (!drawerLayout.isDrawerOpen(GravityCompat.START))
                drawerLayout.openDrawer(GravityCompat.START);
        });
        View.OnCapturedPointerListener capturedPointerListener = new View.OnCapturedPointerListener() {
            @Override
            public boolean onCapturedPointer(View view, MotionEvent event) {
                handleCapturedPointer(event);
                return true;
            }
        };
        touchpadView.setOnCapturedPointerListener(cursorLock ? capturedPointerListener : null);
        touchpadView.setFocusable(true);
        touchpadView.setFocusableInTouchMode(true);
        rootView.addView(touchpadView);

        inputControlsView = new InputControlsView(this);
        inputControlsView
                .setOverlayOpacity(preferences.getFloat("overlay_opacity", InputControlsView.DEFAULT_OVERLAY_OPACITY));
        inputControlsView.setTouchpadView(touchpadView);
        inputControlsView.setXServer(xServer);
        inputControlsView.setVisibility(View.GONE);
        isTouchscreenTimeout = preferences.getBoolean("touchscreen_timeout_enabled", false);
        inputControlsView.setAutoHideEnabled(isTouchscreenTimeout);
        rootView.addView(inputControlsView);
        // Touch, mouse and stick motion reach the game as they arrive, not once per frame.
        com.winlator.cmod.widget.UnbufferedInput.install(this, touchpadView, inputControlsView);

        if (container != null) {
            int hudMode = resolveHudMode();

            if (hudMode == 1) {

                classicHud = new FrameRating(this, graphicsDriverConfig);
                classicHud.setVisibility(View.GONE);
                rootView.addView(classicHud, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
                renderer.setFrameRating(classicHud);
                classicHud.enableByUser();
            } else if (hudMode == 2) {

                modernHud = new WinlatorHUD(this);
                modernHud.setVisibility(View.GONE);
                rootView.addView(modernHud);
                modernHud.enableByUser();
                renderer.setFrameRating(modernHud);
            }
        }

        // getExtra() returns "" (never null) when the shortcut has no override, so an empty
        // value means "inherit the container's setting".
        String shortcutFullscreenStretched = shortcut != null ? shortcut.getExtra("fullscreenStretched") : "";

        boolean shouldStretch = false;

        if (shortcutFullscreenStretched != null && !shortcutFullscreenStretched.isEmpty()) {

            shouldStretch = shortcutFullscreenStretched.equals("1");
        } else if (container != null && container.isFullscreenStretched()) {

            shouldStretch = true;
        }

        if (shouldStretch) {

            renderer.toggleFullscreen();
            touchpadView.toggleFullscreen();
        }

        if (shortcut != null) {
            String controlsProfile = shortcut.getExtra("controlsProfile");
            if (!controlsProfile.isEmpty()) {
                ControlsProfile profile = inputControlsManager.getProfile(Integer.parseInt(controlsProfile));
                if (profile != null)
                    showInputControls(profile);
            }

            // The shortcut's Touch Mode picks the starting mode: "simTouchScreen" = Trackpad or
            // Touchscreen, "disableMouse" = Off (read with isMouseDisabled above). The sidebar can
            // switch it for the session.
            String simTouchScreen = shortcut.getExtra("simTouchScreen");
            touchMode = simTouchScreen.equals("1") ? TouchpadView.MODE_TOUCHSCREEN : TouchpadView.MODE_TRACKPAD;
            touchpadView.setTouchMode(touchMode);
            if (!isDrawnCursorVisible()) {
                renderer.setCursorVisible(false);
            }
        }

        AppUtils.observeSoftKeyboardVisibility(drawerLayout, renderer::setScreenOffsetYRelativeToCursor);

        setupSidebarHudControls();
        initGpuTurbo();
        setupSidebarGraphicsControls();
    }

    private ActivityResultLauncher<Intent> controlsEditorActivityResultLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Intent data = result.getData();
                editorResultProfileId = data != null ? data.getIntExtra("profile_id", -1) : -1;
                if (editInputControlsCallback != null) {
                    editInputControlsCallback.run();
                    editInputControlsCallback = null;
                }
            });

    // Opens the controls editor over the running game: the game is frozen (its last frame stays
    // under a light scrim and the grid), the live controls are hidden, and the same canvas +
    // floating toolbar the full-screen editor uses is put on top of everything. Every edit is
    // saved as it is made; closeInGameControlsEditor() then reloads the profile into the game
    // through editInputControlsCallback, exactly like returning from the old editor screen.
    private void startInGameControlsEditor(int profileId) {
        if (controlsEditor != null) return;
        ControlsProfile profile = InputControlsManager.loadProfile(this, ControlsProfile.getProfileFile(this, profileId));
        if (profile == null) {
            editInputControlsCallback = null;
            WinToast.show(this, UiStrings.get(R.string.ui_profile_not_found), Toast.LENGTH_SHORT);
            return;
        }

        drawerLayout.closeDrawers();
        // Let go of mouse buttons / fingers the touch surface holds: the game stops seeing events
        // while the editor is up, and their releases would never arrive.
        if (touchpadView != null) touchpadView.resetInputState();
        if (!isPaused) {
            suspendGame();
            controlsEditorFroze = true;
        }
        inputControlsView.setVisibility(View.GONE);

        FrameLayout rootView = findViewById(R.id.FLXServerDisplay);
        controlsEditorHost = new FrameLayout(this);
        controlsEditorHost.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        // Whatever the canvas and toolbar don't take must not fall through to the touch surface.
        controlsEditorHost.setClickable(true);
        rootView.addView(controlsEditorHost);

        // Done is tapped inside the toolbar's own composition: close on the next loop turn, so
        // that composition isn't disposed while it is still handling the click.
        controlsEditor = new ControlsEditorController(this, controlsEditorHost, profile, true,
                () -> handler.post(this::closeInGameControlsEditor));
        controlsEditor.showMixWarningIfNeeded();
    }

    private void closeInGameControlsEditor() {
        if (controlsEditor == null) return;
        int editedProfileId = controlsEditor.getProfileId();
        releaseInGameControlsEditor();

        if (controlsEditorFroze) {
            controlsEditorFroze = false;
            // A game paused by hand stays paused (that case never set the flag); one the system
            // already suspended for the background is thawed by onResume().
            if (!isPaused && !backgroundSuspended) resumeGame();
        }

        // Reload the edited profile into the game and re-sync the sidebar panel.
        editorResultProfileId = editedProfileId;
        if (editInputControlsCallback != null) {
            editInputControlsCallback.run();
            editInputControlsCallback = null;
        }
    }

    private void releaseInGameControlsEditor() {
        if (controlsEditor == null) return;
        controlsEditor.flush();
        controlsEditor.release();
        controlsEditor = null;
        if (controlsEditorHost != null) {
            FrameLayout rootView = findViewById(R.id.FLXServerDisplay);
            if (rootView != null) rootView.removeView(controlsEditorHost);
            controlsEditorHost = null;
        }
    }

    private String parseShortcutNameFromDesktopFile(File desktopFile) {
        String shortcutName = "";
        if (desktopFile.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(desktopFile))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("Name=")) {
                        shortcutName = line.split("=")[1].trim();
                        break;
                    }
                }
            } catch (IOException e) {
                Log.e("XServerDisplayActivity", "Error reading shortcut name from .desktop file", e);
            }
        }
        return shortcutName;
    }

    private void wireSidebarListeners(boolean enableLogs) {

        // The whole sidebar (card, rail and all five panels) is one Compose composition —
        // see IngameSidebar.kt. Panels register into it via their XxxPanelHost.attach(
        // ingameSidebar, R.id.LLSubXxx, ...) calls below and in setupSidebar*Controls().
        ComposeView sidebarView = findViewById(R.id.IngameSidebarCompose);
        if (sidebarView != null) {
            List<SidebarRailItemData> railItems = Arrays.asList(
                    new SidebarRailItemData(R.id.LLSubGraphics, R.drawable.ic_sidebar_gpu, "Graphics"),
                    new SidebarRailItemData(R.id.LLSubScreen, R.drawable.ic_sidebar_effects, "Screen"),
                    new SidebarRailItemData(R.id.LLSubInput, R.drawable.icon_mouse, "Input"),
                    new SidebarRailItemData(R.id.LLSubFPS, R.drawable.ic_sidebar_performance, "HUD"),
                    new SidebarRailItemData(R.id.LLSubTaskManager, R.drawable.ic_sidebar_task_manager, "Task Manager")
            );
            ingameSidebar = IngameSidebarHost.attach(sidebarView, railItems, R.id.LLSubFPS, new SidebarRailCallbacks() {
                @Override
                public void onSelect(int subId) {
                    openSidebarPanel(subId);
                }

                @Override
                public void onPauseToggle() {
                    if (isPaused) {
                        isPaused = false;
                        resumeGame();
                        // Paused time is not play time.
                        startTime = System.currentTimeMillis();
                        handler.removeCallbacks(savePlaytimeRunnable);
                        handler.postDelayed(savePlaytimeRunnable, SAVE_INTERVAL_MS);
                    } else {
                        // Bank the time played so far, then stop counting (savePlaytimeData adds
                        // nothing while isPaused).
                        savePlaytimeData();
                        handler.removeCallbacks(savePlaytimeRunnable);
                        isPaused = true;
                        // Let go of mouse buttons / fingers the touch surface holds: their
                        // release events are swallowed while paused and would leave them stuck.
                        if (touchpadView != null) touchpadView.resetInputState();
                        suspendGame();
                    }
                    if (sidebarRailState != null) sidebarRailState.setPaused(isPaused);
                    drawerLayout.closeDrawers();
                    WinToast.show(XServerDisplayActivity.this,
                            isPaused ? "Game paused. Open the side menu to resume." : "Game resumed",
                            Toast.LENGTH_SHORT);
                }

                @Override
                public void onExit() {
                    drawerLayout.closeDrawers();
                    // Same themed confirm as Task Manager's End Process, red confirm button.
                    ThemedAlertHost.confirm(XServerDisplayActivity.this, getString(R.string.exit_game),
                            getString(R.string.do_you_want_to_exit_game), getString(R.string.exit),
                            () -> exit(), true);
                }
            });
            sidebarRailState = ingameSidebar.getRailState();
        }
        openSidebarPanel(R.id.LLSubFPS);

        setupSidebarInputControls();


        if (ingameSidebar != null) {
            ScreenSidebarPanelHost.attach(ingameSidebar, R.id.LLSubScreen, new ScreenPanelCallbacks() {
                @Override
                public void onPipMode() {
                    enterPipMode();
                    drawerLayout.closeDrawers();
                }

                @Override
                public void onToggleFullscreen() {
                    if (xServerView != null) {
                        xServerView.toggleFullscreen();
                        if (touchpadView != null)
                            touchpadView.toggleFullscreen();
                    }
                    drawerLayout.closeDrawers();
                }

                @Override
                public void onMagnifier() {
                    if (xServerView != null) {
                        if (magnifierView == null) {
                            FrameLayout flContainer = findViewById(R.id.FLXServerDisplay);
                            magnifierView = new MagnifierView(XServerDisplayActivity.this);
                            // The renderer can be switched while the magnifier is open: always the current one.
                            magnifierView.setZoomButtonCallback(value -> {
                                final XServerRendererView current = xServerView;
                                if (current == null) return;
                                current.setMagnifierZoom(Mathf.clamp(current.getMagnifierZoom() + value, 1.0f, 3.0f));
                                magnifierView.setZoomValue(current.getMagnifierZoom());
                            });
                            magnifierView.setZoomValue(xServerView.getMagnifierZoom());
                            magnifierView.setHideButtonCallback(() -> {
                                flContainer.removeView(magnifierView);
                                magnifierView = null;
                            });
                            flContainer.addView(magnifierView);
                        }
                    }
                    drawerLayout.closeDrawers();
                }

                @Override
                public void onSoftStretch(boolean enabled) {
                    if (xServerView != null) {
                        XServerRendererView rendererRef = xServerView;
                        if (enabled && !rendererRef.isFullscreen()) {
                            rendererRef.toggleFullscreen();
                            if (touchpadView != null) touchpadView.toggleFullscreen();
                        }
                        ((VulkanXServerView) rendererRef).setStretchMode(enabled ? 1 : 0);
                    }
                    drawerLayout.closeDrawers();
                }
            });
        }

        if (ingameSidebar != null) {
            TaskManagerPanelState taskManagerState = TaskManagerPanelHost.attach(ingameSidebar, R.id.LLSubTaskManager, new TaskManagerCallbacks() {
                @Override
                public void onNewTask() {
                    ThemedAlertHost.prompt(XServerDisplayActivity.this, getString(R.string.new_task), "taskmgr.exe",
                            getString(R.string.ok), command -> winHandler.exec(command));
                }

                @Override
                public void onBringToFront(int pid, String name) {
                    winHandler.bringToFront(name);
                }

                @Override
                public void onEndProcess(int pid, String name) {
                    ThemedAlertHost.confirm(XServerDisplayActivity.this, getString(R.string.end_process),
                            getString(R.string.do_you_want_to_end_this_process), getString(R.string.ok),
                            () -> {
                                winHandler.killProcess(name);
                                WinToast.show(XServerDisplayActivity.this, UiStrings.get(R.string.ui_ending_process, name), Toast.LENGTH_SHORT);
                            }, true);
                }

                @Override
                public int getProcessorAffinity(int pid, int reportedMask) {
                    // Wine can report a stale mask after SetProcessAffinityMask.
                    int linuxMask = ProcessHelper.getProcessAffinityMask(pid);
                    return linuxMask != 0 ? linuxMask : reportedMask;
                }

                @Override
                public void onProcessorAffinityChanged(int pid, int affinityMask) {
                    winHandler.setProcessAffinity(pid, affinityMask);
                    if (taskManagerSidebar != null) taskManagerSidebar.updateNow();
                }
            });
            taskManagerSidebar = new TaskManagerSidebar(this, taskManagerState);
        }
    }

    private int activeSidebarPanelId = R.id.LLSubFPS;

    // Drawer closed: nothing to hide anymore (the single sidebar composition just stays
    // composed off-screen) — only the Task Manager's 1s process poll needs to stop.
    private void onSidebarClosed() {
        if (taskManagerSidebar != null) taskManagerSidebar.stop();
        // The combined Pause / Exit cell always reopens on Pause.
        if (sidebarRailState != null) sidebarRailState.setExitMode(false);
        // Drop focus from a sidebar text field so it applies its value, the IME goes away and
        // key events return to the X server.
        if (com.winlator.cmod.ui.SidebarTextInputFocus.active) {
            View focus = getCurrentFocus();
            if (focus != null) {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
                focus.clearFocus();
            }
            com.winlator.cmod.ui.SidebarTextInputFocus.active = false;
        }
    }

    private boolean isSidebarTextInputActive() {
        return com.winlator.cmod.ui.SidebarTextInputFocus.active
                && drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START);
    }

    // Selection + the panel switch animation are both driven by sidebarRailState.selectedId
    // inside IngameSidebar.kt (AnimatedContent). The Task Manager poll is started/stopped
    // here for every path that shows a panel — rail tap AND drawer re-open. Previously
    // only the rail tap started it, so re-opening the drawer on Task Manager showed a
    // frozen list (onDrawerClosed had stopped the poll and nothing restarted it).
    private void openSidebarPanel(int subId) {
        if (taskManagerSidebar != null) {
            if (subId == R.id.LLSubTaskManager) taskManagerSidebar.start();
            else taskManagerSidebar.stop();
        }
        if (sidebarRailState != null) sidebarRailState.setSelectedId(subId);
        activeSidebarPanelId = subId;
    }

    private void setupSidebarHudControls() {
        if (ingameSidebar == null) return;

        boolean enableLogs = preferences.getBoolean("enable_wine_debug", false)
                || preferences.getBoolean("enable_box64_logs", false);

        int currentMode = 0;
        if      (modernHud  != null) currentMode = 2;
        else if (classicHud != null) currentMode = 1;
        else if (container  != null) {
            currentMode = resolveHudMode();
        }

        boolean hudOn    = currentMode != 0;
        boolean isModern = currentMode == 2;

        HudPanelCallbacks callbacks = new HudPanelCallbacks() {
            @Override
            public void onHudMasterToggled(boolean enabled, boolean styleIsModern) {
                if (enabled) {
                    int style = styleIsModern ? 2 : 1;
                    enableHudLazily(style);
                    saveHudModeToContainer(style);
                } else {
                    if (classicHud != null) classicHud.disableByUser();
                    if (modernHud  != null) modernHud.disableByUser();
                    saveHudModeToContainer(0);
                }
            }

            @Override
            public void onStyleChanged(boolean isModern) {
                int newStyle = isModern ? 2 : 1;
                if (classicHud != null) classicHud.disableByUser(false);
                if (modernHud  != null) modernHud.disableByUser(false);
                enableHudLazily(newStyle);
                saveHudModeToContainer(newStyle);
            }

            @Override
            public void onHudScale(int percent, boolean commit, boolean isModern) {
                float scale = 1f + (percent - 50f) / 50f;
                if (isModern) {
                    if (modernHud != null) modernHud.setHudScale(scale, commit);
                } else if (classicHud != null) {
                    classicHud.setHudScale(scale, commit);
                }
            }

            @Override
            public void onHudAlpha(int percent, boolean commit, boolean isModern) {
                if (isModern) {
                    if (modernHud != null) modernHud.setHudAlpha(percent / 100f, commit);
                } else if (classicHud != null) {
                    classicHud.setHudAlpha(percent / 100f, commit);
                }
            }

            @Override
            public void onResetHudLayout(boolean isModern) {
                if (isModern) {
                    // Layout, every metric checkbox and the dual-cell correction.
                    if (modernHud != null) modernHud.resetLayout();
                    else {
                        WinlatorHUD.resetSavedLayout(XServerDisplayActivity.this);
                        WinlatorHUD.resetSavedMetrics(XServerDisplayActivity.this);
                    }
                } else if (classicHud != null) {
                    classicHud.resetLayout();
                } else {
                    FrameRating.resetSavedLayout(XServerDisplayActivity.this);
                }
                WinToast.show(XServerDisplayActivity.this, UiStrings.get(R.string.ui_hud_layout_reset), Toast.LENGTH_SHORT);
            }

            @Override
            public void onShowLogs() {
                if (debugDialog != null) debugDialog.show();
                drawerLayout.closeDrawers();
            }
        };

        int savedHudScalePercent = WinlatorHUD.getSavedScalePercent(this);
        int savedHudAlphaPercent = WinlatorHUD.getSavedAlphaPercent(this);
        HudPanelState state = new HudPanelState(hudOn, isModern, savedHudScalePercent, savedHudAlphaPercent,
                FrameRating.getSavedScalePercent(this), FrameRating.getSavedAlphaPercent(this), enableLogs);
        HudSidebarPanelHost.attach(ingameSidebar, R.id.LLSubFPS, state, callbacks);
    }

    private void enableHudLazily(int style) {
        FrameLayout rootView = findViewById(R.id.FLXServerDisplay);
        if (rootView == null || xServerView == null) return;
        final XServerRendererView renderer = xServerView;

        boolean rendererAlreadyActive = (activeRendererWindowId != -1);

        if (style == 2) {
            if (modernHud == null) {
                modernHud = new WinlatorHUD(this);
                modernHud.setVisibility(View.GONE);
                rootView.addView(modernHud);
                renderer.setFrameRating(modernHud);
                if (rendererAlreadyActive) {

                    frameRatingWindowId = activeRendererWindowId;
                    renderer.setFpsWindowId(frameRatingWindowId);

                    syncModernHudRenderer();
                }
            }
            modernHud.enableByUser();
        } else {
            if (classicHud == null) {
                classicHud = new FrameRating(this, graphicsDriverConfig);
                classicHud.setVisibility(View.GONE);
                rootView.addView(classicHud, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
                renderer.setFrameRating(classicHud);
                if (rendererAlreadyActive) {
                    frameRatingWindowId = activeRendererWindowId;
                    renderer.setFpsWindowId(frameRatingWindowId);
                    runOnUiThread(() -> classicHud.update());
                    syncClassicHudRenderer();
                }
            }
            classicHud.enableByUser();
        }
    }

    /** HUD mode for this session: the shortcut's own value if set, otherwise the container's. */
    private int resolveHudMode() {
        if (shortcut != null) {
            String own = shortcut.getExtra("hudMode");
            if (!own.isEmpty()) {
                try { return Integer.parseInt(own); } catch (NumberFormatException ignored) {}
            }
        }
        if (container == null) return 0;
        String extra = container.getExtra("hudMode");
        if (!extra.isEmpty()) {
            try { return Integer.parseInt(extra); } catch (NumberFormatException ignored) {}
        }
        return container.isShowFPS() ? 1 : 0;
    }

    /** Persists the in-game HUD choice where it came from: the shortcut when launched from one. */
    private void saveHudModeToContainer(int mode) {
        if (shortcut != null) {
            shortcut.putExtra("hudMode", String.valueOf(mode));
            shortcut.saveData();
            return;
        }
        if (container == null) return;
        container.putExtra("hudMode", String.valueOf(mode));
        container.setShowFPS(mode != 0);
        container.saveData();
    }

    private void setupSidebarGraphicsControls() {
        if (ingameSidebar == null) return;

        // Vulkan is the only renderer now, so renderer (when set) is always a VulkanXServerView.
        final XServerRendererView renderer = xServerView;
        final VulkanXServerView vkRenderer = renderer != null ? (VulkanXServerView) renderer : null;

        final int panelHz = fastestPanelRefreshHz();
        final int fpsLimitMax = panelHz > 0 ? panelHz : WfgSettings.targetMax(0);
        int initialFpsLimit = Math.min(loadFpsLimit(), fpsLimitMax);
        if (vkRenderer != null) vkRenderer.setFpsLimit(initialFpsLimit);

        // FSR/Upscaler/PostFX/Sharpness prefer the per-shortcut value over the container-wide
        // one, exactly like SidebarCleanupView's bolted-on autosave used to (it re-read these
        // same three keys from the Shortcut ~650ms after setup and overrode whatever the
        // container-based read had already shown). Doing the shortcut-aware read here up
        // front avoids that startup flicker instead of reproducing it.
        String savedFilter = readGraphicsExtra("graphicsFilterMode");
        int savedFilterMode = savedFilter.isEmpty() ? 0 : Integer.parseInt(savedFilter);
        // Mode 7 was NIS, removed; saved settings with it fall back to SGSR, like the renderer
        // does when the container-level value still carries it. Anything else out of range too.
        if (savedFilterMode == 7 || savedFilterMode < 0 || savedFilterMode > 6) savedFilterMode = 2;
        boolean upscalerOn = savedFilterMode > 0;
        int upscalerModeIndex = Math.max(0, savedFilterMode - 2);
        graphicsUpscalerEnabled = upscalerOn;
        graphicsUpscalerModeIndex = upscalerModeIndex;

        String savedSharp = readGraphicsExtra("graphicsSharpness");
        int initSharp = savedSharp.isEmpty() ? 50 : Math.round(Float.parseFloat(savedSharp));
        graphicsSharpnessPercent = initSharp;

        String savedPFX = readGraphicsExtra("graphicsPostFXMode");
        int initPFX = savedPFX.isEmpty() ? 0 : Integer.parseInt(savedPFX);
        if (initPFX < 0 || initPFX >= 5) initPFX = 0;
        graphicsPostFxModeIndex = initPFX;

        if (vkRenderer != null) {
            if (upscalerOn) vkRenderer.setFilterMode(upscalerModeIndex + 2);
            vkRenderer.setSharpness(initSharp / 100f);
            if (initPFX > 0) vkRenderer.setPostFXMode(initPFX);
        }

        final boolean wfgOn = readWfgInt("wfgEnabled", 0, 1) == 1;
        final int wfgQuality = readWfgInt("wfgQuality", 0, WFG_FLOW_SIDES.length - 1);
        final int wfgModeIndex = WfgSettings.modeIndexFromSavedValue(
                readWfgInt("wfgMode", 0, Integer.MAX_VALUE));
        // The target can't usefully exceed what the panel runs at, so it is limited to that.
        final int wfgTargetFps = WfgSettings.clampTarget(
                readWfgInt("wfgTargetFps", WfgSettings.TARGET_DEFAULT, Integer.MAX_VALUE), panelHz);
        if (vkRenderer != null) {
            vkRenderer.setWfg(wfgOn, WFG_FLOW_SIDES[wfgQuality], WFG_FAST_INTERP[wfgQuality],
                    wfgTargetFps, !WfgSettings.isTarget(wfgModeIndex));
        }

        GraphicsPanelState state = new GraphicsPanelState(
                initialFpsLimit,
                fpsLimitMax,
                upscalerOn,
                upscalerModeIndex,
                initSharp,
                initPFX,
                0,  // ReShade never persisted anything in the original either — always starts Off
                graphicsReshadeStrength,
                wfgOn,
                wfgQuality,
                wfgModeIndex,
                wfgTargetFps,
                panelHz,
                gpuTurboMenuVisible,
                gpuTurboWanted
        );

        GraphicsPanelCallbacks callbacks = new GraphicsPanelCallbacks() {
            @Override
            public void onFpsLimitChanged(int fps) {
                int limit = Math.max(0, Math.min(fps, fpsLimitMax));
                saveFpsLimit(limit);
                if (vkRenderer != null) vkRenderer.setFpsLimit(limit);
            }

            @Override
            public void onUpscalerToggled(boolean enabled) {
                graphicsUpscalerEnabled = enabled;
                if (vkRenderer != null) {
                    vkRenderer.setFilterMode(enabled
                            ? graphicsUpscalerModeIndex + 2
                            : (container != null ? container.getRendererFilterMode() : 0));
                }
                autosaveGraphicsSettings();
            }

            @Override
            public void onUpscalerModeChanged(int index) {
                graphicsUpscalerModeIndex = index;
                if (vkRenderer != null && graphicsUpscalerEnabled) vkRenderer.setFilterMode(index + 2);
                autosaveGraphicsSettings();
            }

            @Override
            public void onSharpnessChanged(int percent) {
                graphicsSharpnessPercent = percent;
                if (vkRenderer != null) vkRenderer.setSharpness(percent / 100f);
            }

            @Override
            public void onSharpnessCommitted(int percent) {
                graphicsSharpnessPercent = percent;
                autosaveGraphicsSettings();
            }

            @Override
            public void onPostFxModeChanged(int index) {
                graphicsPostFxModeIndex = index;
                if (vkRenderer != null) vkRenderer.setPostFXMode(index);
                autosaveGraphicsSettings();
            }

            @Override
            public void onReshadeEffectChanged(int index) {
                // Mirrors ReshadeSidebarPanelView.applyEffect() exactly, including the
                // effect-mode lookup table. ReShade itself is still never persisted — the
                // original ReshadeSidebarPanelView never wrote to Container or Shortcut
                // either, so this is session-only by design, not an oversight.
                if (vkRenderer == null) return;
                // Indices 0-11 are the original ReShade list (effectId 0, 10..20). Indices 12-16
                // are applyVibrance/Curves/CASLite/Technicolor/Levels (effectId 5..9), which were
                // implemented in window_postfx.frag but never reachable from any picker; wiring
                // them here keeps this table in sync with GraphicsSidebarPanel's RESHADE_EFFECTS.
                int[] effectModes = {0, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 5, 6, 7, 8, 9};
                if (index <= 0 || index >= effectModes.length) {
                    // ReShade's strength went into the shared sharpness; give the upscaler and
                    // DLS theirs back, or they keep it until the slider is touched.
                    vkRenderer.setSharpness(graphicsSharpnessPercent / 100f);
                    vkRenderer.setPostFXMode(0);
                    return;
                }
                vkRenderer.setFilterMode(0);
                vkRenderer.setSharpness(graphicsReshadeStrength / 100f);
                vkRenderer.setPostFXMode(effectModes[index]);
            }

            @Override
            public void onReshadeStrengthChanged(int percent) {
                graphicsReshadeStrength = percent;
                if (vkRenderer != null) vkRenderer.setSharpness(percent / 100f);
            }

            @Override
            public void onWfgChanged(boolean enabled, int qualityIndex, int modeIndex, int targetFps) {
                int q = Math.max(0, Math.min(WFG_FLOW_SIDES.length - 1, qualityIndex));
                int t = WfgSettings.clampTarget(targetFps, panelHz);
                if (vkRenderer != null) {
                    vkRenderer.setWfg(enabled, WFG_FLOW_SIDES[q], WFG_FAST_INTERP[q], t,
                            !WfgSettings.isTarget(modeIndex));
                }
                saveWfgSettings(enabled, q, WfgSettings.savedModeValue(modeIndex), t);
            }

            @Override
            public void onGpuTurboChanged(boolean enabled) {
                gpuTurboWanted = enabled;
                GpuTurbo.apply(enabled);
                saveGpuTurbo(enabled);
            }

        };

        GraphicsSidebarPanelHost.attach(ingameSidebar, R.id.LLSubGraphics, state, callbacks);
    }

    // Highest refresh rate the panel offers at its current resolution (what WFG switches to), or 0
    // when the display can't be queried.
    private int fastestPanelRefreshHz() {
        android.view.Display.Mode mode =
                VulkanXServerView.fastestMode(getWindowManager().getDefaultDisplay());
        return mode != null ? Math.round(mode.getRefreshRate()) : 0;
    }

    private int readWfgInt(String key, int fallback, int max) {
        String value = readGraphicsExtra(key);
        if (value.isEmpty()) return fallback;
        try {
            return Math.max(0, Math.min(max, Integer.parseInt(value)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // Saved where the other graphics settings are: the shortcut when launched from one, else the container.
    private void saveWfgSettings(boolean enabled, int quality, int mode, int targetFps) {
        if (shortcut != null) {
            shortcut.putExtra("wfgEnabled", enabled ? "1" : "0");
            shortcut.putExtra("wfgQuality", String.valueOf(quality));
            shortcut.putExtra("wfgMode", String.valueOf(mode));
            shortcut.putExtra("wfgTargetFps", String.valueOf(targetFps));
            shortcut.saveData();
        } else if (container != null) {
            container.putExtra("wfgEnabled", enabled ? "1" : "0");
            container.putExtra("wfgQuality", String.valueOf(quality));
            container.putExtra("wfgMode", String.valueOf(mode));
            container.putExtra("wfgTargetFps", String.valueOf(targetFps));
            container.saveData();
        }
    }

    // Shortcut-preferred, Container-fallback read — same priority SidebarCleanupView's
    // restoreShortcutGraphics() used (only it did this ~650ms after showing the Container
    // value first). Empty on both means "no saved value", handled by each caller's default.
    private String readGraphicsExtra(String key) {
        if (shortcut != null) {
            String value = shortcut.getExtra(key, "");
            if (!value.isEmpty()) return value;
        }
        return container != null ? container.getExtra(key, "") : "";
    }

    // Same shape as SidebarCleanupView's saveGraphicsState(): writes all three settings
    // together, to the Shortcut when one exists so each shortcut keeps its own graphics
    // preset, falling back to Container otherwise.
    private void autosaveGraphicsSettings() {
        String filter = String.valueOf(graphicsUpscalerEnabled ? graphicsUpscalerModeIndex + 2 : 0);
        String sharp = String.valueOf(graphicsSharpnessPercent);
        String post = String.valueOf(graphicsPostFxModeIndex);

        if (shortcut != null) {
            shortcut.putExtra("graphicsFilterMode", filter);
            shortcut.putExtra("graphicsSharpness", sharp);
            shortcut.putExtra("graphicsPostFXMode", post);
            shortcut.putExtra("graphicsColorMode", "0");
            shortcut.saveData();
        } else if (container != null) {
            container.putExtra("graphicsFilterMode", filter);
            container.putExtra("graphicsSharpness", sharp);
            container.putExtra("graphicsPostFXMode", post);
            container.putExtra("graphicsColorMode", "0");
            container.saveData();
        }
    }

    private int loadFpsLimit() {
        String savedLimit, oldPreset, oldEnabled;
        if (shortcut != null) {
            savedLimit = shortcut.getExtra("nativeFpsLimit", "");
            oldPreset = shortcut.getExtra("graphicsFpsPreset", "");
            oldEnabled = shortcut.getExtra("nativeFpsLimiterEnabled", "");
            if (savedLimit.isEmpty() && oldPreset.isEmpty() && oldEnabled.isEmpty() && container != null) {
                savedLimit = container.getExtra("nativeFpsLimit", "");
                oldPreset = container.getExtra("graphicsFpsPreset", "");
                oldEnabled = container.getExtra("nativeFpsLimiterEnabled", "");
            }
        } else if (container != null) {
            savedLimit = container.getExtra("nativeFpsLimit", "");
            oldPreset = container.getExtra("graphicsFpsPreset", "");
            oldEnabled = container.getExtra("nativeFpsLimiterEnabled", "");
        } else {
            return 0;
        }

        int limit = parsePositiveOrZero(savedLimit);
        if (savedLimit.isEmpty()) {
            int oldIndex = parsePositiveOrZero(oldPreset);
            int[] oldValues = {0, 30, 60, 90, 120};
            limit = oldIndex >= 0 && oldIndex < oldValues.length ? oldValues[oldIndex] : 0;
        }
        if ("0".equals(oldEnabled)) limit = 0;
        return limit;
    }

    private void saveFpsLimit(int fps) {
        if (shortcut != null) {
            shortcut.putExtra("nativeFpsLimiterEnabled", null);
            shortcut.putExtra("nativeFpsLimit", String.valueOf(fps));
            shortcut.saveData();
        } else if (container != null) {
            container.putExtra("nativeFpsLimiterEnabled", null);
            container.putExtra("nativeFpsLimit", String.valueOf(fps));
            container.saveData();
        }
    }

    private int parsePositiveOrZero(String value) {
        try {
            return Math.max(0, Integer.parseInt(value.trim()));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void setupSidebarInputControls() {
        if (inputControlsView == null || inputControlsManager == null) return;

        if (ingameSidebar == null) return;

        InputPanelCallbacks callbacks = new InputPanelCallbacks() {
            // Mirrors the old applySidebarInputControls(): always re-reads/re-persists the
            // full snapshot of profile + switches, whichever one just changed.
            @Override
            public void onControlsSettingsChanged(int profileId, boolean showTouchscreenControls,
                                                   boolean touchscreenHaptics) {
                inputControlsView.setShowTouchscreenControls(showTouchscreenControls);

                ArrayList<ControlsProfile> profiles = inputControlsManager.getProfiles();
                int position = -1;
                for (int i = 0; i < profiles.size(); i++) {
                    if (profiles.get(i).id == profileId) {
                        position = i;
                        break;
                    }
                }

                SharedPreferences.Editor editor = preferences.edit();
                editor.putBoolean("show_touchscreen_controls_enabled", showTouchscreenControls);
                editor.putBoolean("touchscreen_haptics_enabled", touchscreenHaptics);
                editor.putInt("selected_profile_index", position);
                editor.apply();

                if (position >= 0) {
                    showInputControls(profiles.get(position));
                } else {
                    hideInputControls();
                }
            }

            @Override
            public void onTouchscreenTimeout(boolean enabled) {
                isTouchscreenTimeout = enabled;
                inputControlsView.setAutoHideEnabled(enabled);
                preferences.edit().putBoolean("touchscreen_timeout_enabled", enabled).apply();
            }

            @Override
            public void onEditProfiles(int selectedProfileId) {
                // A profile is active -> the controls editor opens right over the game (grid and
                // toolbar on top of the frozen picture; it can switch profiles itself).
                // Controls Disabled -> the Input Controls screen, as before.
                final boolean editInGame = selectedProfileId >= 0
                        && inputControlsManager.getProfile(selectedProfileId) != null;
                Intent intent = null;
                if (!editInGame) {
                    intent = new Intent(XServerDisplayActivity.this, MainActivity.class);
                    intent.putExtra("edit_input_controls", true);
                    intent.putExtra("selected_profile_id", selectedProfileId >= 0 ? selectedProfileId : 0);
                }
                editorResultProfileId = -1;
                editInputControlsCallback = () -> {
                    // Keep a layout active after editing: the one the editor ended on (it can
                    // switch profiles in place), else the one active before. Profiles are
                    // reloaded first so the edits apply; if that profile was deleted,
                    // onControlsSettingsChanged finds no match and falls back to Disabled.
                    int profileId = editorResultProfileId >= 0 ? editorResultProfileId : selectedProfileId;
                    editorResultProfileId = -1;
                    // Read before hideInputControls(), which forces "show controls" back on.
                    boolean showControls = inputControlsView.isShowTouchscreenControls();
                    hideInputControls();
                    inputControlsManager.loadProfiles(true);
                    // Built-in icons are cached by id; the editor can override them
                    // (custom_icons/override_<id>.png), so drop the cache to pick that up.
                    inputControlsView.invalidateIconCache();
                    onControlsSettingsChanged(
                            profileId,
                            showControls,
                            preferences.getBoolean("touchscreen_haptics_enabled", false)
                    );
                    refreshInputPanel.run();
                };
                if (editInGame) startInGameControlsEditor(selectedProfileId);
                else controlsEditorActivityResultLauncher.launch(intent);
            }

            @Override
            public void onControlsOpacity(int percent, boolean commit) {
                float opacity = percent / 100f;
                if (commit) preferences.edit().putFloat("overlay_opacity", opacity).apply();
                inputControlsView.setOverlayOpacity(opacity);
                inputControlsView.invalidate();
            }

            @Override
            public void onShowKeyboard() {
                AppUtils.showKeyboard(XServerDisplayActivity.this);
                drawerLayout.closeDrawers();
            }

            @Override
            public void onVibration() {
                showVibrationDialog();
                drawerLayout.closeDrawers();
            }

            @Override
            public void onTouchMode(int mode) {
                if (mode == TouchpadView.MODE_OFF) {
                    // Touch surface off; the last Trackpad/Touchscreen choice is kept for when a
                    // mode is picked again.
                    isMouseDisabled = true;
                    // First the touch view (releases whatever the finger holds), then the
                    // server-wide block, which also releases held buttons before it closes.
                    if (touchpadView != null) touchpadView.setMouseEnabled(false);
                    xServer.setMouseDisabled(true);
                } else {
                    isMouseDisabled = false;
                    xServer.setMouseDisabled(false);
                    touchMode = mode == TouchpadView.MODE_TOUCHSCREEN ? TouchpadView.MODE_TOUCHSCREEN : TouchpadView.MODE_TRACKPAD;
                    simulateTouchScreen = touchMode == TouchpadView.MODE_TOUCHSCREEN;
                    if (touchpadView != null) {
                        touchpadView.setMouseEnabled(true);
                        touchpadView.setTouchMode(touchMode);
                    }
                }
                if (xServerView != null) xServerView.setCursorVisible(isDrawnCursorVisible());
            }

            @Override
            public void onCursorSpeed(int percent, boolean commit) {
                globalCursorSpeed = clampSpeedPercent(percent) / 100f;
                if (touchpadView != null) touchpadView.setSensitivity(globalCursorSpeed);
                // Same global setting as Settings > Cursor speed.
                if (commit) preferences.edit().putFloat("cursor_speed", globalCursorSpeed).apply();
            }

            @Override
            public void onTapToClick(boolean enabled) {
                isTapToClickEnabled = enabled;
                if (touchpadView != null) touchpadView.setTapToClickEnabled(enabled);
            }

            @Override
            public void onHideCursor(boolean enabled) {
                hideCursor = enabled;
                // Input is untouched; only the renderer's cursor overlay goes away/comes back.
                if (xServerView != null) xServerView.setCursorVisible(isDrawnCursorVisible());
                // Per-game setting: persist back to the shortcut like the in-game HUD choice.
                if (shortcut != null) {
                    shortcut.putExtra("hideCursor", enabled ? "1" : null);
                    shortcut.saveData();
                }
            }

            @Override
            public void onRelativeMouse(boolean enabled) {
                isRelativeMouseMovement = enabled;
                if (xServer != null)
                    xServer.setRelativeMouseMovement(isRelativeMouseMovement);
            }
        };

        refreshInputPanel = () -> {
            ArrayList<ControlsProfile> profiles = inputControlsManager.getProfiles(true);
            ArrayList<InputProfileOption> profileOptions = new ArrayList<>();
            int selectedProfileId = -1;
            for (ControlsProfile profile : profiles) {
                profileOptions.add(new InputProfileOption(profile.id, profile.getName()));
                if (inputControlsView.getProfile() != null && profile.id == inputControlsView.getProfile().id)
                    selectedProfileId = profile.id;
            }

            InputPanelState state = new InputPanelState(
                    profileOptions,
                    selectedProfileId,
                    inputControlsView.isShowTouchscreenControls(),
                    isTouchscreenTimeout,
                    preferences.getBoolean("touchscreen_haptics_enabled", false),
                    Math.round(preferences.getFloat("overlay_opacity", InputControlsView.DEFAULT_OVERLAY_OPACITY) * 100f),
                    isRelativeMouseMovement,
                    isMouseDisabled ? TouchpadView.MODE_OFF : touchMode,
                    Math.round(globalCursorSpeed * 100f),
                    isTapToClickEnabled,
                    hideCursor
            );
            InputSidebarPanelHost.attach(ingameSidebar, R.id.LLSubInput, state, callbacks);
        };
        refreshInputPanel.run();
    }

    /** Cursor Speed uses the Settings range: 10..200 %. */
    private static int clampSpeedPercent(int percent) {
        return Math.max(10, Math.min(200, percent));
    }

    private void simulateConfirmInputControlsDialog() {

        boolean isShowTouchscreenControls = preferences.getBoolean("show_touchscreen_controls_enabled", false);

        inputControlsView.setShowTouchscreenControls(isShowTouchscreenControls);

        boolean isHapticsEnabled = preferences.getBoolean("touchscreen_haptics_enabled", false);

        SharedPreferences.Editor editor = preferences.edit();
        editor.putBoolean("touchscreen_haptics_enabled", isHapticsEnabled);
        editor.apply();

        int selectedProfileIndex = preferences.getInt("selected_profile_index", -1);
        ArrayList<ControlsProfile> profiles = inputControlsManager.getProfiles(true);

        if (selectedProfileIndex >= 0 && selectedProfileIndex < profiles.size()) {
            showInputControls(profiles.get(selectedProfileIndex));
        } else {
            hideInputControls();
        }

        Log.d("XServerDisplayActivity", "Input controls simulated confirmation executed.");
    }

    private void showInputControls(ControlsProfile profile) {
        inputControlsView.setProfile(profile);
        inputControlsView.setVisibility(View.VISIBLE);
        inputControlsView.requestFocus();

        // One global Cursor Speed for touch and for the profile's stick/button mouse moves.
        touchpadView.setSensitivity(globalCursorSpeed);

        inputControlsView.invalidate();
        winHandler.sendGamepadState();
    }

    private void hideInputControls() {
        inputControlsView.setShowTouchscreenControls(true);
        inputControlsView.setVisibility(View.GONE);
        inputControlsView.setProfile(null);

        touchpadView.setSensitivity(globalCursorSpeed);
        // No controls any more: no pointer may stay on the touchpad's ignore list.
        touchpadView.setPointerIdsToIgnore(java.util.Collections.emptySet());

        inputControlsView.invalidate();
        winHandler.sendGamepadState();
    }

    private String getSelectedOpenGLDriver() {
        return "freedreno".equalsIgnoreCase(graphicsDriver) ? "freedreno" : "zink";
    }

    // Patch component of the driver's Vulkan version ("1.3.<patch>"). GPUInformation returns
    // "Unknown" when the query fails (driver not installed/broken meta.json); splitting that and
    // taking [2] used to throw ArrayIndexOutOfBoundsException and abort the container launch.
    // Falls back to the system driver's patch, then to 0.
    private String resolveVulkanPatchVersion(String driverId) {
        String patch = vulkanPatchOf(GPUInformation.getVulkanVersion(driverId, this));
        if (patch == null && !"System".equals(driverId)) {
            patch = vulkanPatchOf(GPUInformation.getVulkanVersion("System", this));
        }
        return patch != null ? patch : "0";
    }

    private static String vulkanPatchOf(String version) {
        if (version == null) return null;
        String[] parts = version.split("\\.");
        return parts.length >= 3 && parts[2].matches("\\d+") ? parts[2] : null;
    }

    private void applyOpenGLDriverEnvVars() throws IOException {
        boolean freedreno = "freedreno".equals(getSelectedOpenGLDriver());
        File driverPath = OpenGLDriverLoader.resolve(this, freedreno);
        String libraryPath = envVars.get("LD_LIBRARY_PATH");
        if (libraryPath.isEmpty()) libraryPath = imageFs.getLibDir() + ":/system/lib64";
        envVars.put("LD_LIBRARY_PATH", driverPath.getAbsolutePath() + ":" + libraryPath);
        Log.d("XServerDisplayActivity", "OpenGL driver directory: " + driverPath);

        if (freedreno) envVars.remove("GALLIUM_DRIVER");
        else envVars.put("GALLIUM_DRIVER", "zink");
        envVars.put("MESA_LOADER_DRIVER_OVERRIDE", freedreno ? "kgsl" : "zink");

        if (freedreno) {
            envVars.remove("ZINK_DESCRIPTORS");
            envVars.remove("ZINK_DEBUG");
            envVars.remove("ZINK_INLINE_UNIFORMS");
            if (!envVars.has("FD_MESA_DEBUG")) envVars.put("FD_MESA_DEBUG", "hiprio");
            if (!envVars.has("vblank_mode")) envVars.put("vblank_mode", "0");
        } else {
            if (!envVars.has("ZINK_DESCRIPTORS")) envVars.put("ZINK_DESCRIPTORS", "lazy");
            if (!envVars.has("ZINK_DEBUG")) envVars.put("ZINK_DEBUG", "compact");
        }
    }

    // MESA_VK_WSI_DEBUG is a comma separated flag list: flags must not overwrite each other.
    private void appendWsiDebugFlag(String flag) {
        String current = envVars.get("MESA_VK_WSI_DEBUG");
        if (current.isEmpty()) {
            envVars.put("MESA_VK_WSI_DEBUG", flag);
            return;
        }
        for (String existing : current.split(",")) {
            if (existing.trim().equals(flag)) return;
        }
        envVars.put("MESA_VK_WSI_DEBUG", current + "," + flag);
    }

    // Texture sharpness "Auto" (dxwrapperConfig lodBias=auto): the mip LOD bias matching the spatial
    // upscaler this game starts with (2 SGSR, 3 SGSR+, 4 Lanczos 2, 6 SGSR HQ); other filters give 0.
    // Mode 7 (NIS) was removed and remaps to SGSR like everywhere else.
    // DXVK reads it once at device creation, so a filter changed later in the sidebar applies next launch.
    private float autoTextureLodBias() {
        try {
            int mode;
            String saved = readGraphicsExtra("graphicsFilterMode");
            if (!saved.isEmpty() && Integer.parseInt(saved) > 0) {
                mode = Integer.parseInt(saved);
            } else {
                mode = shortcut != null ? shortcut.getRendererFilterMode()
                        : (container != null ? container.getRendererFilterMode() : 0);
            }
            if (mode == 7) mode = 2;   // old saved NIS -> SGSR, same as the renderer's remap
            boolean spatial = mode == 2 || mode == 3 || mode == 4 || mode == 6;
            if (!spatial || xServer == null || xServer.screenInfo == null) return 0f;
            android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(dm);
            return DXVKConfig.autoLodBias(xServer.screenInfo.width, xServer.screenInfo.height,
                    dm.widthPixels, dm.heightPixels);
        } catch (Exception e) {
            return 0f;
        }
    }

    private void extractGraphicsDriverFiles() {
        String adrenoToolsDriverId = graphicsDriverConfig.get("version");

        Log.d("GraphicsDriverExtraction", "Adrenotools DriverID: " + adrenoToolsDriverId);

        File rootDir = imageFs.getRootDir();

        if (dxwrapper.contains("dxvk")) {
            DXVKConfig.setEnvVars(this, dxwrapperConfig, envVars, autoTextureLodBias());
            String version = dxwrapperConfig.get("version");
            if (version.equals("1.11.1-sarek")) {
                Log.d("GraphicsDriverExtraction", "Disabling Wrapper PATCH_OPCONSTCOMP SPIR-V pass");
                envVars.put("WRAPPER_NO_PATCH_OPCONSTCOMP", "1");
            }
        } else {
            WineD3DConfig.setEnvVars(this, dxwrapperConfig, graphicsDriverConfig, envVars);
        }

        boolean useDRI3 = preferences.getBoolean("use_dri3", true);
        if (!useDRI3) {
            appendWsiDebugFlag("sw");
        }

        envVars.put("VK_ICD_FILENAMES", imageFs.getShareDir() + "/vulkan/icd.d/wrapper_icd.aarch64.json");

        // The marker name carries the id of the bundled wrapper (the first 8 hex digits of
        // assets/graphics_driver/wrapper_wl.tzst's SHA-256) and of extra_libs: a new build changes
        // the name, so every ImageFS gets it once. There is a single wrapper (mesa26 based).
        File graphicsRuntimeMarker = new File(rootDir,
                "usr/lib/.winlator-graphics-runtime-" + WRAPPER_BUILD_ID + "-25b50a11-v2");
        // Left by the removed Wrapper Legacy option.
        File obsoleteVariantMarker = new File(rootDir, "usr/lib/.winlator-graphics-wrapper-variant");
        if (obsoleteVariantMarker.isFile()) obsoleteVariantMarker.delete();
        boolean installCommonRuntime = firstTimeBoot || !graphicsRuntimeMarker.isFile();
        if (installCommonRuntime) {
            Log.d("XServerDisplayActivity", "Installing graphics wrapper " + WRAPPER_BUILD_ID);
            boolean installed = TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this,
                    "graphics_driver/wrapper_wl.tzst", rootDir);
            installed &= TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "layers" + ".tzst",
                    rootDir);
            installed &= TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this,
                    "graphics_driver/extra_libs" + ".tzst", rootDir);
            if (installed) FileUtils.writeString(graphicsRuntimeMarker,
                    "wrapper=" + WRAPPER_BUILD_ID + ";extra_libs=25b50a11;layers=9d57736d;opengl=split-v1");
        }

        if (!"System".equals(adrenoToolsDriverId)) {
            AdrenotoolsManager adrenotoolsManager = new AdrenotoolsManager(this);
            adrenotoolsManager.setDriverById(envVars, imageFs, adrenoToolsDriverId);
        }

        String vulkanVersion = graphicsDriverConfig.get("vulkanVersion");
        vulkanVersion = vulkanVersion + "." + resolveVulkanPatchVersion(adrenoToolsDriverId);
        envVars.put("WRAPPER_VK_VERSION", vulkanVersion);

        String blacklistedExtensions = graphicsDriverConfig.get("blacklistedExtensions");
        envVars.put("WRAPPER_EXTENSION_BLACKLIST", blacklistedExtensions);

        // GPU Spoof: WRAPPER_VENDOR_ID / DEVICE_ID / DEVICE_NAME / DRIVER_ID / DRIVER_NAME /
        // DRIVER_INFO / DRIVER_VERSION, only for the fields the user filled in. Still skipped
        // with DXVK 1.11.1-sarek, like the old GPU Name.
        String dxvkVersion = dxwrapperConfig.get("version");
        if (!"1.11.1-sarek".equals(dxvkVersion)) {
            GpuSpoof.applyEnv(graphicsDriverConfig, envVars);
        }

        String maxDeviceMemory = graphicsDriverConfig.get("maxDeviceMemory");
        if (maxDeviceMemory != null && Integer.parseInt(maxDeviceMemory) > 0)
            envVars.put("WRAPPER_VMEM_MAX_SIZE", maxDeviceMemory);

        String memoryBudgetMode = graphicsDriverConfig.get("memoryBudgetMode");
        envVars.put("WRAPPER_MEMORY_BUDGET_MODE",
                memoryBudgetMode != null ? memoryBudgetMode : "off");

        // No swapchain length pinning for any mode: the X server (PresentExtension) keeps the
        // newest presented pixmap until the next present, so with two images the guest's next
        // buffer only comes back once its previous frame has finished on the GPU and reached the
        // server - no CPU/GPU overlap. The WSI's own count (at least 3) applies to every mode;
        // WRAPPER_MAX_IMAGE_COUNT stays available as a manual environment variable.
        String presentMode = graphicsDriverConfig.get("presentMode");
        envVars.put("MESA_VK_WSI_PRESENT_MODE", presentMode);

        String resourceType = graphicsDriverConfig.get("resourceType");
        envVars.put("WRAPPER_RESOURCE_TYPE", resourceType);

        // "Sync Frame" (WSI forcesync) is gone: the wrappers now wait for each frame's render
        // fence in their present thread themselves, without blocking the game's thread.

        String disablePresentWait = graphicsDriverConfig.get("disablePresentWait");
        envVars.put("WRAPPER_DISABLE_PRESENT_WAIT", disablePresentWait);

        String bcnEmulation = graphicsDriverConfig.get("bcnEmulation");
        String bcnEmulationType = graphicsDriverConfig.get("bcnEmulationType");

        switch (bcnEmulation) {
            case "auto" -> {
                if (bcnEmulationType.equals("compute") && GPUInformation.getVendorID(null, null) != 0x5143) {
                    envVars.put("ENABLE_BCN_COMPUTE", "1");
                    envVars.put("BCN_COMPUTE_AUTO", "1");
                }
                envVars.put("WRAPPER_EMULATE_BCN", "3");
            }
            case "full" -> {
                if (bcnEmulationType.equals("compute") && GPUInformation.getVendorID(null, null) != 0x5143) {
                    envVars.put("ENABLE_BCN_COMPUTE", "1");
                    envVars.put("BCN_COMPUTE_AUTO", "0");
                }
                envVars.put("WRAPPER_EMULATE_BCN", "2");
            }
            case "none" -> envVars.put("WRAPPER_EMULATE_BCN", "0");
            default -> envVars.put("WRAPPER_EMULATE_BCN", "1");
        }

        String bcnEmulationCache = graphicsDriverConfig.get("bcnEmulationCache");
        envVars.put("WRAPPER_USE_BCN_CACHE", bcnEmulationCache);

        if (!vkbasaltConfig.isEmpty()) {
            envVars.put("ENABLE_VKBASALT", "1");
            envVars.put("VKBASALT_CONFIG", vkbasaltConfig);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // While paused, swallow touches so they don't reach the game - but not when the drawer is open
        // or a themed overlay (e.g. the Exit confirmation) is on screen, otherwise its buttons are dead.
        // (The controls editor needs its touches even when the game was paused by hand.)
        if (isPaused && controlsEditor == null && !ThemedAlertHost.isShowing()
                && (drawerLayout == null || !drawerLayout.isDrawerOpen(GravityCompat.START))) return true;
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        // Physical controller sticks / triggers / HAT: WinHandler updates the pad and runs the
        // profile's bindings (InputControlsView) itself, so nothing depends on which view has
        // focus. Returning true also stops the framework from turning the stick into D-pad keys.
        // Paused by hand: the game is frozen, so sticks / mouse must not pile up input that would
        // hit it all at once on Resume. The framework still handles it (drawer, dialogs).
        if (isPaused || controlsEditor != null) return super.dispatchGenericMotionEvent(event);

        if (winHandler != null && winHandler.onGenericMotionEvent(event)) return true;

        boolean handledByTouchpadView = touchpadView != null && touchpadView.onExternalMouseEvent(event);
        boolean handledBySuper = super.dispatchGenericMotionEvent(event);
        return handledByTouchpadView || handledBySuper;
    }

    private static final int RECAPTURE_DELAY_MS = 10000;

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // A text field in the sidebar (Custom FPS) is being edited: numeric IMEs deliver digits and
        // backspace as KeyEvents, which the X server keyboard would otherwise swallow below.
        if (isSidebarTextInputActive()) return super.dispatchKeyEvent(event);

        // Controls editor over the game: nothing reaches the game; Back (onBackPressed) and text
        // typed into the settings panel take the normal view path. As in game, everything from a
        // game controller is consumed so it can't turn into focus navigation.
        if (controlsEditor != null) {
            if (ExternalController.isGameController(event.getDevice())) return true;
            return super.dispatchKeyEvent(event);
        }

        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_MODE || event.getKeyCode() == KeyEvent.KEYCODE_HOME
                    || event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_SELECT) {
                boolean handled = inputControlsView.onKeyEvent(event)
                        || (winHandler != null && winHandler.onKeyEvent(event))
                                && (xServer != null && xServer.keyboard.onKeyEvent(event));
                return true;
            }
        }

        // Paused by hand: new presses would queue up for the frozen game and all land on Resume.
        // Releases (ACTION_UP) still go through below so a key held when the pause began does not
        // stay stuck. Back, and anything while the drawer / a dialog is up, keep working.
        if (isPaused && event.getAction() != KeyEvent.ACTION_UP) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK || ThemedAlertHost.isShowing()
                    || (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)))
                return super.dispatchKeyEvent(event);
            return true;
        }

        if (inputControlsView != null && inputControlsView.onKeyEvent(event)) return true;
        if (winHandler != null && winHandler.onKeyEvent(event)) return true;
        if (xServer != null && xServer.keyboard.onKeyEvent(event)) return true;
        // Everything from a game controller is consumed, handled or not (key repeats, unknown
        // buttons): an unhandled gamepad key makes the framework generate fallback keys
        // (B -> BACK, A -> DPAD_CENTER) and run D-pad focus navigation between our views.
        if (ExternalController.isGameController(event.getDevice())) return true;
        return super.dispatchKeyEvent(event);
    }

    public InputControlsView getInputControlsView() {
        return inputControlsView;
    }

    private static final String TAG = "DXWrapperExtraction";

    private void extractDXWrapperFiles(String dxwrapper) {
        final String[] dlls = { "d3d10.dll", "d3d10_1.dll", "d3d10core.dll", "d3d11.dll", "d3d12.dll", "d3d12core.dll",
                "d3d8.dll", "d3d9.dll", "dxgi.dll", "ddraw.dll", "d3dimm.dll" };

        File rootDir = imageFs.getRootDir();
        File windowsDir = new File(rootDir, ImageFs.WINEPREFIX + "/drive_c/windows");

        if (dxwrapper.contains("dxvk")) {
            Log.d(TAG, "Extracting DXVK wrapper files, version: " + dxwrapper);

            String dxvkWrapper = dxwrapper.split(";")[0];
            String vkd3dWrapper = dxwrapper.split(";")[1];
            String ddrawrapper = dxwrapper.split(";")[2];

            ContentProfile dxvkProfile = contentsManager.getProfileByEntryName(dxvkWrapper);
            if (dxvkProfile != null) {
                Log.d(TAG, "Applying user-defined DXVK content profile: " + dxvkWrapper);
                contentsManager.applyContent(dxvkProfile);
            } else {
                Log.d(TAG, "Extracting fallback DXVK .tzst archive: " + dxvkWrapper);
                TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "dxwrapper/" + dxvkWrapper + ".tzst", windowsDir, onExtractFileListener);

                if (compareVersion(dxvkWrapper, "2.4") < 0) {
                    Log.d(TAG, "Extracting d8vk as part of DXVK version " + dxvkWrapper);
                    TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "dxwrapper/d8vk-" + DefaultVersion.D8VK + ".tzst", windowsDir, onExtractFileListener);
                }
            }

            if (vkd3dWrapper.contains("None")) {
                Log.d(TAG, "No VKD3D has been selected, restoring original d3d12");
                restoreOriginalDllFiles(new String[] { "d3d12.dll", "d3d12core.dll" });
            } else {
                ContentProfile vkd3dProfile = contentsManager.getProfileByEntryName(vkd3dWrapper);
                if (vkd3dProfile != null) {
                    Log.d(TAG, "Applying user-defined VKD3D content profile: " + vkd3dWrapper);
                    contentsManager.applyContent(vkd3dProfile);
                } else {
                    Log.d(TAG, "Extracting fallback VKD3D .tzst archive: " + vkd3dWrapper);
                    TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "dxwrapper/" + vkd3dWrapper + ".tzst", windowsDir, onExtractFileListener);
                }
            }

            Log.d(TAG, "Extracting nglide wrapper");
            TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "ddrawrapper/nglide.tzst", windowsDir, onExtractFileListener);

            if (ddrawrapper.equalsIgnoreCase("none")) {
                Log.d(TAG, "No DDRaw wrapper has been selected, restoring original ddraw files");
                restoreOriginalDllFiles(new String[] { "ddraw.dll", "d3dimm.dll" });
            } else {
                if (ddrawrapper.equals("cnc-ddraw"))
                    envVars.put("CNC_DDRAW_CONFIG_FILE", "C:\\windows\\syswow64\\ddraw.ini");

                Log.d(TAG, "Extracting ddrawrapper " + ddrawrapper);
                TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "ddrawrapper/" + ddrawrapper + ".tzst", windowsDir, onExtractFileListener);
            }

            Log.d(TAG, "Finished extraction of DXVK wrapper files, version: " + dxwrapper);
        } else if (dxwrapper.contains("wined3d")) {
            Log.d(TAG, "Restoring original DLL files for wined3d.");
            restoreOriginalDllFiles(dlls);
        }
    }

    private static int compareVersion(String varA, String varB) {
        int[] a = parseSemverLoose(varA);
        int[] b = parseSemverLoose(varB);

        if (a[0] != b[0])
            return a[0] - b[0];
        if (a[1] != b[1])
            return a[1] - b[1];
        return a[2] - b[2];
    }

    private static final Pattern SEMVER_LOOSE = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");

    private static int[] parseSemverLoose(String s) {
        if (s == null)
            return new int[] { 0, 0, 0 };

        Matcher m = SEMVER_LOOSE.matcher(s);

        String g1 = null, g2 = null, g3 = null;
        while (m.find()) {
            g1 = m.group(1);
            g2 = m.group(2);
            g3 = m.group(3);
        }

        if (g1 == null || g2 == null) {
            return new int[] { 0, 0, 0 };
        }

        int major = safeParseInt(g1);
        int minor = safeParseInt(g2);
        int patch = safeParseInt(g3);
        return new int[] { major, minor, patch };
    }

    private static int safeParseInt(String s) {
        if (s == null || s.isEmpty())
            return 0;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void extractWinComponentFiles() {
        Log.d("XServerDisplayActivity", "Extracting WinComponents");
        File rootDir = imageFs.getRootDir();
        File windowsDir = new File(rootDir, ImageFs.WINEPREFIX + "/drive_c/windows");
        File systemRegFile = new File(rootDir, ImageFs.WINEPREFIX + "/system.reg");

        try {
            JSONObject wincomponentsJSONObject = new JSONObject(
                    FileUtils.readString(this, "wincomponents/wincomponents.json"));
            ArrayList<String> dlls = new ArrayList<>();
            String wincomponents = shortcut != null ? shortcut.getExtra("wincomponents", container.getWinComponents())
                    : container.getWinComponents();

            Iterator<String[]> oldWinComponentsIter = new KeyValueSet(
                    container.getExtra("wincomponents", Container.FALLBACK_WINCOMPONENTS)).iterator();

            for (String[] wincomponent : new KeyValueSet(wincomponents)) {
                if (wincomponent[1].equals(oldWinComponentsIter.next()[1]) && !firstTimeBoot)
                    continue;
                String identifier = wincomponent[0];
                boolean useNative = wincomponent[1].equals("1");

                if (useNative) {
                    TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "wincomponents/" + identifier + ".tzst", windowsDir, onExtractFileListener);
                } else {
                    JSONArray dlnames = wincomponentsJSONObject.getJSONArray(identifier);
                    for (int i = 0; i < dlnames.length(); i++) {
                        String dlname = dlnames.getString(i);
                        dlls.add(!dlname.endsWith(".exe") ? dlname + ".dll" : dlname);
                    }
                }
                Log.d("XServerDisplayActivity",
                        "Setting wincomponent " + identifier + " to " + String.valueOf(useNative));
                WineUtils.overrideWinComponentDlls(this, container, identifier, useNative);
                WineUtils.setWinComponentRegistryKeys(systemRegFile, identifier, useNative, this);
            }

            if (!dlls.isEmpty())
                restoreOriginalDllFiles(dlls.toArray(new String[0]));
        } catch (JSONException e) {
        }
    }

    private void restoreOriginalDllFiles(final String... dlls) {
        File rootDir = imageFs.getRootDir();
        File windowsDir = new File(rootDir, ImageFs.WINEPREFIX + "/drive_c/windows");
        File system32dlls = null;
        File syswow64dlls = null;

        if (wineInfo.isArm64EC())
            system32dlls = new File(imageFs.getWinePath() + "/lib/wine/aarch64-windows");
        else
            system32dlls = new File(imageFs.getWinePath() + "/lib/wine/x86_64-windows");

        syswow64dlls = new File(imageFs.getWinePath() + "/lib/wine/i386-windows");

        for (String dll : dlls) {
            File srcFile = new File(system32dlls, dll);
            File dstFile = new File(windowsDir, "system32/" + dll);
            FileUtils.copy(srcFile, dstFile);
            srcFile = new File(syswow64dlls, dll);
            dstFile = new File(windowsDir, "syswow64/" + dll);
            FileUtils.copy(srcFile, dstFile);
        }
    }

    private String getWineStartCommand() {

        EnvVars envVars = getOverrideEnvVars();

        String args = "";

        if (shortcut != null) {
            String execArgs = shortcut.getExtra("execArgs");
            execArgs = !execArgs.isEmpty() ? " " + execArgs : "";

            if (shortcut.path.endsWith(".lnk")) {
                args += "\"" + shortcut.path + "\"" + execArgs;
            } else {
                int closingQuote = shortcut.path.startsWith("\"") ? shortcut.path.indexOf('"', 1) : -1;
                String fullPath = closingQuote > 0 ? shortcut.path.substring(1, closingQuote) : shortcut.path.replace("\"", "");
                if (closingQuote > 0) {
                    execArgs = shortcut.path.substring(closingQuote + 1) + execArgs;
                }
                String exeDir;
                String filename;

                if (fullPath.contains("\\")) {
                    int lastSlash = fullPath.lastIndexOf("\\");
                    if (lastSlash != -1) {
                        int dirEnd = lastSlash == 2 && fullPath.charAt(1) == ':' ? lastSlash + 1 : lastSlash;
                        exeDir = fullPath.substring(0, dirEnd);
                        filename = fullPath.substring(lastSlash + 1);
                    } else {
                        exeDir = "D:\\";
                        filename = fullPath;
                    }
                } else {
                    exeDir = FileUtils.getDirname(fullPath);
                    filename = FileUtils.getName(fullPath);
                }

                int dotIndex = filename.lastIndexOf(".");
                int spaceIndex = (closingQuote == -1 && dotIndex != -1) ? filename.indexOf(" ", dotIndex) : -1;

                if (spaceIndex != -1) {
                    execArgs = filename.substring(spaceIndex + 1) + execArgs;
                    filename = filename.substring(0, spaceIndex);
                }

                args += "/dir " + StringUtils.escapeDOSPath(exeDir) + " \"" + filename + "\"" + execArgs;
            }
        } else {

            if (envVars.has("EXTRA_EXEC_ARGS")) {
                args += " " + envVars.get("EXTRA_EXEC_ARGS");
                envVars.remove("EXTRA_EXEC_ARGS");
            } else {
                args += "\"wfm.exe\"";
            }
        }

        String command = "winhandler.exe " + args;

        return command;
    }

    private String getExecutable() {
        String filename = "wfm.exe";
        if (shortcut != null && shortcut.path != null) {
            String cleanPath = shortcut.path.replace("\"", "");
            int lastSlash = cleanPath.lastIndexOf('/');
            int lastBackslash = cleanPath.lastIndexOf('\\');
            int lastSeparator = Math.max(lastSlash, lastBackslash);
            if (lastSeparator != -1) {
                filename = cleanPath.substring(lastSeparator + 1);
            } else {
                filename = cleanPath;
            }
        }
        return filename;
    }

    public XServer getXServer() {
        return xServer;
    }

    public WinHandler getWinHandler() {
        return winHandler;
    }

    public XServerRendererView getXServerView() {
        return xServerView;
    }

    public Container getContainer() {
        return container;
    }

    public void setDXWrapper(String dxwrapper) {
        this.dxwrapper = dxwrapper;
    }

    public EnvVars getOverrideEnvVars() {
        if (overrideEnvVars == null) {
            overrideEnvVars = new EnvVars();
        }
        return overrideEnvVars;
    }

    // DirectAudio is only offered for Proton 9 / 11 arm64ec; it must be on disk (Wine layer + prefix)
    // before the registry names it.
    private void installDirectAudio() {
        if (!DirectAudioDriver.INSTANCE.isSelected(audioDriver)) return;
        if (!DirectAudioDriver.INSTANCE.install(this, imageFs, wineInfo)) {
            runOnUiThread(() -> WinToast.show(this, UiStrings.get(R.string.ui_directaudio_install_failed), Toast.LENGTH_LONG));
        }
    }

    private void changeWineAudioDriver() {
        if (!audioDriver.equals(container.getExtra("audioDriver"))) {
            File rootDir = imageFs.getRootDir();
            File userRegFile = new File(rootDir, ImageFs.WINEPREFIX + "/user.reg");
            try (WineRegistryEditor registryEditor = new WineRegistryEditor(userRegFile)) {
                if (audioDriver.equals("alsa")) {
                    registryEditor.setStringValue("Software\\Wine\\Drivers", "Audio", "alsa");
                } else if (audioDriver.equals("pulse-audio-gn")) {
                    registryEditor.setStringValue("Software\\Wine\\Drivers", "Audio", "pulse");
                } else if (DirectAudioDriver.INSTANCE.isSelected(audioDriver)) {
                    registryEditor.setStringValue("Software\\Wine\\Drivers", "Audio", DirectAudioDriver.IDENTIFIER);
                }
            }
            container.putExtra("audioDriver", audioDriver);
            container.saveData();
        }
    }


    private void applyGameRefreshRateUnlock() {
        final String x11DriverKey = "Software\\Wine\\X11 Driver";
        final boolean xrandrCapable = isSelectedWineXrandrCapable();
        File userRegFile = new File(imageFs.getRootDir(), ImageFs.WINEPREFIX + "/user.reg");

        try (WineRegistryEditor registryEditor = new WineRegistryEditor(userRegFile)) {
            if (xrandrCapable) {
                registryEditor.setStringValue(x11DriverKey, "EmulateModelist", "Y");
                registryEditor.setStringValue(x11DriverKey, "EmulateModeset", "Y");
            } else {
                registryEditor.removeValue(x11DriverKey, "EmulateModelist");
                registryEditor.removeValue(x11DriverKey, "EmulateModeset");
            }
            registryEditor.setStringValue(x11DriverKey, "ClientSideWithRender", "N");
        }

        Log.d("XServerDisplayActivity", "RandR Wine mode emulation: "
                + (xrandrCapable ? "disabled" : "unchanged (layer has no XRandR)"));
    }

    private boolean isSelectedWineXrandrCapable() {
        if (wineInfo == null || wineInfo.path == null || wineInfo.path.isEmpty()) return false;

        String cacheKey = wineInfo.identifier() + "@" + wineInfo.path;
        synchronized (WINE_XRANDR_SUPPORT_CACHE) {
            Boolean cached = WINE_XRANDR_SUPPORT_CACHE.get(cacheKey);
            if (cached != null) return cached;
        }

        File winex11 = new File(wineInfo.path, "lib/wine/aarch64-unix/winex11.so");
        if (!winex11.isFile()) {
            winex11 = new File(wineInfo.path, "lib/wine/x86_64-unix/winex11.so");
        }

        boolean capable = winex11.isFile()
                && fileContainsAny(winex11, "libXrandr.so", "RRQueryVersion")
                && !fileContainsAny(winex11, "XRandR support not compiled in.");

        synchronized (WINE_XRANDR_SUPPORT_CACHE) {
            WINE_XRANDR_SUPPORT_CACHE.put(cacheKey, capable);
        }
        return capable;
    }

    private static boolean fileContainsAny(File file, String... markers) {
        byte[][] needles = new byte[markers.length][];
        int maxNeedle = 0;
        for (int i = 0; i < markers.length; i++) {
            needles[i] = markers[i].getBytes(StandardCharsets.US_ASCII);
            maxNeedle = Math.max(maxNeedle, needles[i].length);
        }

        final int chunkSize = 64 * 1024;
        byte[] buffer = new byte[chunkSize + maxNeedle];
        try (FileInputStream input = new FileInputStream(file)) {
            int carry = 0;
            int read;
            while ((read = input.read(buffer, carry, chunkSize)) != -1) {
                int length = carry + read;
                for (byte[] needle : needles) {
                    if (indexOfBytes(buffer, length, needle) >= 0) return true;
                }

                carry = Math.min(length, maxNeedle - 1);
                System.arraycopy(buffer, length - carry, buffer, 0, carry);
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    private static int indexOfBytes(byte[] haystack, int haystackLength, byte[] needle) {
        if (needle.length == 0 || needle.length > haystackLength) return -1;

        outer:
        for (int i = 0; i <= haystackLength - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    private void applyGeneralPatches(Container container) {
        File rootDir = imageFs.getRootDir();
        TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, this, "container_pattern_common.tzst", rootDir);
        WineUtils.applySystemTweaks(this, wineInfo);
        container.putExtra("graphicsDriver", null);
        container.putExtra("desktopTheme", null);
    }

    public float getRefreshRate() {
        return refreshRate;
    }

    public boolean isShowFPS() {
        if (container == null) return false;
        return resolveHudMode() != 0;
    }

    // Thread Placement: per-container option, a shortcut can override it. Off unless switched on.
    private boolean isThreadPlacementEnabled() {
        String fallback = container != null ? container.getExtra("threadPlacement", "0") : "0";
        String value = shortcut != null ? shortcut.getExtra("threadPlacement", fallback) : fallback;
        return "1".equals(value);
    }

    private void startThreadPlacement() {
        if (!isThreadPlacementEnabled()) return;
        if (threadPlacementController == null) threadPlacementController = ThreadPlacementController.create();
        if (threadPlacementController != null) threadPlacementController.start();
    }

    // Wine is about to be killed (release) or the app left the foreground (stop, resumed later).
    private void stopThreadPlacement(boolean release) {
        if (threadPlacementController == null) return;
        if (release) {
            threadPlacementController.release();
            threadPlacementController = null;
        } else {
            threadPlacementController.stop();
        }
    }

    // GPU Turbo: the container option (a shortcut can override it) only decides whether the toggle
    // is offered in the in-game menu. The switch itself is saved where the other graphics settings
    // are and applied again at every launch; it is cleared whenever the game is left.
    private boolean gpuTurboMenuVisible;
    private boolean gpuTurboWanted;

    private void initGpuTurbo() {
        String fallback = container != null ? container.getExtra("gpuTurboMenu", "0") : "0";
        String option = shortcut != null ? shortcut.getExtra("gpuTurboMenu", fallback) : fallback;
        gpuTurboMenuVisible = "1".equals(option) && GpuTurbo.isSupported();
        gpuTurboWanted = gpuTurboMenuVisible && "1".equals(readGraphicsExtra("gpuTurbo"));
        GpuTurbo.clearStale();
        GpuTurbo.apply(gpuTurboWanted);
    }

    private void saveGpuTurbo(boolean enabled) {
        if (shortcut != null) {
            shortcut.putExtra("gpuTurbo", enabled ? "1" : "0");
            shortcut.saveData();
        } else if (container != null) {
            container.putExtra("gpuTurbo", enabled ? "1" : "0");
            container.saveData();
        }
    }

    private void assignTaskAffinity(int window) {
        if (taskAffinityMask == 0 || taskAffinityMaskWoW64 == 0)
            return;
        int processId = xServer.getWindowProcessId(window);
        String className = xServer.getWindowClassName(window);
        int processAffinity = xServer.isWindowWoW64(window) ? taskAffinityMaskWoW64 : taskAffinityMask;

        if (processId > 0) {
            // Once per process and mask. SetProcessAffinityMask rewrites the mask of every thread
            // of the process even when nothing changes, so sending it on every map (menus,
            // popups) undid the game's own SetThreadAffinityMask pins and the thread placement.
            synchronized (assignedAffinity) {
                Integer previous = assignedAffinity.put(processId, processAffinity);
                if (previous != null && previous == processAffinity) return;
            }
            winHandler.setProcessAffinity(processId, processAffinity);
        } else if (!className.isEmpty()) {
            winHandler.setProcessAffinity(className, processAffinity);
        }
    }

    /** @param propName the property that was set on the window, null when the window is gone */
    private void changeFrameRatingVisibility(int window, String propName) {

        final boolean hasProperty = propName != null;

        if (hasProperty) {
            if (activeRendererWindowId == -1 && propName.contains("_MESA_DRV")) {
                activeRendererWindowId = window;
            }

            if (propName.contains("_MESA_DRV_ENGINE_NAME")
                    && (activeRendererWindowId == -1 || window == activeRendererWindowId)) {
                lastRendererName = xServer.getPropertyString(window, propName);
            }
            if (propName.contains("_MESA_DRV_GPU_NAME")
                    && (activeRendererWindowId == -1 || window == activeRendererWindowId)) {
                lastGpuName = xServer.getPropertyString(window, propName);
            }
        } else if (activeRendererWindowId != -1 && window == activeRendererWindowId) {

            activeRendererWindowId = -1;
            lastRendererName = null;
            lastGpuName = null;
        }

        if (classicHud == null && modernHud == null) return;

        if (hasProperty) {
            if (frameRatingWindowId == -1 && propName.contains("_MESA_DRV")) {
                frameRatingWindowId = window;
                if (xServerView != null) xServerView.setFpsWindowId(window);
                Log.d("XServerDisplayActivity", "Showing hud for Window " + xServer.getWindowName(window));
                if (classicHud != null) classicHud.update();
                syncClassicHudRenderer();
                syncModernHudRenderer();
            }

            if (propName.contains("_MESA_DRV_ENGINE_NAME") && window == frameRatingWindowId) {
                String rendererName = xServer.getPropertyString(window, propName);
                if (classicHud != null) runOnUiThread(() -> classicHud.setRenderer(rendererName));
                if (modernHud != null) runOnUiThread(() -> modernHud.setRenderer(rendererName));
            }
            if (propName.contains("_MESA_DRV_GPU_NAME") && window == frameRatingWindowId) {
                String gpuName = xServer.getPropertyString(window, propName);
                if (classicHud != null) runOnUiThread(() -> classicHud.setGpuName(gpuName));
                if (modernHud != null) runOnUiThread(() -> modernHud.setGpuName(gpuName));
            }
        } else if (frameRatingWindowId != -1 && window == frameRatingWindowId) {

            frameRatingWindowId = -1;
            if (xServerView != null) xServerView.setFpsWindowId(-1);
            Log.d("XServerDisplayActivity", "Hiding hud for Window " + xServer.getWindowName(window));
            if (classicHud != null) runOnUiThread(() -> {
                classicHud.setVisibility(View.GONE);
                classicHud.reset();
            });
            if (modernHud != null) runOnUiThread(() -> modernHud.onRendererGone());
        }
    }

}

