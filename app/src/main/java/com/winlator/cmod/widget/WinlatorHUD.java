package com.winlator.cmod.widget;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.winlator.cmod.core.CPUStatus;
import com.winlator.cmod.core.GPUInformation;
import com.winlator.cmod.core.KgslGpuLoad;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

public class WinlatorHUD extends View {
    public static final String PREFS = "winlator_hud";
    private static final String KEY_X = "hud_x";
    private static final String KEY_Y = "hud_y";
    private static final String KEY_VIS = "hud_vis";
    public static final String KEY_SHOW = "hud_show";
    private static final String KEY_SCALE = "hud_scale";
    private static final String KEY_ALPHA = "hud_alpha_int";
    public static final String KEY_OUTLINE = "hud_outline";
    public static final int DEFAULT_ALPHA_PERCENT = 50;
    private static final String KEY_VERT = "hud_vertical";
    private static final String KEY_ALIGN_RIGHT = "hud_align_right";
    public static final String KEY_DUAL_CELL = "hud_dual_cell_correction";

    public static final int SHOW_FPS = 1;
    public static final int SHOW_GPU_USAGE = 1 << 1;
    public static final int SHOW_CPU_USAGE = 1 << 2;
    public static final int SHOW_POWER = 1 << 3;
    public static final int SHOW_RENDERER = 1 << 5;
    public static final int SHOW_RAM = 1 << 6;
    public static final int SHOW_GPU_NAME = 1 << 7;
    public static final int SHOW_CPU_TEMP = 1 << 8;
    public static final int SHOW_BATTERY_TEMP = 1 << 9;
    public static final int SHOW_CHARGE_STATE = 1 << 10;
    public static final int SHOW_FRAME_GRAPH = 1 << 12;
    public static final int SHOW_AVG_MS = 1 << 13;
    private static final int SHOW_FPS_VALUES = SHOW_FPS | SHOW_AVG_MS;
    private static final String ZERO_AVG_MS = "0.0ms";

    public static final int SHOW_GPU = SHOW_GPU_USAGE;
    public static final int SHOW_CPU = SHOW_CPU_USAGE;
    public static final int SHOW_BATT = SHOW_POWER;

    private static final int SHOW_DEFAULT = SHOW_FPS | SHOW_GPU_USAGE | SHOW_CPU_USAGE
            | SHOW_POWER | SHOW_RENDERER | SHOW_RAM | SHOW_GPU_NAME | SHOW_CPU_TEMP
            | SHOW_BATTERY_TEMP | SHOW_CHARGE_STATE | SHOW_FRAME_GRAPH | SHOW_AVG_MS;

    private static final int C_BG = Color.argb(180, 0, 0, 0);
    private static final int C_BORDER = Color.argb(128, 0xA0, 0xA0, 0xA0);
    private static final int C_BORDER_PRESSED = Color.argb(240, 0xFF, 0xFF, 0xFF);
    private static final int C_WHITE = Color.WHITE;
    private static final int C_GPU_NAME = Color.rgb(0xA9, 0xD6, 0xFF);
    private static final int C_GPU_USAGE = Color.rgb(0xE0, 0x40, 0xFB);
    private static final int C_CPU = Color.rgb(0x00, 0xE5, 0xFF);
    private static final int C_BATT = Color.rgb(0xFF, 0x80, 0x00);
    private static final int C_CHG = Color.rgb(0x40, 0xC4, 0x40);
    private static final int C_TEMP = Color.rgb(0xEF, 0x53, 0x50);
    private static final int C_FPS = Color.rgb(0x76, 0xFF, 0x03);
    private static final int C_REND = Color.rgb(0xFF, 0xEA, 0x00);
    private static final int C_RAM = Color.rgb(0xB0, 0xFF, 0xB0);
    private static final int C_SEP = Color.rgb(0x60, 0x60, 0x60);
    private static final int C_GRAPH = Color.rgb(0x00, 0xFF, 0x00);
    private static final int C_GRAPH_BASELINE = Color.argb(128, 0x60, 0x60, 0x60);

    private static final int TEXT_FLAGS = Paint.ANTI_ALIAS_FLAG
            | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG;
    private static final long STATS_INTERVAL_MS = 1500L;
    private static final float DRAG_THRESH = 10f;
    private static final long FPS_SNAPSHOT_MIN_NS = 350_000_000L;
    private static final long GRAPH_HISTORY_NS = 15_600_000_000L;
    // Buffer one FPS snapshot plus a little slack for the UI timer.
    private static final long GRAPH_SCROLL_DELAY_NS = 450_000_000L;
    private static final int GRAPH_SAMPLES =
            (int) ((GRAPH_HISTORY_NS + GRAPH_SCROLL_DELAY_NS) / FPS_SNAPSHOT_MIN_NS) + 3;
    private static final long GRAPH_REDRAW_MS = 30L;
    private static final int GRAPH_MIN_FPS = 30;
    private static final int GRAPH_MAX_FPS = 120;
    private static final double GRAPH_LOG_SPAN = Math.log((double) GRAPH_MAX_FPS / GRAPH_MIN_FPS);
    private static final long GRAPH_GAP_NS = 1_000_000_000L;

    private static final String[] GPU_STATIC_PATHS = {
            "/sys/class/kgsl/kgsl-3d0/gpubusy",
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "/sys/class/kgsl/kgsl-3d0/devfreq/gpu_load",
            "/sys/class/misc/mali0/device/utilisation",
            "/sys/class/misc/mali0/device/utilization",
            "/sys/devices/platform/mali/utilization",
            "/sys/kernel/gpu/gpu_busy",
            "/sys/devices/platform/gpusysfs/gpu_busy",
            "/sys/class/misc/pvrsrvkm/device/utilisation",
            "/sys/class/pvr/utilisation",
            "/sys/class/pvr/gpu_utilisation",
            "/sys/class/drm/card0/device/gpu_busy_percent",
            "/sys/class/devfreq/gpu/load",
            "/sys/kernel/ged/hal/gpu_utilization",
            "/sys/module/ged/parameters/gpu_loading",
            "/proc/mtk_mali/utilization"
    };

    private static final String[] GPU_USAGE_FILES = {
            "gpu_busy_percentage", "gpu_busy_percent", "gpu_load", "utilisation",
            "utilization", "load", "gpu_busy"
    };
    // (Mali's "gpuinfo" used to be read here as a busy-time counter; it is a static description
    // like "Mali-G710 10 cores r0p0 0xA862", so it produced either nothing or a garbage percent.)

    private static final String[] GPU_NODE_TOKENS = {
            "gpu", "mali", "g3d", "kgsl", "panfrost", "pvr", "powervr", "xclipse", "sgpu"
    };

    private static final String[] CURRENT_CHANNELS = {
            "/sys/class/power_supply/battery/current_now",
            "/sys/class/power_supply/bms/current_now",
            "/sys/class/power_supply/main/current_now"
    };

    private static final String[] VOLTAGE_CHANNELS = {
            "/sys/class/power_supply/battery/voltage_now",
            "/sys/class/power_supply/bms/voltage_now",
            "/sys/class/power_supply/main/voltage_now"
    };

    private static final String[] POWER_CHANNELS = {
            "/sys/class/power_supply/battery/power_now",
            "/sys/class/power_supply/bms/power_now",
            "/sys/class/power_supply/main/power_now"
    };

    private float TS, TSR, PAD, CORNER;
    private float horizontalGraphWidth, verticalGraphWidth, verticalGraphEndPadding;
    private float wHorizontalPercent, wHorizontalTemp, wHorizontalPower;
    private float wHorizontalFps, wHorizontalAvg;
    private float textBaselineOffset, rendererBaselineOffset, separatorBaselineOffset, separatorTextOffset;

