package com.winlator.cmod.xserver;

import android.graphics.Bitmap;

import com.winlator.cmod.widget.NativeX11View;
import com.winlator.cmod.widget.XServerRendererView;
import com.winlator.cmod.winhandler.MouseEventFlags;
import com.winlator.cmod.winhandler.WinHandler;

import java.nio.ByteBuffer;

/** Android input and window queries for the native Ludashi X11 server. */
public class XServer {
    private static final int WHEEL_DELTA = 120;
    public final ScreenInfo screenInfo;
    public final Pointer pointer = new Pointer(this);
    private final SurfaceFormat surfaceFormat;
    private volatile WinHandler winHandler;
    private volatile XServerRendererView xServerView;
    private volatile boolean relativeMouseMovement = false;
    private volatile boolean simulateTouchScreen = false;
    private volatile boolean disableMouse = false;
    private volatile int relativeButtons;
    public final Keyboard keyboard = new Keyboard(this);
    private volatile int shiftDown; // bit 0 = Shift_L, bit 1 = Shift_R, as injected through here

    public XServer(ScreenInfo screenInfo, SurfaceFormat surfaceFormat) {
        this.screenInfo = screenInfo;
        this.surfaceFormat = surfaceFormat != null ? surfaceFormat : SurfaceFormat.DEFAULT;
    }

    public SurfaceFormat getSurfaceFormat() {
        return surfaceFormat;
    }

    // ------------------------------------------------------------------ view, WinHandler

    public void setXServerView(XServerRendererView view) {
        this.xServerView = view;
    }

    NativeX11View nativeView() {
        XServerRendererView view = getXServerView();
        return view instanceof NativeX11View ? (NativeX11View) view : null;
    }

    public XServerRendererView getXServerView() {
        return this.xServerView;
    }

    public WinHandler getWinHandler() {
        return winHandler;
    }

    public void setWinHandler(WinHandler winHandler) {
        this.winHandler = winHandler;
        if (winHandler != null) winHandler.setMouseDisabled(disableMouse);
    }

    // ------------------------------------------------------------------ input state

    public boolean isRelativeMouseMovement() {
        return relativeMouseMovement;
    }

    public synchronized void setRelativeMouseMovement(boolean relativeMouseMovement) {
        if (this.relativeMouseMovement != relativeMouseMovement) releasePointerButtons();
        this.relativeMouseMovement = relativeMouseMovement;
        NativeX11View view = nativeView();
        if (view != null) view.setRawInputEnabled(!relativeMouseMovement);
    }

    /**
     * Touch Mode "Touchscreen": the pointer is driven as a touchscreen. The Java server only kept
     * the flag (the activity decides what it means), and so does this one.
     */
    public void setSimulateTouchScreen(boolean simulateTouchScreen) {
        this.simulateTouchScreen = simulateTouchScreen;
    }

    public boolean isSimulateTouchScreen() {
        return simulateTouchScreen;
    }

    /**
     * Touch Mode "Off": no mouse input reaches the game from any source (finger, physical mouse,
     * layout elements, captured pointer, relative mouse). The X pointer is blocked in the server,
     * the Windows-side mouse in {@link WinHandler#mouseEvent}. The drawn cursor is the caller's
     * business (the activity hides it), so this does not touch the view.
     */
    public synchronized void setMouseDisabled(boolean mouseDisabled) {
        if (mouseDisabled && !this.disableMouse) {
            // Release what is held first: once the flag is set these releases would be dropped
            // and a button would stay pressed in the game.
            releasePointerButtons();
            WinHandler wh = winHandler;
            if (wh != null && relativeMouseMovement) {
                wh.mouseEvent(MouseEventFlags.LEFTUP, 0, 0, 0);
                wh.mouseEvent(MouseEventFlags.RIGHTUP, 0, 0, 0);
                wh.mouseEvent(MouseEventFlags.MIDDLEUP, 0, 0, 0);
            }
        }
        this.disableMouse = mouseDisabled;
        WinHandler wh = winHandler;
        if (wh != null) wh.setMouseDisabled(mouseDisabled);
    }

    public boolean isMouseDisabled() {
        return this.disableMouse;
    }

    // ------------------------------------------------------------------ input injection

