package com.winlator.cmod.widget;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.widget.FrameLayout;
import com.winlator.cmod.xserver.Pointer;
import com.winlator.cmod.xserver.XServer;
import java.io.File;
import androidx.preference.PreferenceManager;

/** Android surface and input adapter. X11 clients, resources, DRI3 and Present live in C++. */
public final class NativeX11View extends XServerRendererView implements SurfaceHolder.Callback {
    private long handle;
    private boolean fullscreen, cursorVisible, destroyed, keyboardOffset;
    private int fpsLimit;
    private volatile float zoom = 1f;
    private int filterMode, postFXMode, stretchMode;
    private float sharpness = .5f;
    private boolean paused, perfHint;
    private static final long VISUAL_READY = 1L;
    private static final long WFG_ACTIVE = 4L;
    private boolean wfgRequested;
    private int wfgMultiplier = 2, wfgTargetRate, wfgFlowScale = 70;
    private float wfgRefresh = 60f;
    private long visualRevision;
    private Runnable wfgRejected;
    private final Runnable wfgCheck = new Runnable() {
        @Override public void run() {
            synchronized (NativeX11View.this) {
                if (destroyed || paused || handle == 0 || !wfgRequested) return;
                long[] state = nativeVisualState(handle);
                if (state[0] >= visualRevision && (state[1] & VISUAL_READY) != 0 && (state[1] & WFG_ACTIVE) == 0) {
                    wfgRequested = false;
                    applyVisualOptions();
                    if (wfgRejected != null) wfgRejected.run();
                    return;
                }
                postDelayed(this, 100L);
            }
        }
    };
    private Runnable readyCallback;
    private boolean ready;
    private boolean started;
    private final boolean highRefreshRate;
    private final DisplayManager displayManager;
    private boolean displayListenerRegistered, diagnosticsEnabled;
    private Surface votedSurface;
    private float votedRate, reportedRefresh = -1f, reportedRequest = -1f;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            synchronized (NativeX11View.this) {
                Display display = getDisplay();
                if (!destroyed && display != null && display.getDisplayId() == id) updateOptions();
            }
        }
    };
    private FrameRating classicHud;
    private WinlatorHUD modernHud;
    private int hudMode;
    private long hudWindow, hudFrames, hudTime;
    private boolean hudWfg;
    private String hudRenderer = "", hudGpu = "";
    private final Runnable hudCheck = new Runnable() {
        @Override public void run() {
            synchronized (NativeX11View.this) {
                if (destroyed || paused || handle == 0 || hudMode == 0) return;
                String[] sample = nativeHudSnapshot(handle);
                if (sample != null && sample.length == 5) {
                    long window = Long.parseLong(sample[0]);
                    long frames = Long.parseLong(sample[1]);
                    boolean wfg = "1".equals(sample[4]);
                    long now = android.os.SystemClock.elapsedRealtime();
                    boolean windowChanged = window != hudWindow;
                    boolean newBaseline = windowChanged || wfg != hudWfg || frames < hudFrames;
                    if (window != 0) {
                        if (windowChanged) {
                            resetHudFrameCounters();
                        } else if (newBaseline) {
                            // The frame total includes generated frames when WFG is active.
                            if (modernHud != null) modernHud.restartNativeFrameSample();
                            if (classicHud != null) classicHud.resetNativeFrameCounter();
                        }
                        if (windowChanged || !hudRenderer.equals(sample[2]) || !hudGpu.equals(sample[3])) {
                            String rendererName = sample[2];
                            if (rendererName.isEmpty() && getContext() instanceof com.winlator.cmod.XServerDisplayActivity)
                                rendererName = ((com.winlator.cmod.XServerDisplayActivity) getContext()).getHudGraphicsFallback();
                            if (modernHud != null) {
                                modernHud.onRendererDetected(rendererName);
                                modernHud.setNativeGpuName(sample[3]);
                            }
                            if (classicHud != null) {
                                classicHud.setVisibility(VISIBLE);
                                classicHud.setRenderer(rendererName);
                                classicHud.setNativeGpuName(sample[3]);
                            }
                        }
                        if (!newBaseline && hudTime != 0 && now > hudTime) {
                            long delta = frames - hudFrames;
                            long interval = now - hudTime;
                            if (modernHud != null) modernHud.onNativeFrames(delta, interval);
                            if (classicHud != null) classicHud.onNativeFrames(delta, interval);
                        }
                    } else if (hudWindow != 0) {
                        resetHudFrameCounters();
                        if (modernHud != null) {
                            modernHud.setNativeGpuName("");
                            modernHud.onRendererGone();
                        }
                        if (classicHud != null) {
                            classicHud.reset();
                            classicHud.setVisibility(GONE);
                        }
                    }
                    hudWfg = wfg;
                    hudWindow = window;
                    hudFrames = frames;
                    hudTime = now;
                    hudRenderer = sample[2];
                    hudGpu = sample[3];
                }
            }
            postDelayed(this, 100L);
        }
    };
    private final Runnable startupCheck = new Runnable() {
        @Override public void run() {
            synchronized (NativeX11View.this) {
                if (destroyed || handle == 0 || ready) return;
                String error = nativeError(handle);
                if (!error.isEmpty()) {
                    android.util.Log.e("LudashiX11", error);
                    android.widget.Toast.makeText(getContext(), "Native X11: " + error,
                            android.widget.Toast.LENGTH_LONG).show();
                    ready = true;
                    if (readyCallback != null) readyCallback.run();
                    return;
                }
                if (started && nativeStartupContent(handle)) {
                    ready = true;
                    if (readyCallback != null) readyCallback.run();
                    return;
                }
            }
            postDelayed(this, 100L);
        }
    };
    static { System.loadLibrary("ludashix11"); }
    public NativeX11View(Context context, XServer inputProxy, boolean validationEnabled,
                         String driverPath, String libraryName, String nativeLibDir, int presentMode, boolean swapRB) {
        super(context, inputProxy);
        highRefreshRate = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("high_refresh_rate_mode", false);
        displayManager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        handle = nativeCreate(inputProxy.screenInfo.width, inputProxy.screenInfo.height, validationEnabled,
                driverPath, libraryName, nativeLibDir, presentMode, swapRB);
        setRawInputEnabled(!inputProxy.isRelativeMouseMovement());
        nativeWindowListener(handle, this);
        inputProxy.setXServerView(this);
        setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        getHolder().addCallback(this);
        updateOptions();
    }
    @androidx.annotation.Keep
    private void onNativeWindowMapped(int pid, String className, boolean wow64) {
        post(() -> {
            if (!destroyed && getContext() instanceof com.winlator.cmod.XServerDisplayActivity)
                ((com.winlator.cmod.XServerDisplayActivity)getContext()).assignNativeTaskAffinity(pid, className, wow64);
        });
    }
    private static native void nativeWindowListener(long handle, NativeX11View view);
    public synchronized void setReadyCallback(Runnable callback) { readyCallback = callback; if (ready) callback.run(); }
    public synchronized void setDiagnosticsEnabled(boolean enabled) {
        setDiagnosticsEnabled(enabled, true);
    }
    public synchronized void setDiagnosticsEnabled(boolean enabled, boolean commandCacheEnabled) {
        diagnosticsEnabled = enabled;
        if (enabled) reportedRefresh = reportedRequest = -1f;
        if (handle != 0) nativeDiagnostics(handle, enabled, commandCacheEnabled);
    }
    private synchronized void startDisplayListener() {
        if (!destroyed && !displayListenerRegistered && displayManager != null && isAttachedToWindow()) {
            displayManager.registerDisplayListener(displayListener, new Handler(Looper.getMainLooper()));
            displayListenerRegistered = true;
        }
    }
    private synchronized void stopDisplayListener() {
        if (displayListenerRegistered && displayManager != null) {
            displayManager.unregisterDisplayListener(displayListener);
            displayListenerRegistered = false;
        }
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startDisplayListener();
        updateOptions();
    }
    @Override protected void onDetachedFromWindow() {
        stopDisplayListener();
        super.onDetachedFromWindow();
    }
    public synchronized void start(String socket, String shm) {
        if (handle == 0 || destroyed) throw new IllegalStateException("Native X11 session was closed");
        File parent = new File(socket).getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
            throw new IllegalStateException("Cannot create native X11 socket directory");
        nativeStart(handle, socket, shm);
        started = true;
        post(startupCheck);
    }
    private synchronized void updateOptions() {
        if (handle == 0) return;
        Display display = getDisplay();
        float refresh = display != null ? display.getRefreshRate() : 60f;
        float requested = 0f;
        java.util.TreeSet<Integer> rates = new java.util.TreeSet<>(java.util.Collections.reverseOrder());
        if (display != null) {
            Display.Mode current = display.getMode();
            for (Display.Mode mode : display.getSupportedModes()) {
                rates.add(Math.round(mode.getRefreshRate()));
                if (highRefreshRate && mode.getPhysicalWidth() == current.getPhysicalWidth() &&
                        mode.getPhysicalHeight() == current.getPhysicalHeight())
                    requested = Math.max(requested, mode.getRefreshRate());
            }
        }
        // Honor the existing High refresh rate mode setting. With it disabled,
        // leave the Surface vote to Android; virtual RandR rates stay independent.
        Surface surface = getHolder().getSurface();
        if (requested > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                surface != null && surface.isValid() && (surface != votedSurface || requested != votedRate)) {
            try {
                surface.setFrameRate(requested, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
                votedSurface = surface; votedRate = requested;
            } catch (IllegalArgumentException | IllegalStateException error) {
                android.util.Log.w("LudashiX11", "Surface refresh-rate vote failed", error);
            }
        }
        if (diagnosticsEnabled && (refresh != reportedRefresh || requested != reportedRequest)) {
            android.util.Log.i("LudashiX11", "X11Refresh active=" + refresh + " requested=" + requested
                    + " high_refresh=" + highRefreshRate);
            reportedRefresh = refresh; reportedRequest = requested;
        }
        if (rates.isEmpty()) rates.add(Math.round(refresh));
        int[] supported = new int[rates.size()];
        int index = 0;
        for (int hz : rates) supported[index++] = hz;
        nativeRefreshRates(handle, supported, Math.round(refresh));
        nativeOptions(handle, fullscreen, cursorVisible, fpsLimit, refresh);
        if (wfgRefresh != refresh) {
            wfgRefresh = refresh;
            if (wfgRequested) applyVisualOptions();
        }
    }
    @Override public synchronized void surfaceCreated(SurfaceHolder holder) { updateOptions(); }
    @Override public synchronized void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        onSurfaceChanged(w, h);
        if (handle != 0) nativeSurface(handle, holder.getSurface());
        updateOptions();
    }
    @Override public synchronized void surfaceDestroyed(SurfaceHolder holder) {
        votedSurface = null; votedRate = 0f;
        if (handle != 0) nativeSurface(handle, null);
    }
    @Override public synchronized void onPause() {
        paused = true;
        stopDisplayListener();
        removeCallbacks(hudCheck);
        removeCallbacks(wfgCheck);
        if (handle != 0) nativeHudEnabled(handle, false);
    }
    @Override public synchronized void onResume() {
        paused = false;
        startDisplayListener(); updateOptions(); setHudMode(hudMode);
        if (wfgRequested) { removeCallbacks(wfgCheck); post(wfgCheck); }
    }
    @Override public void onDestroy() { close(); }
    public synchronized void close() {
        if (destroyed) return;
        destroyed = true;
        stopDisplayListener();
        removeCallbacks(startupCheck);
        removeCallbacks(hudCheck);
        removeCallbacks(wfgCheck);
        long old = handle; handle = 0;
        if (old != 0) nativeDestroy(old);
    }
    @Override public void forceCleanup() { close(); }
    @Override public synchronized void onPointerMove(short x, short y) {
        if (handle != 0) nativeInput(handle, 0, x, y);
    }
    public synchronized void moveRelative(int dx, int dy) {
        if (handle != 0) nativeInput(handle, 3, dx, dy);
    }
    public synchronized void warpPointer(int x, int y) {
        if (handle != 0) nativeInput(handle, 4, x, y);
    }
    public synchronized void setRawInputEnabled(boolean enabled) {
        if (handle != 0) nativeInput(handle, 5, enabled ? 1 : 0, 0);
    }
    public synchronized void moveAbsolute(int x, int y) {
        if (handle != 0) nativeInput(handle, 0, x, y);
    }
    public synchronized void positionPointerSilently(int x, int y) {
        if (handle != 0) nativeInput(handle, 6, x, y);
    }
    public synchronized int pointerState(int field) {
        return handle != 0 ? nativePointerState(handle, field) : 0;
    }
    public synchronized void button(Pointer.Button button, boolean down) {
        if (handle != 0) nativeInput(handle, 1, button.code(), down ? 1 : 0);
    }
    public synchronized void key(int code, int keysym, boolean down) {
        if (handle != 0) nativeKey(handle, code, keysym, down);
    }
    public synchronized int findWindowByProcessName(String process) {
        return handle != 0 && process != null ? nativeFindWindow(handle, process) : 0;
    }
    public synchronized byte[] windowIcon(int id) {
        return handle != 0 ? nativeWindowIcon(handle, id) : null;
    }
    @Override public void toggleFullscreen() { fullscreen = !fullscreen; updateOptions(); }
    @Override public boolean isFullscreen() { return fullscreen; }
    @Override public void setCursorVisible(boolean value) { cursorVisible = value; updateOptions(); }
    @Override public void setFpsLimit(int value) { fpsLimit = Math.max(0, value); updateOptions(); }
    @Override public synchronized void setMagnifierZoom(float value) {
        zoom = Float.isFinite(value) ? Math.max(1f, Math.min(3f, value)) : 1f;
        if (handle != 0) nativeMagnifierZoom(handle, zoom);
    }
    @Override public float getMagnifierZoom() { return zoom; }
    @Override public synchronized void setScreenOffsetYRelativeToCursor(boolean value) {
        keyboardOffset = value;
        if (handle != 0) nativeKeyboardOffset(handle, value);
    }

    synchronized int getEffectiveDesktopSize() {
        int size = handle == 0 ? 0 : nativeDesktopSize(handle);
        return size != 0 ? size : (xServer.screenInfo.width << 16) | xServer.screenInfo.height;
    }

    float getKeyboardShift(int desktopHeight) {
        return keyboardOffset && !isFullscreen()
                ? Math.max(0f, Math.min(xServer.pointer.getY() - desktopHeight / 4f, desktopHeight / 2f))
                : 0f;
    }
    @Override public synchronized void setUnviewableWMClasses(String... values) {
        if (handle != 0) nativeUnviewableWMClasses(handle, values);
    }
    @Override public void requestRender() {}
    @Override public void queueEvent(Runnable action) { post(action); }
    @Override public void onSurfaceChanged(int w, int h) {
        int desktop = getEffectiveDesktopSize();
        viewTransformation.update(w, h, desktop >>> 16, desktop & 0xffff, isIntegerScaling());
    }
    @Override public void setFpsWindowId(int id) {}
    @Override public void setPipMode(boolean pip) {}
    @Override public synchronized void setFrameRating(Object rating) {
        classicHud = rating instanceof FrameRating ? (FrameRating) rating : null;
        modernHud = rating instanceof WinlatorHUD ? (WinlatorHUD) rating : null;
        setHudMode(classicHud != null ? 1 : modernHud != null ? 2 : 0);
    }
    private synchronized void setHudMode(int mode) {
        removeCallbacks(hudCheck);
        hudMode = mode;
        hudWindow = 0;
        hudFrames = 0;
        hudTime = 0;
        hudRenderer = "";
        hudGpu = "";
        hudWfg = false;
        resetHudFrameCounters();
        if (handle == 0 || destroyed || paused) return;
        nativeHudEnabled(handle, mode != 0);
        if (mode != 0) post(hudCheck);
    }

    private void resetHudFrameCounters() {
        if (classicHud != null) classicHud.resetNativeFrameCounter();
        if (modernHud != null) modernHud.resetNativeFrameCounter();
    }

    private void applyVisualOptions() {
        if (handle == 0 || destroyed) return;
        visualRevision = nativeVisualOptions(handle, filterMode, postFXMode, stretchMode, sharpness, perfHint,
                    wfgRequested, wfgMultiplier, wfgTargetRate, wfgFlowScale, wfgRefresh);
    }
    public synchronized void setWfgSettings(boolean requested, int multiplier, int targetRate, int flowScale) {
        if (wfgRequested == requested && wfgMultiplier == multiplier
                && wfgTargetRate == targetRate && wfgFlowScale == flowScale) return;
        wfgRequested = requested;
        wfgMultiplier = multiplier;
        wfgTargetRate = targetRate;
        wfgFlowScale = flowScale;
        applyVisualOptions();
        removeCallbacks(wfgCheck);
        if (requested && !paused) post(wfgCheck);
    }
    public synchronized void setOnWfgRejected(Runnable callback) { wfgRejected = callback; }
    public synchronized void setFilterMode(int mode) {
        filterMode = mode >= 0 && mode <= 6 ? mode : 2;
        applyVisualOptions();
    }
    public synchronized void setPostFXMode(int mode) {
        postFXMode = Math.max(0, Math.min(20, mode));
        applyVisualOptions();
    }
    public synchronized void setDisplayMode(int mode) {
        fullscreen = mode == 1 || mode == 2;
        stretchMode = mode == 3 ? 2 : mode == 2 ? 1 : 0;
        onSurfaceChanged(getWidth(), getHeight());
        updateOptions();
        applyVisualOptions();
    }
    public boolean isIntegerScaling() { return stretchMode == 2; }
    public int getStretchMode() { return stretchMode; }
    public synchronized void setSharpness(float value) {
        sharpness = Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : .5f;
        applyVisualOptions();
    }
    public synchronized void setPerfHintEnabled(boolean enabled) {
        perfHint = enabled;
        applyVisualOptions();
    }
    private static native long nativeVisualOptions(long handle, int filter, int postFX, int stretch,
            float sharpness, boolean perfHint, boolean wfg, int multiplier, int targetRate, int flowScale, float refreshRate);
    private static native long[] nativeVisualState(long handle);
    private static native int nativeFindWindow(long handle, String process);
    private static native byte[] nativeWindowIcon(long handle, int id);
    private static native int nativePointerState(long handle, int field);
    private static native void nativeKey(long handle, int code, int keysym, boolean down);
    private static native boolean nativeStartupContent(long handle);
    private static native void nativeHudEnabled(long handle, boolean enabled);
    private static native String[] nativeHudSnapshot(long handle);
    private static native long nativeCreate(int width, int height, boolean validationEnabled,
            String driverPath, String libraryName, String nativeLibDir, int presentMode, boolean swapRB);
    private static native void nativeStart(long handle, String socket, String shm);
    private static native void nativeDestroy(long handle);
    private static native void nativeSurface(long handle, Surface surface);
    private static native void nativeInput(long handle, int kind, int a, int b);
    private static native void nativeOptions(long handle, boolean fullscreen, boolean cursor, int fps, float refresh);
    private static native void nativeMagnifierZoom(long handle, float zoom);
    private static native void nativeRefreshRates(long handle, int[] rates, int active);
    private static native void nativeKeyboardOffset(long handle, boolean enabled);
    private static native int nativeDesktopSize(long handle);
    private static native void nativeDiagnostics(long handle, boolean enabled, boolean commandCacheEnabled);
    private static native void nativeUnviewableWMClasses(long handle, String[] values);
    private static native String nativeError(long handle);
    private static native boolean nativeHasContent(long handle);
}