    private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBorderPressed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pVal = new Paint(TEXT_FLAGS);
    private final Paint pGpuName = new Paint(TEXT_FLAGS);
    private final Paint pGpuUsage = new Paint(TEXT_FLAGS);
    private final Paint pCpu = new Paint(TEXT_FLAGS);
    private final Paint pBat = new Paint(TEXT_FLAGS);
    private final Paint pTmp = new Paint(TEXT_FLAGS);
    private final Paint pFps = new Paint(TEXT_FLAGS);
    private final Paint pRend = new Paint(TEXT_FLAGS);
    private final Paint pRam = new Paint(TEXT_FLAGS);
    private final Paint pSep = new Paint(TEXT_FLAGS);
    private final Paint pChg = new Paint(TEXT_FLAGS);
    private final Paint pGraph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGraphBaseline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] graphSamples = new int[GRAPH_SAMPLES];
    private final long[] graphSampleTimesNs = new long[GRAPH_SAMPLES];
    private final Path graphPath = new Path();
    private int graphIndex, graphCount;
    private long graphTimeOffsetNs;
    private float graphPathWidth;

    private final RectF bgRect = new RectF();
    private final HorizontalRow horizontalRow = new HorizontalRow();

    private float wLabelGpu, wLabelCpu, wLabelRam, wLabelPwr, wLabelTmp, wLabelFps, wSep;
    private float wVal100pct, wValCpuTemp, wValFps, wValWatt, wValTemp, wChg, wChgStandalone;
    private float wValAvgMs, wDynAvg;
    private float pairGap;

    private volatile String strGpu = "N/A", strCpuUsage = "N/A", strCpuTemp = "";
    private volatile String strRam = "N/A", strPwr = "N/A", strTmp = "", strFps = "0";
    private String strAvg = ZERO_AVG_MS;
    private volatile String strRend = "Vulkan", gpuNameLabel = "";
    private String detectedGpuName = "";
    private boolean nativeGpuNameReported;

    private volatile float wDynGpu, wDynCpuUsage, wDynCpuTemp, wDynRam, wDynPwr;
    private volatile float wDynTmp, wDynFps, wDynRend, wDynGpuName;

    private volatile int showMask = SHOW_DEFAULT;
    private float hudAlpha = DEFAULT_ALPHA_PERCENT / 100f;
    private boolean showOutline = true;
    private volatile boolean userEnabled = false;
    private volatile boolean rendererActive = false;
    private boolean vertical = false;

    private final SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (sharedPreferences, key) -> {
                if (KEY_OUTLINE.equals(key)) {
                    showOutline = sharedPreferences.getBoolean(KEY_OUTLINE, true);
                    invalidate();
                    return;
                }
                if (!KEY_SHOW.equals(key)) return;
                final int newMask = sharedPreferences.getInt(KEY_SHOW, SHOW_DEFAULT);
                uiHandler.post(() -> {
                    if (showMask == newMask) return;
                    showMask = newMask;
                    refreshAverageText();
                    requestRelayout();
                });
            };

    private final AtomicInteger frameCount = new AtomicInteger();
    private final FrameTimeHistory frameTimes = new FrameTimeHistory();
    private long lastFpsNs = 0;
    private float snapFps = 0;
    private boolean nativeFrameMeter;
    private long nativeFrames, nativeElapsedMs;

    private int snapGpu = -1, snapCpu = -1, snapCpuTemp = -1;
    // Battery power magnitude in mW; PWR_NA when unavailable.
    private static final int PWR_NA = Integer.MIN_VALUE;
    // |PWR| below this (mW) is shown without a sign: it rounds to 0.0W.
    private static final int PWR_SIGN_MIN_MW = 50;
    private int snapMw = PWR_NA;
    // Sign shown with PWR: 1 = "+", -1 = "−", 0 = none (direction unknown).
    private int snapPwrSign = 0;
    private int snapTmp = -1, snapPct = -1, snapRam = -1;
    private volatile boolean snapCharging = false;

    private volatile String rendererLabel = "Vulkan";
    private boolean isNative = false;
    private boolean mesaRendererActive = false;

    private float touchX, touchY, startX, startY;
    private boolean dragging = false;
    private float requestedScale = 1f;

    // Horizontal content fills the view. Vertical content can be narrower than its reserved
    // width, so it hugs the edge on its side of the screen.
    private boolean alignRight = false;
    private long touchDownMs = 0;
    private boolean redrawScheduled = false;

    private HandlerThread statsThread = null;
    private Handler statsHandler = null;
    private final Runnable statsRunnable = this::doStats;

    private final BatteryManager batteryManager;
    private final IntentFilter batteryIntentFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);

    private String[] gpuPaths = new String[0];
    // Read failures are never latched: the old code gave up for good after 3 failed reads and left
    // the last value frozen.
    private int gpuConsecutiveFailures;
    private int battConsecutiveFailures;
    // After this many failed reads in a row the metric shows N/A (and keeps being retried).
    private static final int FAILURES_BEFORE_NA = 3;

    // Set on the stats thread when a value string changed; widths are then measured on the UI
    // thread (Paint isn't thread-safe, and the UI thread draws with the same Paints).
    private volatile boolean statsDirty = false;
    private boolean layoutCharging = false;

    private final Runnable applyStatsRunnable = this::applyStatsOnUi;
    private final View.OnLayoutChangeListener parentLayoutListener =
            (v, l, t, r, b, ol, ot, orr, ob) -> clampToParent(false);

    private final Runnable redrawRunnable = () -> {
        redrawScheduled = false;
        try {
            snapshot();
            invalidate();
        } catch (Exception ignored) {}
        if (getVisibility() == VISIBLE) scheduleRedraw();
    };

    private final Runnable graphRedrawRunnable = () -> {
        if ((showMask & SHOW_FRAME_GRAPH) != 0 && isShown() && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    };

    public WinlatorHUD(Context context) {
        this(context, null);
    }

    public WinlatorHUD(Context context, AttributeSet attrs) {
        super(context, attrs);
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        float density = context.getResources().getDisplayMetrics().density;
        TS = 12f * density;
        horizontalGraphWidth = 72f * density;
        verticalGraphWidth = 84f * density;
        verticalGraphEndPadding = 18f * density;
        TSR = 11f * density;
        PAD = 6f * density;
        CORNER = 5f * density;

        // Scale from the top-left corner, so the saved x/y is where the HUD's corner really is
        // (scaling around the centre pushed a scaled-up HUD past the screen edge).
        setPivotX(0f);
        setPivotY(0f);

        initPaints(density);
        detectGpuPathsOnce();
        detectGpuNameOnce();
        loadPrefs();
        refreshBackendRenderer(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    private void initPaints(float density) {
        Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        pBg.setStyle(Paint.Style.FILL);
        pBg.setColor(C_BG);
        pBorder.setStyle(Paint.Style.STROKE);
        pBorder.setStrokeWidth(density);
        pBorder.setColor(C_BORDER);
        pBorderPressed.setStyle(Paint.Style.STROKE);
        pBorderPressed.setStrokeWidth(1.5f * density);
        pBorderPressed.setColor(C_BORDER_PRESSED);

        pVal.setTextSize(TS); pVal.setTypeface(mono); pVal.setColor(C_WHITE);
        pGpuName.setTextSize(TS); pGpuName.setTypeface(mono); pGpuName.setColor(C_GPU_NAME);
        pGpuUsage.setTextSize(TS); pGpuUsage.setTypeface(mono); pGpuUsage.setColor(C_GPU_USAGE);
        pCpu.setTextSize(TS); pCpu.setTypeface(mono); pCpu.setColor(C_CPU);
        pBat.setTextSize(TS); pBat.setTypeface(mono); pBat.setColor(C_BATT);
        pTmp.setTextSize(TS); pTmp.setTypeface(mono); pTmp.setColor(C_TEMP);
        pGraph.setColor(C_GRAPH);
        pGraph.setStyle(Paint.Style.STROKE);
        pGraph.setStrokeWidth(1.5f * density);
        pGraph.setStrokeCap(Paint.Cap.ROUND);
        pGraphBaseline.setColor(C_GRAPH_BASELINE);
        pGraphBaseline.setStrokeWidth(density);
        pFps.setTextSize(TS); pFps.setTypeface(mono); pFps.setColor(C_FPS);
        pRend.setTextSize(TSR); pRend.setTypeface(mono); pRend.setColor(C_REND);
        pRam.setTextSize(TS); pRam.setTypeface(mono); pRam.setColor(C_RAM);
        pSep.setTextSize(TS); pSep.setTypeface(mono); pSep.setColor(C_SEP);
        pChg.setTextSize(TS); pChg.setTypeface(mono); pChg.setColor(C_CHG);

        // Use a fixed glyph height so changing values keep the same baseline.
        Rect bounds = new Rect();
        pVal.getTextBounds("0", 0, 1, bounds);
        textBaselineOffset = -bounds.exactCenterY();
        pRend.getTextBounds("0", 0, 1, bounds);
        rendererBaselineOffset = -bounds.exactCenterY();
        pSep.getTextBounds("|", 0, 1, bounds);
        separatorBaselineOffset = -bounds.exactCenterY();
        separatorTextOffset = PAD - bounds.left;
        wSep = PAD * 2 + bounds.width();

        wLabelGpu = pGpuUsage.measureText("GPU ");
        wLabelCpu = pCpu.measureText("CPU ");
        wLabelRam = pRam.measureText("RAM ");
        wLabelPwr = pBat.measureText("PWR ");
        wLabelTmp = pTmp.measureText("BAT ");
        wLabelFps = pFps.measureText("FPS ");
        pairGap = pVal.measureText(" ") + 2f * density;

        wVal100pct = pVal.measureText("100%");
        wValCpuTemp = pVal.measureText("150°C");
        wValFps = pVal.measureText("9999") + 2f * density;
        wValAvgMs = pVal.measureText("999.9ms");
        wHorizontalPercent = pVal.measureText("99%");
        wHorizontalTemp = pVal.measureText("99°C");
        wHorizontalPower = Math.max(pVal.measureText("+9.9W"), pVal.measureText("\u22129.9W"));
        wHorizontalFps = pVal.measureText("99");
        wHorizontalAvg = pVal.measureText("99.9ms");
        wValWatt = Math.max(pVal.measureText("+99.9W"), pVal.measureText("\u221299.9W"));
        wValTemp = pVal.measureText("150°C");
        wChg = pChg.measureText(" CHG");
        wChgStandalone = pChg.measureText("CHG");

        wDynGpu = pVal.measureText(strGpu);
        wDynCpuUsage = pVal.measureText(strCpuUsage);
        wDynCpuTemp = pVal.measureText(strCpuTemp);
        wDynRam = pVal.measureText(strRam);
        wDynPwr = pVal.measureText(strPwr);
        wDynTmp = pVal.measureText(strTmp);
        wDynFps = pVal.measureText(strFps);
        wDynAvg = pVal.measureText(strAvg);
        wDynRend = pRend.measureText(strRend);
        wDynGpuName = 0f;
    }

    private void detectGpuNameOnce() {
        try {
            String name = sanitizeGpuName(GPUInformation.getRenderer(null, getContext()));
            if (isUsefulGpuName(name)) {
                detectedGpuName = name;
                if (!nativeGpuNameReported) {
                    gpuNameLabel = name;
                    wDynGpuName = pGpuName.measureText(gpuNameLabel);
                }
            }
        } catch (Throwable ignored) {}
    }

    private String sanitizeGpuName(String name) {
        if (name == null) return "";
        return name.trim().replaceFirst("(?i)^wrapper\\s*[:\\-]?\\s*", "").trim();
    }

    private boolean isUsefulGpuName(String name) {
        if (name == null) return false;
        String value = name.trim();
        if (value.isEmpty()) return false;
        String lower = value.toLowerCase(Locale.US);
        return !"unknown".equals(lower) && !"device".equals(lower) && !"n/a".equals(lower);
    }

    private String resolveBackendRenderer() {
        return "Vulkan";
    }

    private void refreshBackendRenderer(boolean relayout) {
        if (mesaRendererActive) return;
        rendererLabel = resolveBackendRenderer();
        strRend = rendererLabel;
        wDynRend = pRend.measureText(strRend);
        if (relayout) requestRelayout();
    }

    private void detectGpuPathsOnce() {
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (String path : GPU_STATIC_PATHS) {
            try {
                if (new File(path).canRead()) found.add(path);
            } catch (Exception ignored) {}
        }

        scanGpuNodesOnce(new File("/sys/class/devfreq"), found);
        scanGpuNodesOnce(new File("/sys/devices/virtual/devfreq"), found);
        scanPlatformGpuNodesOnce(new File("/sys/devices/platform"), found);

        gpuPaths = found.toArray(new String[0]);
    }

    private void scanGpuNodesOnce(File root, LinkedHashSet<String> found) {
        try {
            if (!root.isDirectory()) return;
            File[] nodes = root.listFiles(File::isDirectory);
            if (nodes == null) return;
            for (File node : nodes) {
                if (!looksLikeGpuNode(node.getPath())) continue;
                addGpuUsageFiles(node, found);
            }
        } catch (Exception ignored) {}
    }

    private void scanPlatformGpuNodesOnce(File root, LinkedHashSet<String> found) {
        try {
            if (!root.isDirectory()) return;
            File[] nodes = root.listFiles(File::isDirectory);
            if (nodes == null) return;
            for (File node : nodes) {
                if (!looksLikeGpuNode(node.getName())) continue;
                addGpuUsageFiles(node, found);
            }
        } catch (Exception ignored) {}
    }

    private void addGpuUsageFiles(File node, LinkedHashSet<String> found) {
        for (String fileName : GPU_USAGE_FILES) {
            File candidate = new File(node, fileName);
            if (candidate.canRead()) found.add(candidate.getPath());
        }
    }

    private boolean looksLikeGpuNode(String path) {
        String lower = path.toLowerCase(Locale.US);
        for (String token : GPU_NODE_TOKENS) {
            if (lower.contains(token)) return true;
        }
        return false;
    }

    public void onFrame(long timeNs) {
        if (!rendererActive && !userEnabled) return;
        frameTimes.add(timeNs);
        frameCount.incrementAndGet();
    }

    void resetNativeFrameCounter() {
        nativeFrameMeter = true;
        resetFrameStats();
    }

    void restartNativeFrameSample() {
        nativeFrames = nativeElapsedMs = 0;
    }

    void onNativeFrames(long count, long intervalMs) {
        if (!userEnabled || intervalMs <= 0) return;
        nativeFrames += count;
        nativeElapsedMs += intervalMs;
    }

    public void update() {
        onFrame(System.nanoTime());
    }

    private void doStats() {
        try {
            readStats();
        } catch (Exception ignored) {}

        // Reschedule only on the looper this run belongs to: after a stop/start the field may
        // already point at a new thread, and posting there would start a second cadence.
        Handler handler = statsHandler;
        if (userEnabled && handler != null && handler.getLooper() == Looper.myLooper()) {
            handler.postDelayed(statsRunnable, STATS_INTERVAL_MS);
        }
        uiHandler.post(applyStatsRunnable);
    }

    // Refresh text measurements on the UI thread. Horizontal width follows changes in
    // which readings are visible, including the charge indicator.
    private void applyStatsOnUi() {
        boolean statsChanged = statsDirty;
        if (statsChanged) {
            statsDirty = false;
            wDynGpu = pVal.measureText(strGpu);
            wDynCpuUsage = pVal.measureText(strCpuUsage);
            wDynCpuTemp = pVal.measureText(strCpuTemp);
            wDynRam = pVal.measureText(strRam);
            wDynPwr = pVal.measureText(strPwr);
            wDynTmp = pVal.measureText(strTmp);
        }
        boolean charging = snapCharging;
        boolean chargingChanged = charging != layoutCharging;
        layoutCharging = charging;
        if (vertical ? chargingChanged && (showMask & SHOW_CHARGE_STATE) != 0
                : (statsChanged || chargingChanged) && getWidth() != measureHorizontalWidth()) {
            requestRelayout();
        } else {
            invalidate();
        }
        if (vertical) clampToParent(false);
    }

    private void readStats() {
        int mask = showMask;
        if ((mask & SHOW_GPU_USAGE) != 0) readGpu();
        else KgslGpuLoad.stop();
        if ((mask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) readCpu();
        if ((mask & SHOW_RAM) != 0) readRam();
        if ((mask & (SHOW_POWER | SHOW_BATTERY_TEMP | SHOW_CHARGE_STATE)) != 0) readBattery();
    }

    private void readGpu() {
        int value = -1;
        for (String path : gpuPaths) {
            value = readGpuSample(path);
            if (value >= 0) break;
        }

        // No sysfs node gave a value (none readable for an app, or the read fails): on Adreno the
        // load is taken from the kgsl memstore instead. It is not sampled while sysfs works.
        if (value >= 0) KgslGpuLoad.stop();
        else value = KgslGpuLoad.busyPercent();

        if (value >= 0) {
            gpuConsecutiveFailures = 0;
            if (value != snapGpu) {
                snapGpu = value;
                strGpu = value + "%";
                statsDirty = true;
            }
            return;
        }

        // Keep retrying every cycle; after a few misses show N/A rather than a stale number.
        if (++gpuConsecutiveFailures >= FAILURES_BEFORE_NA && snapGpu != -1) {
            snapGpu = -1;
            strGpu = "N/A";
            statsDirty = true;
        }
    }

    private int readGpuSample(String path) {
        try {
            if (path.endsWith("/gpubusy")) {
                String line = readFirstLine(path);
                if (line == null) return -1;
                String[] parts = line.trim().split("\\s+");
                if (parts.length < 2) return -1;
                long busy = Long.parseLong(parts[0]);
                long total = Long.parseLong(parts[1]);
                // "0 0" = the GPU was idle / power-collapsed for the whole window: that's 0%,
                // not a failed read (treating it as a failure is what froze the GPU value).
                if (total <= 0L) return 0;
                return clampPercent((int) ((busy * 100L) / total));
            }

            if (path.endsWith("/proc/mtk_mali/utilization")) {
                try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        int idx = line.indexOf("ACTIVE=");
                        if (idx < 0) continue;
                        int start = idx + 7;
                        int end = line.indexOf(' ', start);
                        String token = end > start
                                ? line.substring(start, end) : line.substring(start);
                        token = token.replaceAll("[^0-9]", "");
                        if (!token.isEmpty()) {
                            return clampPercent(Integer.parseInt(token));
                        }
                    }
                }
                return -1;
            }

            return readPercent(path);
        } catch (Exception ignored) {
            return -1;
        }
    }

    private int readPercent(String path) {
        String line = readFirstLine(path);
        if (line == null) return -1;
        for (String token : line.trim().split("\\s+")) {
            // devfreq "load" is "<busy%>@<freq>" (e.g. "45@585000000Hz"): only the part
            // before '@' is the load. Gluing all digits together overflowed parseInt.
            int at = token.indexOf('@');
            if (at >= 0) token = token.substring(0, at);
            String digits = token.replaceAll("[^0-9]", "");
            if (!digits.isEmpty()) {
                try {
                    return clampPercent(Integer.parseInt(digits));
                } catch (Exception ignored) {
                    return -1;
                }
            }
        }
        return -1;
    }

    private String readFirstLine(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            return reader.readLine();
        } catch (Exception ignored) {
            return null;
        }
    }

    private int clampPercent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private void readCpu() {
        int usage = CPUStatus.getCpuUsagePercent();
        int temp = CPUStatus.getCpuTempC();
        if (usage == snapCpu && temp == snapCpuTemp) return;

        snapCpu = usage;
        snapCpuTemp = temp;
        strCpuUsage = usage >= 0 ? usage + "%" : "N/A";
        strCpuTemp = temp > 0 ? temp + "°C" : "N/A";
        statsDirty = true;
    }

    private void readRam() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/meminfo"))) {
            long total = -1;
            long avail = -1;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("MemTotal:")) {
                    total = parseMeminfoKb(line);
                } else if (line.startsWith("MemAvailable:")) {
                    avail = parseMeminfoKb(line);
                    break;
                }
            }

            int value = (total > 0 && avail >= 0)
                    ? (int) (100L * (total - avail) / total) : -1;
            if (value != snapRam) {
                snapRam = value;
                strRam = value >= 0 ? value + "%" : "N/A";
                statsDirty = true;
            }
        } catch (Exception e) {
            if (snapRam != -1) {
                snapRam = -1;
                strRam = "N/A";
                statsDirty = true;
            }
        }
    }

    private long parseMeminfoKb(String line) {
        try {
            return Long.parseLong(line.trim().split("\\s+")[1]);
        } catch (Exception e) {
            return -1;
        }
    }

    private void readBattery() {
        try {
            // Fresh sticky intent on every read (registerReceiver(null, ...) is one cheap binder
            // call, no receiver is registered), so plug state, status and the PWR sign derived
            // from them always describe the same moment.
            Intent batt = getContext().registerReceiver(null, batteryIntentFilter);
            if (batt == null) return;

            int rawTemp = batt.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            int tempC = rawTemp > 0 ? Math.round(rawTemp / 10f) : -1;
            if (tempC != snapTmp) {
                snapTmp = tempC;
                strTmp = tempC > 0 ? tempC + "°C" : "N/A";
                statsDirty = true;
            }

            snapPct = batt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int status = batt.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = batt.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            // CHG = on external power. Status alone missed plugged-in states that report
            // NOT_CHARGING / DISCHARGING: charge limit (80-85 %), battery protection, thermal
            // pause and bypass ("power the device, not the battery") gaming modes.
            boolean charging = plugged != 0
                    || status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;

            int voltageMv = batt.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            if (voltageMv <= 0) {
                long voltageUv = readFirstSysFsLong(VOLTAGE_CHANNELS);
                if (voltageUv != 0L) {
                    voltageMv = (int) (Math.abs(voltageUv) / 1000L);
                }
            }

            // Direction comes only from the state reported in this same sticky intent, never
            // from the sign of CURRENT_NOW / current_now: that sign differs between devices, and
            // some kernels report the magnitude only. It used to be learned and stored in prefs,
            // and a wrongly learned value (plug-in race, unsigned kernel, old builds) showed
            // "-" on the charger in every later session.
            //  - status CHARGING                     -> "+" (matches the CHG label);
            //  - on battery                          -> "-" (nothing else can feed the battery);
            //  - external power, DISCHARGING         -> "-" (charger can't cover the load);
            //  - external power, FULL / NOT_CHARGING -> no sign (bypass / charge limit, ~0 W).
            boolean onExternalPower = plugged != 0;
            boolean statusCharging = status == BatteryManager.BATTERY_STATUS_CHARGING;
            boolean statusDischarging = status == BatteryManager.BATTERY_STATUS_DISCHARGING;
            int sign;
            if (statusCharging) sign = 1;
            else if (!onExternalPower) sign = -1;
            else if (statusDischarging) sign = -1;
            else sign = 0;

            float amps = getBatteryCurrentAmps(onExternalPower,
                    !onExternalPower && statusDischarging, statusCharging);
            float watts = (!Float.isNaN(amps) && voltageMv > 0)
                    ? (voltageMv / 1000f) * amps : Float.NaN;

            // Only when the current is unavailable. A real 0 A net current on external power
            // (bypass / charge limit) is a valid reading and must stay 0.0W.
            if (Float.isNaN(watts)) {
                long powerUw = readFirstSysFsLong(POWER_CHANNELS);
                if (powerUw != 0L) watts = Math.abs(powerUw) / 1_000_000f;
            }

            if (!Float.isNaN(watts) && prefs.getBoolean(KEY_DUAL_CELL, false)) {
                watts *= 2f;
            }

            // Magnitude in mW; the direction is kept separately in "sign".
            int mw = Float.isNaN(watts) ? PWR_NA : Math.round(watts * 1000f);
            // Below 50 mW the value prints as 0.0W, so a sign there is noise ("+0.0W"/"−0.0W").
            if (mw != PWR_NA && Math.abs(mw) < PWR_SIGN_MIN_MW) sign = 0;
            boolean chargingChanged = charging != snapCharging;
            snapCharging = charging;

            if (mw != snapMw || sign != snapPwrSign || chargingChanged) {
                snapMw = mw;
                snapPwrSign = sign;
                if (mw == PWR_NA) {
                    strPwr = "N/A";
                } else {
                    String prefix = sign > 0 ? "+" : sign < 0 ? "\u2212" : "";
                    strPwr = prefix + String.format(Locale.US, "%.1fW", Math.abs(mw) / 1000f);
                }
                statsDirty = true;
            }
            battConsecutiveFailures = 0;
        } catch (Exception e) {
            // Used to disable battery reading for good (PWR/BAT frozen). Now: retry every
            // cycle, and show N/A after a few misses in a row.
            if (++battConsecutiveFailures >= FAILURES_BEFORE_NA && (snapMw != PWR_NA || snapTmp != -1)) {
                snapMw = PWR_NA;
                snapPwrSign = 0;
                snapTmp = -1;
                strPwr = "N/A";
                strTmp = "N/A";
                statsDirty = true;
            }
        }
    }

    // ---------- Current unit ----------
    // CURRENT_NOW is documented in microamps, but some devices (many Samsung, some Huawei)
    // report milliamps. A magnitude >= 20000 can only be uA (20 A is not a phone current).
    // A smaller one is ambiguous, and the old guess ("mA until a >= 20000 reading is seen",
    // kept in a static field per process) read the near-zero net current of bypass / charge
    // limit / FULL as amps: a few mA showed as +20..50 W on the charger, possibly for the whole
    // session. Now the unit is learned per source and stored in prefs (device calibration, like
    // the screen layout), so it is decided once per install:
    //  - any reading >= 20000                      -> uA (certain);
    //  - certain discharge with 50..19999 (raw)    -> mA (in uA that would be < 20 mA while the
    //    screen is on and a game runs, which is impossible), after SIGN_CONFIRM_SAMPLES samples.
    // Until it is learned, an ambiguous reading is interpreted by state:
    //  - external power, status CHARGING           -> mA (real charging is well above 20 mA);
    //  - external power, FULL / NOT_CHARGING / ...  -> uA (bypass, limit: net current ~0);
    //  - on battery                                -> mA (a uA discharge can't be that small).
    private static final String KEY_UNIT_BM = "hud_current_unit_bm";
    private static final String KEY_UNIT_SYSFS = "hud_current_unit_sysfs";
    private static final int UNIT_UNKNOWN = 0;
    private static final int UNIT_MICRO = 1;
    private static final int UNIT_MILLI = 2;
    private static final long UNIT_CERTAIN_UA = 20000L;
    private static final long UNIT_LEARN_MIN_RAW = 50L;
    private String unitLearnKey = null;
    private int unitLearnCount = 0;

    /** Converts a raw CURRENT_NOW magnitude to amps, learning the source's unit on the way. */
    private float currentMagnitudeToAmps(long magnitude, String unitKey, boolean onExternalPower,
                                         boolean confirmedDischarging, boolean statusCharging) {
        int unit = prefs.getInt(unitKey, UNIT_UNKNOWN);

        if (magnitude >= UNIT_CERTAIN_UA) {
            unitLearnCount = 0;
            if (unit != UNIT_MICRO) prefs.edit().putInt(unitKey, UNIT_MICRO).apply();
            return magnitude / 1_000_000f;
        }

        if (unit == UNIT_UNKNOWN && confirmedDischarging && magnitude >= UNIT_LEARN_MIN_RAW) {
            if (unitKey.equals(unitLearnKey)) {
                unitLearnCount++;
            } else {
                unitLearnKey = unitKey;
                unitLearnCount = 1;
            }
            if (unitLearnCount >= SIGN_CONFIRM_SAMPLES) {
                unit = UNIT_MILLI;
                prefs.edit().putInt(unitKey, UNIT_MILLI).apply();
                unitLearnCount = 0;
            }
        } else {
            unitLearnCount = 0; // confirmations must be consecutive
        }

        boolean milli;
        if (unit == UNIT_MICRO) milli = false;
        else if (unit == UNIT_MILLI) milli = true;
        else if (onExternalPower) milli = statusCharging;
        else milli = true;
        return milli ? magnitude / 1000f : magnitude / 1_000_000f;
    }

    // ---------- Current magnitude ----------
    // Consecutive confirming samples (stats thread only) needed to store a learned unit.
    private static final int SIGN_CONFIRM_SAMPLES = 2;

    /**
     * Magnitude of the battery current in A; NaN if unavailable. The direction is not taken
     * from here (see readBattery). On external power a net current of 0 is a real reading (the
     * charger covers the whole load: bypass charging / charge limit) and returns 0.
     */
    private float getBatteryCurrentAmps(boolean onExternalPower, boolean confirmedDischarging,
                                        boolean statusCharging) {
        long raw = Long.MIN_VALUE;
        String unitKey = KEY_UNIT_BM;
        if (batteryManager != null) {
            raw = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        }
        if (raw == Long.MIN_VALUE || (raw == 0L && !onExternalPower)) {
            long sysfs = readFirstSysFsLong(CURRENT_CHANNELS);
            if (sysfs != 0L) {
                raw = sysfs;
                unitKey = KEY_UNIT_SYSFS;
            }
        }
        if (raw == Long.MIN_VALUE) return Float.NaN;
        if (raw == 0L) return onExternalPower ? 0f : Float.NaN;

        return currentMagnitudeToAmps(Math.abs(raw), unitKey, onExternalPower,
                confirmedDischarging, statusCharging);
    }

    private long readFirstSysFsLong(String[] paths) {
        for (String path : paths) {
            long value = readSysFsLong(path);
            if (value != 0L && value != Long.MIN_VALUE) return value;
        }
        return 0L;
    }

    private long readSysFsLong(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            return line != null ? Long.parseLong(line.trim()) : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    private void snapshot() {
        long now = System.nanoTime();
        if (lastFpsNs == 0) lastFpsNs = now;
        long dt = now - lastFpsNs;
        if (dt < FPS_SNAPSHOT_MIN_NS) return;

        long frames;
        if (nativeFrameMeter) {
            if (nativeElapsedMs < FPS_SNAPSHOT_MIN_NS / 1_000_000L) return;
            frames = nativeFrames;
            snapFps = frames * 1000f / nativeElapsedMs;
            nativeFrames = nativeElapsedMs = 0;
        } else {
            frames = frameCount.getAndSet(0);
            snapFps = frames * 1_000_000_000f / dt;
        }
        lastFpsNs = now;

        int fps = Math.round(snapFps);
        updateFpsText(fps);
        // Start each graph only after measuring frames from the rated game window.
        if (graphCount > 0 || frames > 0) {
            recordGraphFps(fps, now);
        }
        refreshAverageText();
    }

    private void updateFpsText(int fps) {
        String value = Integer.toString(fps);
        if (!value.equals(strFps)) {
            float previousWidth = Math.max(wValFps, wDynFps);
            strFps = value;
            wDynFps = pVal.measureText(strFps);
            if (vertical && (showMask & SHOW_FPS) != 0
                    && Math.max(wValFps, wDynFps) != previousWidth) {
                requestRelayout();
            }
        }
    }

    private void refreshAverageText() {
        if ((showMask & SHOW_AVG_MS) != 0) {
            double averageMs = 0;
            if (rendererActive && snapFps > 0f)
                averageMs = nativeFrameMeter ? 1000.0 / snapFps : frameTimes.averageFrameTimeMs(System.nanoTime());
            updateAverageText(averageMs);
        }
    }

    private void updateAverageText(double ms) {
        String value = ms > 0 ? String.format(Locale.US, "%.1fms", ms) : ZERO_AVG_MS;
        if (!value.equals(strAvg)) {
            float previousWidth = Math.max(wValAvgMs, wDynAvg);
            strAvg = value;
            wDynAvg = pVal.measureText(strAvg);
            if (vertical && (showMask & SHOW_AVG_MS) != 0
                    && Math.max(wValAvgMs, wDynAvg) != previousWidth) {
                requestRelayout();
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != VISIBLE) return;

        try {
            int save = canvas.save();
            canvas.translate(visibleOffset(), 0f);
            if (vertical) drawVertical(canvas);
            else drawHorizontal(canvas);
            canvas.restoreToCount(save);
        } catch (Exception ignored) {}
    }

    private void drawPanel(Canvas canvas, float width, float height) {
        bgRect.set(0f, 0f, width, height);
        canvas.drawRoundRect(bgRect, CORNER, CORNER, pBg);
        if (!showOutline) return;

        Paint border = isPressed() ? pBorderPressed : pBorder;
        float inset = border.getStrokeWidth() * 0.5f;
        bgRect.inset(inset, inset);
        float radius = CORNER - inset;
        canvas.drawRoundRect(bgRect, radius, radius, border);
    }

    private void drawHorizontal(Canvas canvas) {
        float rowH = TS + PAD * 2;
        drawPanel(canvas, getWidth(), rowH);
        collectHorizontalRow().draw(canvas, getWidth(), rowH * 0.5f);
    }

    private HorizontalRow collectHorizontalRow() {
        HorizontalRow row = horizontalRow;
        row.reset();

        if ((showMask & SHOW_RENDERER) != 0) {
            row.startGroup();
            row.addText(strRend, pRend, wDynRend);
        }
        if ((showMask & SHOW_GPU_NAME) != 0 && !gpuNameLabel.isEmpty()) {
            row.startGroup();
            row.addText(gpuNameLabel, pGpuName, wDynGpuName);
        }
        if ((showMask & SHOW_GPU_USAGE) != 0) {
            row.startGroup();
            row.addText("GPU ", pGpuUsage, wLabelGpu);
            row.addText(strGpu, pVal, wHorizontalPercent);
        }
        if ((showMask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) {
            row.startGroup();
            row.addText("CPU ", pCpu, wLabelCpu);
            if ((showMask & SHOW_CPU_USAGE) != 0) {
                row.addText(strCpuUsage, pVal, wHorizontalPercent);
            }
            if ((showMask & SHOW_CPU_TEMP) != 0) {
                String temp = strCpuTemp;
                if ((showMask & SHOW_CPU_USAGE) != 0 && !temp.isEmpty()) row.addGap(pairGap);
                row.addText(temp, pVal, wHorizontalTemp);
            }
        }
        if ((showMask & SHOW_RAM) != 0) {
            row.startGroup();
            row.addText("RAM ", pRam, wLabelRam);
            row.addText(strRam, pVal, wHorizontalPercent);
        }
        boolean showCharge = (showMask & SHOW_CHARGE_STATE) != 0 && layoutCharging;
        if ((showMask & SHOW_POWER) != 0) {
            row.startGroup();
            row.addText("PWR ", pBat, wLabelPwr);
            row.addText(strPwr, pVal, wHorizontalPower);
            if (showCharge) row.addText(" CHG", pChg, wChg);
        } else if (showCharge) {
            row.startGroup();
            row.addText("CHG", pChg, wChgStandalone);
        }
        if ((showMask & SHOW_BATTERY_TEMP) != 0) {
            row.startGroup();
            row.addText("BAT ", pTmp, wLabelTmp);
            row.addText(strTmp, pVal, wHorizontalTemp);
        }

        boolean showFps = (showMask & SHOW_FPS) != 0;
        boolean showAvg = (showMask & SHOW_AVG_MS) != 0;
        if (showFps || showAvg) {
            row.startGroup();
            if (showFps) {
                row.addText("FPS ", pFps, wLabelFps);
                row.addText(strFps, pVal, wHorizontalFps);
            }
            if (showAvg) {
                if (showFps) row.addGap(pairGap);
                row.addText(strAvg, pVal, wHorizontalAvg);
            }
        }
        if ((showMask & SHOW_FRAME_GRAPH) != 0) {
            row.startGroup();
            row.hasGraph = true;
        }
        return row;
    }

    private int measureHorizontalWidth() {
        return (int) Math.ceil(collectHorizontalRow().preferredWidth());
    }

    private static final class HorizontalText {
        final String text;
        final Paint paint;
        final float offset;
        final int separators;

        HorizontalText(String text, Paint paint, float offset, int separators) {
            this.text = text;
            this.paint = paint;
            this.offset = offset;
            this.separators = separators;
        }
    }

    private final class HorizontalRow {
        private final ArrayList<HorizontalText> texts = new ArrayList<>();
        private float textWidth, compactTextWidth;
        private int separators;
        private boolean hasGroup, hasGraph;

        void reset() {
            texts.clear();
            textWidth = 0f;
            compactTextWidth = 0f;
            separators = 0;
            hasGroup = false;
            hasGraph = false;
        }

        void startGroup() {
            if (hasGroup) separators++;
            hasGroup = true;
        }

        void addText(String text, Paint paint, float compactWidth) {
            if (text.isEmpty()) return;
            texts.add(new HorizontalText(text, paint, textWidth, separators));
            textWidth += paint.measureText(text);
            compactTextWidth += compactWidth;
        }

        void addGap(float gap) {
            textWidth += gap;
            compactTextWidth += gap;
        }

        float preferredWidth() {
            // Budget 5 dp on each side of a separator, keeping the outer margins at 6 dp.
            return PAD * 2 + compactTextWidth + separators * (wSep - PAD / 3f) + graphWidth();
        }

        // Use natural text widths. Share spare room or a small overflow evenly between the
        // separators, keeping the graph anchored at the end of the panel at its full width.
        void draw(Canvas canvas, float width, float centerY) {
            float separatorGlyph = wSep - PAD * 2;
            float remaining = width - graphWidth() - separators * separatorGlyph;
            float minPadding = PAD * 0.5f;
            float edgePadding = PAD;
            float separatorPadding = PAD;
            if (separators > 0) {
                separatorPadding = Math.max(minPadding,
                        (remaining - textWidth - edgePadding * 2) / (separators * 2));
            } else {
                edgePadding = Math.max(minPadding, (remaining - textWidth) * 0.5f);
            }
            float separatorWidth = separatorGlyph + separatorPadding * 2;
            float textBudget = remaining - edgePadding * 2 - separators * separatorPadding * 2;
            float textScale = textWidth > 0f
                    ? Math.min(1f, Math.max(0f, textBudget) / textWidth) : 1f;

            int drawnSeparators = 0;
            for (int i = 0; i < texts.size(); i++) {
                HorizontalText item = texts.get(i);
                float x = edgePadding + item.offset * textScale + item.separators * separatorWidth;
                if (item.separators > drawnSeparators) {
                    drawSeparator(canvas, x - separatorWidth, centerY, separatorPadding);
                    drawnSeparators = item.separators;
                }
                float baseline = centerY + (item.paint == pRend ? rendererBaselineOffset : textBaselineOffset);
                if (textScale < 1f) {
                    // Extreme readings can exceed the spacing budget, especially with only one
                    // metric enabled. Fit the text without truncating values or moving the edge.
                    int save = canvas.save();
                    try {
                        canvas.scale(textScale, 1f, x, baseline);
                        canvas.drawText(item.text, x, baseline, item.paint);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                } else {
                    canvas.drawText(item.text, x, baseline, item.paint);
                }
            }
            if (hasGraph) {
                float x = width - edgePadding - horizontalGraphWidth;
                if (separators > drawnSeparators) {
                    drawSeparator(canvas, x - separatorWidth, centerY, separatorPadding);
                }
                drawFrameGraph(canvas, x, centerY, horizontalGraphWidth);
            }
        }

        private float graphWidth() {
            return hasGraph ? horizontalGraphWidth : 0f;
        }

        private void drawSeparator(Canvas canvas, float x, float centerY, float padding) {
            canvas.drawText("|", x + separatorTextOffset - PAD + padding,
                    centerY + separatorBaselineOffset, pSep);
        }
    }

    void resetGameFrameMeter() {
        frameCount.set(0);
        frameTimes.reset();
        uiHandler.post(() -> {
            snapFps = 0f;
            lastFpsNs = 0;
            updateFpsText(0);
            clearFpsGraph();
            refreshAverageText();
        });
    }

    private void drawVertical(Canvas canvas) {
        float lineH = TS + PAD * 2;
        float rows = countVerticalRows();
        float width = Math.min(getWidth(), measureVerticalContent());
        float height = rows * lineH + PAD;

        drawPanel(canvas, width, height);

        float firstRowCenterY = (lineH + PAD) * 0.5f;
        float baseline = firstRowCenterY + textBaselineOffset;

        if ((showMask & SHOW_RENDERER) != 0) {
            canvas.drawText(strRend, PAD, firstRowCenterY + rendererBaselineOffset, pRend);
            baseline += lineH;
        }

        if ((showMask & SHOW_GPU_NAME) != 0 && !gpuNameLabel.isEmpty()) {
            canvas.drawText(gpuNameLabel, PAD, baseline, pGpuName);
            baseline += lineH;
        }

        if ((showMask & SHOW_GPU_USAGE) != 0) {
            canvas.drawText("GPU ", PAD, baseline, pGpuUsage);
            canvas.drawText(strGpu, PAD + wLabelGpu, baseline, pVal);
            baseline += lineH;
        }

        if ((showMask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) {
            float x = PAD;
            canvas.drawText("CPU ", x, baseline, pCpu);
            x += wLabelCpu;

            if ((showMask & SHOW_CPU_USAGE) != 0) {
                canvas.drawText(strCpuUsage, x, baseline, pVal);
                x += wDynCpuUsage;
            }

            if ((showMask & SHOW_CPU_TEMP) != 0) {
                if ((showMask & SHOW_CPU_USAGE) != 0) x += pairGap;
                canvas.drawText(strCpuTemp, x, baseline, pVal);
            }
            baseline += lineH;
        }

        if ((showMask & SHOW_RAM) != 0) {
            canvas.drawText("RAM ", PAD, baseline, pRam);
            canvas.drawText(strRam, PAD + wLabelRam, baseline, pVal);
            baseline += lineH;
        }

        if ((showMask & SHOW_POWER) != 0) {
            canvas.drawText("PWR ", PAD, baseline, pBat);
            float x = PAD + wLabelPwr;
            canvas.drawText(strPwr, x, baseline, pVal);
            x += wDynPwr;
            if ((showMask & SHOW_CHARGE_STATE) != 0 && snapCharging) {
                canvas.drawText(" CHG", x, baseline, pChg);
            }
            baseline += lineH;
        } else if ((showMask & SHOW_CHARGE_STATE) != 0 && snapCharging) {
            canvas.drawText("CHG", PAD, baseline, pChg);
            baseline += lineH;
        }

        if ((showMask & SHOW_BATTERY_TEMP) != 0) {
            canvas.drawText("BAT ", PAD, baseline, pTmp);
            canvas.drawText(strTmp, PAD + wLabelTmp, baseline, pVal);
            baseline += lineH;
        }

        if ((showMask & SHOW_FPS_VALUES) != 0) {
            drawFpsValues(canvas, PAD, baseline);
            baseline += lineH;
        }

        if ((showMask & SHOW_FRAME_GRAPH) != 0) {
            drawFrameGraph(canvas, PAD, baseline - textBaselineOffset,
                    Math.min(verticalGraphWidth, width - PAD - verticalGraphEndPadding));
        }
    }

    private float measureFpsValues(boolean reserveWidth) {
        int mask = showMask;
        boolean showFps = (mask & SHOW_FPS) != 0;
        float width = 0f;
        if (showFps) {
            width = wLabelFps + (reserveWidth ? Math.max(wValFps, wDynFps) : wDynFps);
        }
        if ((mask & SHOW_AVG_MS) != 0) {
            width += (showFps ? pairGap : 0f)
                    + (reserveWidth ? Math.max(wValAvgMs, wDynAvg) : wDynAvg);
        }
        return width;
    }

    private void drawFpsValues(Canvas canvas, float x, float baseline) {
        int mask = showMask;
        boolean showFps = (mask & SHOW_FPS) != 0;
        if (showFps) {
            canvas.drawText("FPS ", x, baseline, pFps);
            canvas.drawText(strFps, x + wLabelFps, baseline, pVal);
            x += wLabelFps + wDynFps;
        }
        if ((mask & SHOW_AVG_MS) != 0) {
            if (showFps) x += pairGap;
            canvas.drawText(strAvg, x, baseline, pVal);
        }
    }

    private void drawFrameGraph(Canvas canvas, float left, float rowCenterY, float width) {
        if (width <= 0f || graphCount == 0) return;
        float bottom = rowCenterY + TS * 0.5f;
        canvas.drawLine(left, bottom, left + width, bottom, pGraphBaseline);

        if (graphCount < 2) return;

        long newestNs = graphSampleTimesNs[(graphIndex + GRAPH_SAMPLES - 1) % GRAPH_SAMPLES];
        long visibleEndNs = Math.min(System.nanoTime() - graphTimeOffsetNs - GRAPH_SCROLL_DELAY_NS, newestNs);
        float pixelsPerNs = width / GRAPH_HISTORY_NS;
        if (graphPathWidth != width) rebuildGraphPath(width, pixelsPerNs, newestNs);

        float right = left + width;
        float stroke = pGraph.getStrokeWidth();
        int save = canvas.save();
        canvas.clipRect(left, bottom - TS - stroke, right, bottom + stroke);
        canvas.translate(right + (newestNs - visibleEndNs) * pixelsPerNs, bottom);
        canvas.drawPath(graphPath, pGraph);
        canvas.restoreToCount(save);

        if (visibleEndNs < newestNs) {
            uiHandler.removeCallbacks(graphRedrawRunnable);
            uiHandler.postDelayed(graphRedrawRunnable, GRAPH_REDRAW_MS);
        }
    }

    private void rebuildGraphPath(float width, float pixelsPerNs, long newestNs) {
        int first = (graphIndex - graphCount + GRAPH_SAMPLES) % GRAPH_SAMPLES;
        long timeNs = graphSampleTimesNs[first];
        float x = (timeNs - newestNs) * pixelsPerNs;
        float y = -TS * frameGraphFraction(graphSamples[first]);
        graphPath.rewind();
        graphPath.moveTo(x, y);
        for (int i = 1; i < graphCount; i++) {
            int index = (first + i) % GRAPH_SAMPLES;
            long nextTimeNs = graphSampleTimesNs[index];
            float nextX = (nextTimeNs - newestNs) * pixelsPerNs;
            float nextY = -TS * frameGraphFraction(graphSamples[index]);
            if (nextTimeNs - timeNs >= GRAPH_GAP_NS) {
                graphPath.moveTo(nextX, nextY);
            } else {
                float third = (nextX - x) / 3f;
                // Horizontal tangents preserve the measured extremes and keep each segment
                // intact as newer samples arrive, even while the segment is already visible.
                graphPath.cubicTo(x + third, y, nextX - third, nextY, nextX, nextY);
            }
            timeNs = nextTimeNs;
            x = nextX;
            y = nextY;
        }
        graphPathWidth = width;
    }

    private static float frameGraphFraction(int fps) {
        int bounded = Math.max(GRAPH_MIN_FPS, Math.min(fps, GRAPH_MAX_FPS));
        return (float) (Math.log((double) bounded / GRAPH_MIN_FPS) / GRAPH_LOG_SPAN);
    }

    private void recordGraphFps(int fps, long nowNs) {
        long sampleTimeNs = nowNs - graphTimeOffsetNs;
        if (graphCount > 0) {
            int previous = (graphIndex + GRAPH_SAMPLES - 1) % GRAPH_SAMPLES;
            int previousFps = graphSamples[previous];
            if (fps == 0 && previousFps == 0) return;
            if (fps == 0 || previousFps == 0) {
                // Fit each side of the stall into one scroll interval so the curve stays connected.
                long skippedNs = Math.max(0L,
                        sampleTimeNs - graphSampleTimesNs[previous] - GRAPH_SCROLL_DELAY_NS);
                graphTimeOffsetNs += skippedNs;
                sampleTimeNs -= skippedNs;
            }
        }
        graphSamples[graphIndex] = fps;
        graphSampleTimesNs[graphIndex] = sampleTimeNs;
        graphIndex = (graphIndex + 1) % GRAPH_SAMPLES;
        graphCount = Math.min(graphCount + 1, GRAPH_SAMPLES);
        graphPathWidth = 0f;
    }

    private void clearFpsGraph() {
        graphIndex = 0;
        graphCount = 0;
        graphTimeOffsetNs = 0L;
        graphPathWidth = 0f;
        uiHandler.removeCallbacks(graphRedrawRunnable);
        invalidate();
    }

    private float measureVerticalContent() {
        float width = PAD * 2;

        if ((showMask & SHOW_RENDERER) != 0) {
            width = Math.max(width, PAD * 2 + wDynRend);
        }
        if ((showMask & SHOW_GPU_NAME) != 0 && !gpuNameLabel.isEmpty()) {
            width = Math.max(width, PAD * 2 + wDynGpuName);
        }
        if ((showMask & SHOW_GPU_USAGE) != 0) {
            width = Math.max(width, PAD * 2 + wLabelGpu + wDynGpu);
        }
        if ((showMask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) {
            float row = wLabelCpu;
            if ((showMask & SHOW_CPU_USAGE) != 0) row += wDynCpuUsage;
            if ((showMask & SHOW_CPU_TEMP) != 0) {
                if ((showMask & SHOW_CPU_USAGE) != 0) row += pairGap;
                row += wDynCpuTemp;
            }
            width = Math.max(width, PAD * 2 + row);
        }
        if ((showMask & SHOW_RAM) != 0) {
            width = Math.max(width, PAD * 2 + wLabelRam + wDynRam);
        }
        if ((showMask & SHOW_POWER) != 0) {
            float row = wLabelPwr + wDynPwr;
            if ((showMask & SHOW_CHARGE_STATE) != 0 && snapCharging) row += wChg;
            width = Math.max(width, PAD * 2 + row);
        } else if ((showMask & SHOW_CHARGE_STATE) != 0 && snapCharging) {
            width = Math.max(width, PAD * 2 + wChgStandalone);
        }
        if ((showMask & SHOW_BATTERY_TEMP) != 0) {
            width = Math.max(width, PAD * 2 + wLabelTmp + wDynTmp);
        }
        if ((showMask & SHOW_FPS_VALUES) != 0) {
            width = Math.max(width, PAD * 2 + measureFpsValues(false));
        }
        if ((showMask & SHOW_FRAME_GRAPH) != 0) {
            width = Math.max(width, PAD + verticalGraphWidth + verticalGraphEndPadding);
        }
        return width;
    }

    private float measureVerticalReserved() {
        float width = PAD * 2;

        if ((showMask & SHOW_RENDERER) != 0) {
            width = Math.max(width, PAD * 2 + wDynRend);
        }
        if ((showMask & SHOW_GPU_NAME) != 0 && !gpuNameLabel.isEmpty()) {
            width = Math.max(width, PAD * 2 + wDynGpuName);
        }
        if ((showMask & SHOW_GPU_USAGE) != 0) {
            width = Math.max(width,
                    PAD * 2 + wLabelGpu + Math.max(wVal100pct, wDynGpu));
        }
        if ((showMask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) {
            float row = wLabelCpu;
            if ((showMask & SHOW_CPU_USAGE) != 0) {
                row += Math.max(wVal100pct, wDynCpuUsage);
            }
            if ((showMask & SHOW_CPU_TEMP) != 0) {
                if ((showMask & SHOW_CPU_USAGE) != 0) row += pairGap;
                row += Math.max(wValCpuTemp, wDynCpuTemp);
            }
            width = Math.max(width, PAD * 2 + row);
        }
        if ((showMask & SHOW_RAM) != 0) {
            width = Math.max(width,
                    PAD * 2 + wLabelRam + Math.max(wVal100pct, wDynRam));
        }
        if ((showMask & SHOW_POWER) != 0) {
            float row = wLabelPwr + Math.max(wValWatt, wDynPwr);
            if ((showMask & SHOW_CHARGE_STATE) != 0) row += wChg;
            width = Math.max(width, PAD * 2 + row);
        } else if ((showMask & SHOW_CHARGE_STATE) != 0) {
            width = Math.max(width, PAD * 2 + wChgStandalone);
        }
        if ((showMask & SHOW_BATTERY_TEMP) != 0) {
            width = Math.max(width,
                    PAD * 2 + wLabelTmp + Math.max(wValTemp, wDynTmp));
        }
        if ((showMask & SHOW_FPS_VALUES) != 0) {
            width = Math.max(width, PAD * 2 + measureFpsValues(true));
        }
        if ((showMask & SHOW_FRAME_GRAPH) != 0) {
            width = Math.max(width, PAD + verticalGraphWidth + verticalGraphEndPadding);
        }
        return width;
    }

    /** Width of what is actually drawn (unscaled view px). */
    private float visibleWidth() {
        return vertical ? Math.min(getWidth(), measureVerticalContent()) : getWidth();
    }

    /** Left edge of the drawn content inside the view (unscaled view px). */
    private float visibleOffset() {
        return alignRight ? Math.max(0f, getWidth() - visibleWidth()) : 0f;
    }

    /**
     * Picks the side the content hugs from where the visible HUD is (right half of the screen =
     * right-aligned). When the side flips, X is compensated so the visible HUD doesn't jump.
     */
    private void updateAlignment(float parentWidth) {
        float s = getScaleX();
        float offset = visibleOffset();
        float centre = getX() + (offset + visibleWidth() * 0.5f) * s;
        boolean right = centre > parentWidth * 0.5f;
        if (right == alignRight) return;
        alignRight = right;
        float shift = (offset - visibleOffset()) * s;
        setX(getX() + shift);
        // Mid-drag the position is recomputed from the drag origin on every move: shift the
        // origin too, or the compensation would be undone on the next event.
        startX += shift;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Keep the right edge anchored when a right-aligned HUD is resized.
        if (alignRight && oldw > 0 && w != oldw && getParent() instanceof View) {
            View parent = (View) getParent();
            float scale = fitScale(requestedScale, w, h, parent.getWidth(), parent.getHeight());
            setX(getX() + oldw * getScaleX() - w * scale);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float lineH = TS + PAD * 2;
        float width = vertical ? measureVerticalReserved() : measureHorizontalWidth();
        float height = vertical ? countVerticalRows() * lineH + PAD : lineH;
        setMeasuredDimension((int) Math.ceil(width), (int) Math.ceil(height));
    }

    private float countVerticalRows() {
        float rows = 0;
        if ((showMask & SHOW_RENDERER) != 0) rows++;
        if ((showMask & SHOW_GPU_NAME) != 0 && !gpuNameLabel.isEmpty()) rows++;
        if ((showMask & SHOW_GPU_USAGE) != 0) rows++;
        if ((showMask & (SHOW_CPU_USAGE | SHOW_CPU_TEMP)) != 0) rows++;
        if ((showMask & SHOW_RAM) != 0) rows++;
        if ((showMask & SHOW_POWER) != 0) rows++;
        else if ((showMask & SHOW_CHARGE_STATE) != 0 && snapCharging) rows++;
        if ((showMask & SHOW_BATTERY_TEMP) != 0) rows++;
        if ((showMask & SHOW_FPS_VALUES) != 0) rows++;
        if ((showMask & SHOW_FRAME_GRAPH) != 0) rows++;
        return Math.max(1, rows);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (event.getPointerCount() > 1) return true;
                // Touches on the empty reserved part of the box go to the game, not the HUD.
                float offset = visibleOffset();
                if (event.getX() < offset || event.getX() > offset + visibleWidth()) return false;
                touchX = event.getRawX();
                touchY = event.getRawY();
                startX = getX();
                startY = getY();
                dragging = false;
                touchDownMs = System.currentTimeMillis();
                setPressed(true);
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - touchX;
                float dy = event.getRawY() - touchY;
                if (!dragging && Math.hypot(dx, dy) > DRAG_THRESH) dragging = true;
                if (dragging) {
                    setX(startX + dx);
                    setY(startY + dy);
                    clampToParent(false);
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                touchDownMs = 0;
                setPressed(false);
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                setPressed(false);
                invalidate();
                if (event.getPointerCount() > 1) {
                    dragging = false;
                    return true;
                }

                if (dragging) {
                    savePosition();
                } else if (touchDownMs > 0
                        && System.currentTimeMillis() - touchDownMs < 300) {
                    vertical = !vertical;
                    prefs.edit().putBoolean(KEY_VERT, vertical).apply();
                    requestRelayout();
                    uiHandler.postDelayed(this::ensureVisible, 250);
                }
                dragging = false;
                return true;

            default:
                return false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        showOutline = prefs.getBoolean(KEY_OUTLINE, true);
        if (getParent() instanceof View) ((View) getParent()).addOnLayoutChangeListener(parentLayoutListener);
        if (userEnabled) {
            uiHandler.removeCallbacks(redrawRunnable);
            redrawScheduled = false;
            setVisibility(VISIBLE);
            scheduleRedraw();
            // onDetachedFromWindow stopped the stats thread; without this GPU/CPU/RAM/PWR
            // stayed frozen after a re-attach while FPS kept updating.
            startStatsThread();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        setPressed(false);
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        if (getParent() instanceof View) ((View) getParent()).removeOnLayoutChangeListener(parentLayoutListener);
        uiHandler.removeCallbacks(applyStatsRunnable);
        uiHandler.removeCallbacks(redrawRunnable);
        uiHandler.removeCallbacks(graphRedrawRunnable);
        stopStatsThread();
        redrawScheduled = false;
    }

    private void startStatsThread() {
        if (statsThread == null) {
            statsThread = new HandlerThread("WinlatorHUD-stats", Process.THREAD_PRIORITY_BACKGROUND);
            statsThread.start();
            statsHandler = new Handler(statsThread.getLooper());
        }
        statsHandler.removeCallbacks(statsRunnable);
        statsHandler.post(statsRunnable);
    }

    private void stopStatsThread() {
        if (statsHandler != null) {
            statsHandler.removeCallbacks(statsRunnable);
            // On the stats thread itself, after its last reading: stopping here could be followed by
            // one more reading that opens the memstore sampler again.
            statsHandler.post(KgslGpuLoad::stop);
        }
        if (statsThread != null) {
            statsThread.quitSafely();
            statsThread = null;
            statsHandler = null;
        }
    }

    private void ensureVisible() {
        if (userEnabled) {
            if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
            scheduleRedraw();
        }
    }

    private void savePosition() {
        prefs.edit()
                .putFloat(KEY_X, getX())
                .putFloat(KEY_Y, getY())
                .putBoolean(KEY_ALIGN_RIGHT, alignRight)
                .apply();
    }

    static float fitScale(float requested, int width, int height, int availableWidth, int availableHeight) {
        if (width <= 0 || height <= 0 || availableWidth <= 0 || availableHeight <= 0) return requested;
        return Math.min(requested, Math.min((float) availableWidth / width, (float) availableHeight / height));
    }

    // Fit the reserved box for a stable scale, then constrain the position of the visible panel.
    private void clampToParent(boolean persist) {
        if (!(getParent() instanceof View)) return;
        View parent = (View) getParent();
        int pw = parent.getWidth();
        int ph = parent.getHeight();
        if (pw <= 0 || ph <= 0 || getWidth() <= 0 || getHeight() <= 0) return;
        float s = fitScale(requestedScale, getWidth(), getHeight(), pw, ph);
        setScaleX(s);
        setScaleY(s);
        updateAlignment(pw);
        // Clamp the visible part, not the reserved box: the box may stick out past a screen edge
        // on the side the content doesn't hug.
        float offset = visibleOffset() * s;
        float minX = -offset;
        float maxX = Math.max(minX, pw - offset - visibleWidth() * s);
        float maxY = Math.max(0f, ph - getHeight() * s);
        float x = Math.max(minX, Math.min(maxX, getX()));
        float y = Math.max(0f, Math.min(maxY, getY()));
        if (x != getX() || y != getY()) {
            setX(x);
            setY(y);
            if (persist) savePosition();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        clampToParent(false);
    }

    private void scheduleRedraw() {
        if (!redrawScheduled) {
            redrawScheduled = true;
            uiHandler.postDelayed(redrawRunnable, (showMask & SHOW_FRAME_GRAPH) != 0 ? 100 : 400);
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && userEnabled) {
            scheduleRedraw();
        } else {
            uiHandler.removeCallbacks(redrawRunnable);
            redrawScheduled = false;
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && userEnabled) {
            uiHandler.removeCallbacks(redrawRunnable);
            redrawScheduled = false;
            uiHandler.postDelayed(this::ensureVisible, 150);
            startStatsThread();
        } else if (visibility != VISIBLE) {
            // Game not on screen: stop polling sysfs. Besides wasting battery, the idle GPU
            // while in another app used to trip the (now removed) permanent GPU "failure" latch.
            stopStatsThread();
        }
    }

    private void loadPrefs() {
        showMask = prefs.getInt(KEY_SHOW, SHOW_DEFAULT);
        applyHudAlpha(prefs.getInt(KEY_ALPHA, DEFAULT_ALPHA_PERCENT) / 100f);
        vertical = prefs.getBoolean(KEY_VERT, false);
        requestedScale = prefs.getFloat(KEY_SCALE, 1f);
        alignRight = prefs.getBoolean(KEY_ALIGN_RIGHT, false);
        setX(prefs.getFloat(KEY_X, DEFAULT_POS));
        setY(prefs.getFloat(KEY_Y, DEFAULT_POS));
        userEnabled = false;
        setVisibility(GONE);
    }

    public static boolean isOptionEnabled(Context context, int bit) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return (prefs.getInt(KEY_SHOW, SHOW_DEFAULT) & bit) != 0;
    }

    // percent = scale * 50, the inverse of onHudScale()'s "1f + (percent - 50f) / 50f" — so a
    // freshly-opened HUD Size slider reflects the actually-persisted scale (50% = 1.0x) instead
    // of always showing 0 regardless of the saved value.
    public static int getSavedScalePercent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        float scale = prefs.getFloat(KEY_SCALE, 1f);
        return Math.round(scale * 50f);
    }

    public static int getSavedAlphaPercent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_ALPHA, DEFAULT_ALPHA_PERCENT);
    }

    public static void setOptionPreference(Context context, int bit, boolean enabled) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int mask = prefs.getInt(KEY_SHOW, SHOW_DEFAULT);
        mask = enabled ? (mask | bit) : (mask & ~bit);
        prefs.edit().putInt(KEY_SHOW, mask).apply();
    }

    public boolean hasSavedPref() {
        return prefs.contains(KEY_VIS);
    }

    public boolean isSavedVisible() {
        return prefs.getBoolean(KEY_VIS, false);
    }

    public boolean isUserEnabled() {
        return userEnabled;
    }

    public void enableByUser() {
        userEnabled = true;
        prefs.edit().putBoolean(KEY_VIS, true).apply();
        uiHandler.removeCallbacks(redrawRunnable);
        redrawScheduled = false;
        if (!mesaRendererActive) refreshBackendRenderer(true);
        startStatsThread();
        setVisibility(VISIBLE);
        scheduleRedraw();
    }

    public void disableByUser() {
        disableByUser(true);
    }

    public void disableByUser(boolean savePrefs) {
        userEnabled = false;
        stopStatsThread();
        if (savePrefs) prefs.edit().putBoolean(KEY_VIS, false).apply();
        uiHandler.removeCallbacks(redrawRunnable);
        redrawScheduled = false;
        setVisibility(GONE);
    }

    public void onRendererDetected(String name) {
        rendererActive = true;
        uiHandler.post(() -> {
            if (name != null && !name.trim().isEmpty()) {
                mesaRendererActive = true;
                rendererLabel = name.trim();
                strRend = rendererLabel;
                wDynRend = pRend.measureText(strRend);
                requestRelayout();
            } else {
                mesaRendererActive = false;
                refreshBackendRenderer(true);
            }

            if (userEnabled) {
                startStatsThread();
                setVisibility(VISIBLE);
                scheduleRedraw();
            }
        });
    }

    public void onRendererGone() {
        rendererActive = false;
        uiHandler.post(() -> {
            clearFpsGraph();
            refreshAverageText();
            mesaRendererActive = false;
            refreshBackendRenderer(true);
        });

        uiHandler.postDelayed(() -> {
            if (rendererActive) return;
            resetFrameStats();

            if (userEnabled) {
                invalidate();
                return;
            }

            uiHandler.removeCallbacks(redrawRunnable);
            redrawScheduled = false;
            stopStatsThread();
            setVisibility(GONE);
        }, 400);
    }

    public void setRenderer(String name) {
        if (name == null || name.trim().isEmpty()) return;

        rendererActive = true;
        String clean = name.trim();
        uiHandler.post(() -> {
            mesaRendererActive = true;
            rendererLabel = clean;
            strRend = rendererLabel;
            wDynRend = pRend.measureText(strRend);
            requestRelayout();

            if (userEnabled) {
                startStatsThread();
                if (getVisibility() != VISIBLE) {
                    setVisibility(VISIBLE);
                    scheduleRedraw();
                }
            }
        });
    }

    void setNativeGpuName(String name) {
        String clean = sanitizeGpuName(name);
        nativeGpuNameReported = isUsefulGpuName(clean);
        String label = nativeGpuNameReported ? clean : detectedGpuName;
        if (label.equals(gpuNameLabel)) return;
        gpuNameLabel = label;
        wDynGpuName = pGpuName.measureText(label);
        requestRelayout();
    }

    public void setGpuName(String name) {
        String clean = sanitizeGpuName(name);
        if (!isUsefulGpuName(clean) || clean.equals(gpuNameLabel)) return;

        gpuNameLabel = clean;
        uiHandler.post(() -> {
            wDynGpuName = pGpuName.measureText(gpuNameLabel);
            requestRelayout();
        });
    }

    public void setHudScale(float scale) {
        setHudScale(scale, true);
    }

    // persist = false for live slider drags: only the view changes, SharedPreferences are
    // written once when the slider is released instead of on every drag tick.
    public void setHudScale(float scale, boolean persist) {
        requestedScale = scale;
        clampToParent(persist);
        if (persist) prefs.edit().putFloat(KEY_SCALE, scale).apply();
    }

    public void setHudAlpha(float alpha) {
        setHudAlpha(alpha, true);
    }

    public void setHudAlpha(float alpha, boolean persist) {
        applyHudAlpha(alpha);
        if (persist) prefs.edit().putInt(KEY_ALPHA, (int) (hudAlpha * 100)).apply();
        invalidate();
    }

    private void applyHudAlpha(float alpha) {
        hudAlpha = Math.max(0f, Math.min(1f, alpha));
        pBg.setAlpha((int) (Color.alpha(C_BG) * hudAlpha));
        float detailOpacity = 0.5f + 0.5f * hudAlpha;
        pBorder.setAlpha(Math.round(Color.alpha(C_BORDER) * detailOpacity));
        pBorderPressed.setAlpha(Math.round(Color.alpha(C_BORDER_PRESSED) * detailOpacity));
        pSep.setAlpha(Math.round(Color.alpha(C_SEP) * detailOpacity));
        pGraphBaseline.setAlpha(Math.round(Color.alpha(C_GRAPH_BASELINE) * detailOpacity));
    }

    private void resetFrameStats() {
        restartNativeFrameSample();
        frameCount.set(0);
        frameTimes.reset();
        snapFps = 0;
        lastFpsNs = 0;
        clearFpsGraph();
        updateFpsText(0);
        updateAverageText(0);
    }

    public void reset() {
        resetFrameStats();
        mesaRendererActive = false;
        refreshBackendRenderer(true);
    }

    // Default layout: top-left corner (16, 16), 1.0x size, 50% opacity, horizontal. Used by
    // "Reset HUD Layout" in the in-game sidebar. Visibility stays as it is.
    private static final float DEFAULT_POS = 16f;

    public void resetLayout() {
        // Prefs first and synchronously: the sidebar re-reads the metric checkboxes and the
        // dual-cell toggle from them right after this returns, so a posted reset would race it.
        resetSavedLayout(getContext());
        resetSavedMetrics(getContext());
        uiHandler.post(() -> {
            showMask = SHOW_DEFAULT;
            alignRight = false;
            setX(DEFAULT_POS);
            setY(DEFAULT_POS);
            requestedScale = 1f;
            applyHudAlpha(DEFAULT_ALPHA_PERCENT / 100f);
            vertical = false;
            requestRelayout();
        });
    }

    // Prefs-only variants for when the HUD view doesn't exist yet; it reads these on creation.
    // Restore the default metrics and turn off dual-cell correction. Writing the mask makes
    // the pref listener see the change. The learned current-unit keys are cleared
    // too (relearned on the next reads), so a reset also recovers from a wrongly learned unit.
    public static void resetSavedMetrics(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_SHOW, SHOW_DEFAULT)
                .remove(KEY_DUAL_CELL)
                .remove(KEY_UNIT_BM)
                .remove(KEY_UNIT_SYSFS)
                .apply();
    }
    public static void resetSavedLayout(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_X)
                .remove(KEY_Y)
                .remove(KEY_SCALE)
                .remove(KEY_ALPHA)
                .remove(KEY_OUTLINE)
                .remove(KEY_VERT)
                .remove(KEY_ALIGN_RIGHT)
                .apply();
    }

    private void requestRelayout() {
        try {
            requestLayout();
            invalidate();
        } catch (Exception ignored) {}
    }

}