    /** Continuous movement of an absolute input source: also reported as raw (XI2) motion. */
    public void injectPointerMove(int x, int y) {
        NativeX11View view = nativeView();
        if (view != null && !disableMouse) view.moveAbsolute(x, y);
    }

    /**
     * Jump of an absolute input source to a new position (a finger or the stylus touching down
     * somewhere else): moves the cursor without raw (XI2) motion, so games reading raw input do
     * not see the jump as a sudden flick.
     */
    public void injectPointerWarp(int x, int y) {
        NativeX11View view = nativeView();
        if (view != null && !disableMouse) view.warpPointer(x, y);
    }

    /** Relative movement (touchpad, captured mouse, stick): the delta is the raw (XI2) motion. */
    public void injectPointerMoveDelta(int dx, int dy) {
        NativeX11View view = nativeView();
        if (view != null && !disableMouse) view.moveRelative(dx, dy);
    }

    public void injectPointerButtonPress(Pointer.Button button) {
        injectPointerButton(button, true);
    }

    public void injectPointerButtonRelease(Pointer.Button button) {
        injectPointerButton(button, false);
    }

    boolean isPointerButtonPressed(Pointer.Button button) {
        int mask = 1 << button.code();
        if (relativeMouseMovement) return (relativeButtons & mask) != 0;
        NativeX11View view = nativeView();
        return view != null && (view.pointerState(2) & mask) != 0;
    }

    private void releasePointerButtons() {
        for (Pointer.Button button : Pointer.Button.values()) {
            if (isPointerButtonPressed(button)) injectPointerButtonRelease(button);
        }
    }

    private synchronized void injectPointerButton(Pointer.Button button, boolean down) {
        if (disableMouse) return;
        if (relativeMouseMovement) {
            int mask = 1 << button.code();
            if (((relativeButtons & mask) != 0) == down) return;
            relativeButtons = down ? relativeButtons | mask : relativeButtons & ~mask;
            WinHandler handler = winHandler;
            int flags = MouseEventFlags.getFlagFor(button, down);
            int wheel = button == Pointer.Button.BUTTON_SCROLL_UP ? WHEEL_DELTA : -WHEEL_DELTA;
            if (handler != null && flags != 0 && (flags != MouseEventFlags.WHEEL || down))
                handler.mouseEvent(flags, 0, 0, flags == MouseEventFlags.WHEEL ? wheel : 0);
            return;
        }
        NativeX11View view = nativeView();
        if (view != null) view.button(button, down);
    }

    public void injectKeyPress(XKeycode xKeycode) {
        injectKeyPress(xKeycode, 0);
    }

    public void injectKeyPress(XKeycode xKeycode, int keysym) {
        trackShift(xKeycode, true);
        NativeX11View view = nativeView();
        if (view != null) view.key(xKeycode.id & 0xff, keysym, true);
    }

    public void injectKeyRelease(XKeycode xKeycode) {
        trackShift(xKeycode, false);
        NativeX11View view = nativeView();
        if (view != null) view.key(xKeycode.id & 0xff, 0, false);
    }

    private void trackShift(XKeycode k, boolean down) {
        int bit = k == XKeycode.KEY_SHIFT_L ? 1 : k == XKeycode.KEY_SHIFT_R ? 2 : 0;
        if (bit == 0) return;
        shiftDown = down ? (shiftDown | bit) : (shiftDown & ~bit);
    }

    boolean isShiftHeld() {
        return shiftDown != 0;
    }

    /** The first window whose WM_CLASS contains the executable's name, or 0. */
    public int findWindowByProcessName(String exeName) {
        NativeX11View view = nativeView();
        return view != null && exeName != null ? view.findWindowByProcessName(exeName) : 0;
    }

    /** The icon a window sets for itself, or null. */
    public Bitmap getWindowIcon(int window) {
        NativeX11View view = nativeView();
        byte[] data = view != null ? view.windowIcon(window) : null;
        if (data == null || data.length < 8) return null;
        ByteBuffer buf = ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int w = buf.getInt(0), h = buf.getInt(4);
        if (w <= 0 || h <= 0 || (long) w * h > (data.length - 8) / 4) return null;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(data, 8, w * h * 4).slice());
        return bitmap;
    }
}
