package com.winlator.cmod.ui.inputcontrols;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Environment;
import android.util.Log;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.winlator.cmod.R;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.inputcontrols.Binding;
import com.winlator.cmod.inputcontrols.ControlElement;
import com.winlator.cmod.inputcontrols.ControlsProfile;
import com.winlator.cmod.inputcontrols.InputControlsManager;
import com.winlator.cmod.ui.ThemedAlertHost;
import com.winlator.cmod.ui.UiStrings;
import com.winlator.cmod.ui.filemanager.FilePickerDialog;
import com.winlator.cmod.ui.toast.WinToast;
import com.winlator.cmod.widget.InputControlsView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Everything the controls editor does, independent of where it is shown: the full-screen
 * ControlsEditorActivity (Input Controls screen) and the in-game editor, which puts the very same
 * canvas + floating toolbar over the running game (XServerDisplayActivity).
 *
 * The host gives it an empty FrameLayout. The controller adds the edit-mode InputControlsView to
 * it (bottom) and the floating toolbar / settings panel (top), and takes them out again in
 * release(). Every edit is written to the profile file as it happens, so the host only has to
 * reload the profile afterwards.
 */
public final class ControlsEditorController {
    private final AppCompatActivity activity;
    private final FrameLayout container;
    private final InputControlsView inputControlsView;
    private ControlsProfile profile;
    private ControlElement pendingIconElement = null;
    private int pendingBuiltinOverrideId = -1;
    private boolean released = false;

    private static final String BUILTIN_ICON_PREFIX = "builtin:";
    // Built-in icon 0 is the "no icon" tile (assets/inputcontrols/icons/0.png): an element with
    // iconId 0 shows its text instead of a picture.
    private static final byte NO_ICON_ID = 0;
    private static final String CUSTOM_ICON_PREFIX = "path:";

    private ControlsEditorOverlay overlay;

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    // Custom Text is saved this long after the last keystroke instead of on every letter
    // (profile.save() rewrites the whole profile JSON).
    private static final long TEXT_SAVE_DELAY_MS = 400;
    private boolean textSavePending = false;
    private final Runnable textSaveRunnable = () -> {
        textSavePending = false;
        profile.save();
        endEdit();
    };
    // One settings "edit" = one undo step: opened by the first change (snapshot taken), closed
    // when it is committed. A slider drag or a burst of typing is therefore undone as a whole.
    private boolean editOpen = false;
    // Decoded icon bitmaps, built once (see getIconCache()); rebuilt only after an icon file
    // is added or overridden.
    private List<CachedIcon> iconCache;

    private static File getCustomIconsDir() {
        return new File(Environment.getExternalStorageDirectory(), "winlator/custom_icons");
    }

    public static File getBuiltinOverridePath(int iconId) {
        return new File(getCustomIconsDir(), "override_" + iconId + ".png");
    }


    /**
     * @param overlayMode true when the editor sits over the running game: the canvas does not
     *                    paint an opaque background, only a light scrim and the grid.
     * @param onExit      called when the person taps the toolbar's Done button; null hides it.
     */
    public ControlsEditorController(AppCompatActivity activity, FrameLayout container,
                                    ControlsProfile profile, boolean overlayMode, Runnable onExit) {
        this.activity = activity;
        this.container = container;
        this.profile = profile;

        inputControlsView = new InputControlsView(activity);
        inputControlsView.setEditMode(true);
        inputControlsView.setEditorOverlayMode(overlayMode);
        inputControlsView.setOverlayOpacity(1.0f);
        inputControlsView.setProfile(profile);
        container.addView(inputControlsView, 0);

        ArrayList<Integer> schemeColors = new ArrayList<>();
        for (int color : PALETTE_COLORS) schemeColors.add(color);

        // Same list (and order) as the Input Controls screen shows.
        ArrayList<Integer> profileIds = new ArrayList<>();
        ArrayList<String> profileNames = new ArrayList<>();
        for (ControlsProfile p : new InputControlsManager(activity).getProfiles()) {
            profileIds.add(p.id);
            profileNames.add(p.getName());
        }
        if (!profileIds.contains(profile.id)) {
            profileIds.add(0, profile.id);
            profileNames.add(0, profile.getName());
        }

        overlay = new ControlsEditorOverlay(
                container,
                inputControlsView,
                profileIds,
                profileNames,
                profile.id,
                schemeColors,
                profile.getThemeColor(),
                profile.getFillColor(),
                new ControlsEditorActions() {
                    @Override
                    public void onAddElement() {
                        flushPendingTextSave();
                        if (!inputControlsView.addElement()) {
                            toast(R.string.ui_no_profile_selected);
                        }
                    }

                    @Override
                    public void onRemoveElement() {
                        flushPendingTextSave();
                        if (!inputControlsView.removeElement()) {
                            toast(R.string.ui_no_control_element_selected);
                        }
                    }

                    @Override
                    public void onDuplicateElement() {
                        flushPendingTextSave();
                        if (!inputControlsView.duplicateElement()) {
                            toast(R.string.ui_no_control_element_selected);
                        }
                    }

                    @Override
                    public void onUndo() {
                        flushPendingTextSave();
                        inputControlsView.undo();
                    }

                    @Override
                    public void onOpenSettings() {
                        ControlElement element = inputControlsView.getSelectedElement();
                        if (element != null) {
                            overlay.showSettings(buildElementSettingsModel(element));
                        } else {
                            toast(R.string.ui_no_control_element_selected);
                        }
                    }

                    @Override
                    public void onSelectProfile(int profileId) {
                        switchProfile(profileId);
                    }

                    @Override
                    public void onSchemeColorSelected(int color) {
                        ControlsEditorController.this.profile.setThemeColor(color);
                        ControlsEditorController.this.profile.save();
                        inputControlsView.invalidate();
                    }

                    @Override
                    public void onSchemeFillColorSelected(int color) {
                        ControlsEditorController.this.profile.setFillColor(color);
                        ControlsEditorController.this.profile.save();
                        inputControlsView.invalidate();
                    }
                },
                createSettingsCallbacks(),
                onExit == null ? null : () -> {
                    flushPendingTextSave();
                    onExit.run();
                }
        );

        inputControlsView.setEditorListener(new InputControlsView.EditorListener() {
            @Override
            public void onSelectionChanged(ControlElement element) {
                flushPendingTextSave();
                overlay.setHasSelection(element != null);
                if (!overlay.isSettingsOpen()) return;
                // The panel has no scrim: picking another element re-targets it, tapping empty
                // canvas (nothing selected) closes it.
                if (element != null) {
                    overlay.updateSettings(buildElementSettingsModel(element));
                    overlay.onCanvasChanged();
                } else {
                    overlay.hideSettings();
                }
            }

            @Override
            public void onElementsChanged() {
                overlay.onCanvasChanged();
                // Pinch-scale and undo change what the panel shows.
                ControlElement selected = inputControlsView.getSelectedElement();
                if (selected != null) refreshElementSettings(selected);
            }

            @Override
            public void onElementGestureChanged(boolean active) {
                if (active) flushPendingTextSave();
                overlay.setDimmed(active);
            }

            @Override
            public void onUndoAvailabilityChanged(boolean available) {
                overlay.setUndoAvailable(available);
            }
        });
    }

    private void toast(int stringRes) {
        WinToast.show(activity, UiStrings.get(stringRes), Toast.LENGTH_SHORT);
    }

    public InputControlsView getCanvas() {
        return inputControlsView;
    }

    /** The profile the editor is on now (it can switch profiles in place). */
    public int getProfileId() {
        return profile != null ? profile.id : -1;
    }

    /** Writes out Custom Text still waiting for its debounce. Call before leaving the editor. */
    public void flush() {
        flushPendingTextSave();
    }

    /** True while the toolbar's settings panel is open (Back closes that first). */
    public boolean isSettingsOpen() {
        return overlay != null && overlay.isSettingsOpen();
    }

    public void closeSettings() {
        flushPendingTextSave();
        if (overlay != null) overlay.hideSettings();
    }

    /** Takes the canvas, toolbar and panel out of the container and disposes their Compose state. */
    public void release() {
        if (released) return;
        flushPendingTextSave();
        released = true;
        handler.removeCallbacksAndMessages(null);
        if (overlay != null) overlay.release();
        container.removeView(inputControlsView);
    }

    // One-time hint about mixing gamepad and mouse bindings; shown the first time an editor opens.
    public void showMixWarningIfNeeded() {
        handler.postDelayed(() -> {
            if (released || activity.isFinishing() || activity.isDestroyed()) return;
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
            if (!prefs.getBoolean("mix_warning_shown_v4", false)) {
                prefs.edit().putBoolean("mix_warning_shown_v4", true).apply();
                ThemedAlertHost.info(
                        activity,
                        "Gamepad + Mouse",
                        "Mixing gamepad and mouse bindings on the same controller may cause unexpected behavior in games. It is recommended to use only gamepad bindings or only mouse/keyboard bindings."
                );
            }
        }, 500);
    }


    // Every settings edit applies to whatever element is selected *now*: the floating panel
    // stays open while the person taps other elements on the canvas.
    private ControlElement target() {
        return inputControlsView.getSelectedElement();
    }

    // Switches the editor to another profile in place. Every edit here is already saved as it
    // happens (Custom Text is flushed first), so nothing is lost from the one being left.
    private void switchProfile(int profileId) {
        if (profile != null && profile.id == profileId) return;
        flushPendingTextSave();
        endEdit();
        ControlsProfile next = InputControlsManager.loadProfile(activity, ControlsProfile.getProfileFile(activity, profileId));
        if (next == null) {
            WinToast.show(activity, UiStrings.get(R.string.ui_profile_not_found), Toast.LENGTH_SHORT);
            return;
        }
        pendingIconElement = null;
        profile = next;
        inputControlsView.setProfile(profile);
        overlay.setProfile(profile.id, profile.getThemeColor(), profile.getFillColor());
        inputControlsView.invalidate();
    }

    private void beginEdit(ControlElement element) {
        if (editOpen) return;
        inputControlsView.recordElementSnapshot(element);
        editOpen = true;
    }

    // Any edit other than typing first closes a pending text burst, so the two end up as
    // separate undo steps.
    private void startEdit(ControlElement element) {
        flushPendingTextSave();
        beginEdit(element);
    }

    private void endEdit() {
        editOpen = false;
    }

    private void commit(ControlElement element) {
        profile.save();
        inputControlsView.invalidate();
        refreshElementSettings(element);
        endEdit();
    }

    private void flushPendingTextSave() {
        if (!textSavePending) return;
        handler.removeCallbacks(textSaveRunnable);
        textSaveRunnable.run();
    }

    private ControlElementSettingsCallbacks createSettingsCallbacks() {
        return new ControlElementSettingsCallbacks() {
            @Override
            public void onTypeChanged(int index) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setType(ControlElement.Type.values()[index]);
                inputControlsView.keepInside(e);
                commit(e);
            }

            @Override
            public void onShapeChanged(int index) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setShape(ControlElement.Shape.values()[index]);
                inputControlsView.keepInside(e);
                commit(e);
            }

            @Override
            public void onRangeChanged(int index) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setRange(ControlElement.Range.values()[index]);
                inputControlsView.keepInside(e);
                commit(e);
            }

            @Override
            public void onOrientationChanged(boolean vertical) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setOrientation((byte) (vertical ? 1 : 0));
                inputControlsView.keepInside(e);
                commit(e);
            }

            @Override
            public void onColumnsChanged(int columns) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setBindingCount(columns);
                inputControlsView.keepInside(e);
                commit(e);
            }

            @Override
            public void onScalePreview(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setScale(percent / 100f);
                inputControlsView.keepInside(e);
                inputControlsView.invalidate();
            }

            @Override
            public void onScaleChanged(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setScale(percent / 100f);
                inputControlsView.keepInside(e);
                commit(e);
                overlay.onCanvasChanged();
            }

            @Override
            public void onOpacityPreview(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setOpacity(percent / 100f);
                inputControlsView.invalidate();
            }

            @Override
            public void onOpacityChanged(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setOpacity(percent / 100f);
                commit(e);
            }

            @Override
            public void onColorSelected(int color) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setCustomColor(color);
                commit(e);
            }

            @Override
            public void onFillColorSelected(int color) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setCustomFillColor(color);
                commit(e);
            }

            @Override
            public void onToggleSwitchChanged(boolean enabled) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setToggleSwitch(enabled);
                commit(e);
            }

            @Override
            public void onMouseMoveModeChanged(boolean enabled) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setMouseMoveMode(enabled);
                commit(e);
            }

            @Override
            public void onDynamicStickChanged(boolean enabled) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setDynamicStick(enabled);
                commit(e);
            }

            @Override
            public void onZoneScalePreview(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setZoneScale(percent / 100f);
                inputControlsView.invalidate();
            }

            @Override
            public void onZoneScaleChanged(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setZoneScale(percent / 100f);
                commit(e);
            }

            @Override
            public void onFollowSpeedChanged(int percent) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setFollowSpeed(percent / 100f);
                commit(e);
            }

            @Override
            public void onSwipeableChanged(boolean enabled) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setSwipeable(enabled);
                commit(e);
            }

            @Override
            public void onTouchThroughChanged(boolean enabled) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setTouchThrough(enabled);
                commit(e);
            }

            @Override
            public void onTextChanged(String text) {
                ControlElement e = target();
                if (e == null) return;
                // Not startEdit(): consecutive keystrokes belong to the same edit.
                beginEdit(e);
                e.setText(text);
                inputControlsView.invalidate();
                refreshElementSettings(e);
                handler.removeCallbacks(textSaveRunnable);
                textSavePending = true;
                handler.postDelayed(textSaveRunnable, TEXT_SAVE_DELAY_MS);
            }

            @Override
            public void onIconSelected(String iconKey) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                applyIconSelection(e, iconKey);
                refreshElementSettings(e);
                endEdit();
            }

            @Override
            public void onIconLongPress(String iconKey) {
                ControlElement e = target();
                if (e == null) return;
                if (iconKey.startsWith(BUILTIN_ICON_PREFIX)
                        && !iconKey.equals(BUILTIN_ICON_PREFIX + NO_ICON_ID)) {
                    flushPendingTextSave();
                    pendingIconElement = e;
                    pendingBuiltinOverrideId = Byte.parseByte(iconKey.substring(BUILTIN_ICON_PREFIX.length()));
                    launchIconPicker();
                }
            }

            @Override
            public void onRemoveIcon() {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                e.setCustomIconPath(null);
                commit(e);
            }

            @Override
            public void onBrowseIcon() {
                ControlElement e = target();
                if (e == null) return;
                flushPendingTextSave();
                pendingIconElement = e;
                pendingBuiltinOverrideId = -1;
                launchIconPicker();
            }

            @Override
            public void onBindingSourceTypeChanged(int bindingIndex, int sourceTypeIndex) {
                ControlElement e = target();
                if (e == null) return;
                startEdit(e);
                Binding[] values = bindingValuesForSourceType(sourceTypeIndex);
                e.setBindingAt(bindingIndex, values.length > 0 ? values[0] : Binding.NONE);
                commit(e);
            }

            @Override
            public void onBindingValueChanged(int bindingIndex, int optionIndex) {
                ControlElement e = target();
                if (e == null) return;
                int sourceTypeIndex = sourceTypeIndexForBinding(e, bindingIndex);
                Binding[] values = bindingValuesForSourceType(sourceTypeIndex);
                Binding binding = (optionIndex >= 0 && optionIndex < values.length) ? values[optionIndex] : Binding.NONE;
                if (binding != e.getBindingAt(bindingIndex)) {
                    startEdit(e);
                    e.setBindingAt(bindingIndex, binding);
                    commit(e);
                } else {
                    refreshElementSettings(e);
                }
            }

            @Override
            public void onDone() {
                // Panel closed: write out any Custom Text still waiting for its debounce.
                flushPendingTextSave();
            }
        };
    }

    private void refreshElementSettings(ControlElement element) {
        if (overlay != null && element != null && element == inputControlsView.getSelectedElement()) {
            overlay.updateSettings(buildElementSettingsModel(element));
        }
    }

    private void launchIconPicker() {
        FilePickerDialog.showImage(
                activity,
                UiStrings.get(R.string.ui_select_image),
                null,
                file -> applyPickedIcon(file));
    }

    private ControlElementSettingsModel buildElementSettingsModel(ControlElement element) {
        ControlElement.Type type = element.getType();
        boolean showShape = type == ControlElement.Type.BUTTON;
        boolean showRange = type == ControlElement.Type.RANGE_BUTTON;
        boolean showToggleSwitch = type == ControlElement.Type.BUTTON;
        boolean showTextAndIcon = type == ControlElement.Type.BUTTON;
        boolean showMouseMoveMode = type == ControlElement.Type.BUTTON;
        boolean showOrientation = type == ControlElement.Type.RANGE_BUTTON;
        boolean showColumns = type == ControlElement.Type.RANGE_BUTTON;
        boolean showSwipeable = type == ControlElement.Type.BUTTON || type == ControlElement.Type.D_PAD;
        boolean showDynamicStick = type == ControlElement.Type.STICK;
        boolean swipeableBlocked = type == ControlElement.Type.BUTTON && (element.isToggleSwitch() || element.isMouseMoveMode());

        ArrayList<Integer> colorList = new ArrayList<>();
        for (int color : PALETTE_COLORS) colorList.add(color);

        String text = element.getText();

        return new ControlElementSettingsModel(
                type.ordinal(),
                Arrays.asList(ControlElement.Type.names()),
                showShape,
                element.getShape().ordinal(),
                Arrays.asList(ControlElement.Shape.names()),
                showRange,
                element.getRange().ordinal(),
                Arrays.asList(ControlElement.Range.names()),
                showOrientation,
                element.getOrientation() == 1,
                showColumns,
                element.getBindingCount(),
                3,
                8,
                Math.round(element.getScale() * 100),
                Math.round(element.getOpacity() * 100),
                colorList,
                element.getCustomColor(),
                element.getCustomFillColor(),
                showToggleSwitch,
                element.isToggleSwitch(),
                showMouseMoveMode,
                element.isMouseMoveMode(),
                showDynamicStick,
                element.getDynamicStickFlag(),
                Math.round(element.getZoneScale() * 100),
                Math.round(element.getFollowSpeed() * 100),
                showSwipeable,
                element.isSwipeable(),
                swipeableBlocked,
                element.isTouchThrough(),
                showTextAndIcon,
                text != null ? text : "",
                buildIconList(element),
                element.getCustomIconPath() != null,
                buildBindingRows(element)
        );
    }

    private List<ControlElementBindingRow> buildBindingRows(ControlElement element) {
        ArrayList<ControlElementBindingRow> rows = new ArrayList<>();
        ControlElement.Type type = element.getType();
        if (type == ControlElement.Type.BUTTON) {
            rows.add(buildBindingRow(element, 0, "Binding"));
            rows.add(buildBindingRow(element, 1, "Secondary Binding"));
        }
        else if (type == ControlElement.Type.D_PAD || type == ControlElement.Type.STICK || type == ControlElement.Type.TRACKPAD) {
            rows.add(buildBindingRow(element, 0, "Up"));
            rows.add(buildBindingRow(element, 1, "Right"));
            rows.add(buildBindingRow(element, 2, "Down"));
            rows.add(buildBindingRow(element, 3, "Left"));
        }
        return rows;
    }

    private ControlElementBindingRow buildBindingRow(ControlElement element, int index, String label) {
        int sourceTypeIndex = sourceTypeIndexForBinding(element, index);
        String[] labels = bindingLabelsForSourceType(sourceTypeIndex);
        Binding[] values = bindingValuesForSourceType(sourceTypeIndex);
        int selectedIndex = Arrays.asList(values).indexOf(element.getBindingAt(index));
        if (selectedIndex < 0) selectedIndex = 0;
        return new ControlElementBindingRow(label, sourceTypeIndex, Arrays.asList(labels), selectedIndex);
    }

    private int sourceTypeIndexForBinding(ControlElement element, int bindingIndex) {
        Binding binding = element.getBindingAt(bindingIndex);
        if (binding.isKeyboard()) return 0;
        if (binding.isMouse()) return 1;
        return 2;
    }

    private Binding[] bindingValuesForSourceType(int sourceTypeIndex) {
        switch (sourceTypeIndex) {
            case 0: return Binding.keyboardBindingValues();
            case 1: return Binding.mouseBindingValues();
            default: return Binding.gamepadBindingValues();
        }
    }

    private String[] bindingLabelsForSourceType(int sourceTypeIndex) {
        switch (sourceTypeIndex) {
            case 0: return Binding.keyboardBindingLabels();
            case 1: return Binding.mouseBindingLabels();
            default: return Binding.gamepadBindingLabels();
        }
    }

    private void applyIconSelection(ControlElement element, String iconKey) {
        if (iconKey.startsWith(CUSTOM_ICON_PREFIX)) {
            element.setCustomIconPath(iconKey.substring(CUSTOM_ICON_PREFIX.length()));
            element.setIconId(0);
        }
        else if (iconKey.startsWith(BUILTIN_ICON_PREFIX)) {
            element.setCustomIconPath(null);
            element.setIconId(Byte.parseByte(iconKey.substring(BUILTIN_ICON_PREFIX.length())));
        }
        profile.save();
        inputControlsView.invalidate();
    }

    private static final class CachedIcon {
        final String key;
        final Bitmap bitmap;
        final ControlElementIconTint tint;
        final boolean dimmed;
        final boolean longPressable;
        final String customPath;  // non-null for custom icons
        final byte builtinId;     // for built-ins

        CachedIcon(String key, Bitmap bitmap, ControlElementIconTint tint, boolean dimmed, boolean longPressable, String customPath, byte builtinId) {
            this.key = key;
            this.bitmap = bitmap;
            this.tint = tint;
            this.dimmed = dimmed;
            this.longPressable = longPressable;
            this.customPath = customPath;
            this.builtinId = builtinId;
        }
    }

    private List<CachedIcon> getIconCache() {
        if (iconCache == null) iconCache = loadIconCache();
        return iconCache;
    }

    // Only the per-element "selected" flag is computed here; bitmaps come from the cache, so
    // refreshing the panel (every edit, every re-target) no longer decodes every PNG again.
    private List<ControlElementIcon> buildIconList(ControlElement element) {
        ArrayList<ControlElementIcon> icons = new ArrayList<>();
        String currentPath = element.getCustomIconPath();
        byte selectedId = element.getIconId();
        for (CachedIcon icon : getIconCache()) {
            boolean selected = icon.customPath != null
                    ? icon.customPath.equals(currentPath)
                    : icon.builtinId == selectedId && currentPath == null;
            icons.add(new ControlElementIcon(icon.key, icon.bitmap, selected, icon.tint, icon.dimmed, icon.longPressable));
        }
        return icons;
    }

    private List<CachedIcon> loadIconCache() {
        ArrayList<CachedIcon> icons = new ArrayList<>();

        File iconsDir = getCustomIconsDir();
        if (iconsDir.exists()) {
            File[] files = iconsDir.listFiles((dir, name) ->
                name.toLowerCase().endsWith(".png") && !name.startsWith("override_"));
            if (files != null) {
                Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
                for (File file : files) {
                    Bitmap bmp = loadAndScaleBitmap(file.getAbsolutePath());
                    if (bmp == null) continue;
                    String filePath = file.getAbsolutePath();
                    ControlElementIconTint tint = isDarkBitmap(bmp) ? ControlElementIconTint.INVERT : ControlElementIconTint.NONE;
                    icons.add(new CachedIcon(CUSTOM_ICON_PREFIX + filePath, bmp, tint, false, false, filePath, (byte) 0));
                }
            }
        }

        byte[] iconIds = new byte[0];
        try {
            String[] filenames = activity.getAssets().list("inputcontrols/icons/");
            iconIds = new byte[filenames.length];
            for (int i = 0; i < filenames.length; i++) {
                iconIds[i] = Byte.parseByte(FileUtils.getBasename(filenames[i]));
            }
        } catch (IOException e) {}

        Arrays.sort(iconIds);

        for (final byte id : iconIds) {
            File overrideFile = getBuiltinOverridePath(id);
            Bitmap bmp = null;
            if (id != NO_ICON_ID && overrideFile.exists()) {
                bmp = loadAndScaleBitmap(overrideFile.getAbsolutePath());
                if (bmp == null) Log.w("Icons", "Override exists but failed to decode: " + overrideFile.getName());
            }
            if (bmp == null) {
                try (InputStream is = activity.getAssets().open("inputcontrols/icons/" + id + ".png")) {
                    bmp = BitmapFactory.decodeStream(is);
                    if (bmp == null) {
                        Log.w("Icons", "Built-in icon " + id + " failed to decode (empty or invalid PNG)");
                        continue;
                    }
                } catch (IOException e) {
                    Log.w("Icons", "Built-in icon " + id + " not found in assets: " + e.getMessage());
                    continue;
                }
            }

            if (id == NO_ICON_ID) {
                // "No icon": the button shows its text label. First tile of the strip, and not
                // replaceable with a picture (it is never drawn, so a replacement would do nothing).
                icons.add(0, new CachedIcon(BUILTIN_ICON_PREFIX + id, bmp, ControlElementIconTint.BLUE, false, false, null, id));
                continue;
            }
            boolean hasOverride = overrideFile.exists();
            icons.add(new CachedIcon(BUILTIN_ICON_PREFIX + id, bmp, ControlElementIconTint.BLUE, hasOverride, true, null, id));
        }

        return icons;
    }

    private static final int[] PALETTE_COLORS = {
        0, 0xffffffff, 0xffdddddd, 0xffaaaaaa, 0xff777777, 0xff444444, 0xff222222, 0xff000000,
        0xffff3b30, 0xffff6961, 0xffff453a, 0xffcc0000, 0xff800000, 0xff4d0000, 0xffff8080, 0xffffb3b3,
        0xffff9500, 0xffff6000, 0xfffe9f0d, 0xffffcc00, 0xffffd60a, 0xffffea00, 0xffffb347, 0xffffdca5,
        0xff34c759, 0xff30d158, 0xff4cd964, 0xff00b050, 0xff2e8b57, 0xff006400, 0xffa8e6cf, 0xffd4edda,
        0xff5ac8fa, 0xff32ade6, 0xff00b4d8, 0xff0096c7, 0xff00758a, 0xff004c5a, 0xffb2ebf2, 0xffe0f7fa,
        0xff007aff, 0xff0a84ff, 0xff2184ff, 0xff1a56db, 0xff003f8f, 0xff001a66, 0xffbed6f8, 0xffdce9ff,
        0xffaf52de, 0xffbf5af2, 0xff9b59b6, 0xff6e3fa3, 0xff4a0e8f, 0xff2d0066, 0xffd7b4f3, 0xffede0f8,
        0xffff2d92, 0xffff375f, 0xffff6ab0, 0xffe91e8c, 0xffad1457, 0xff6a0032, 0xffffb3d9, 0xffffdcef,
    };

    private Bitmap loadAndScaleBitmap(String path) {
        final int MAX_DIM = 256;
        Bitmap bmp = null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                Log.w("Icons", "Cannot decode dimensions of " + path + " — file may be empty, corrupt, or not a supported image format");
                return null;
            }
            if (opts.outWidth <= MAX_DIM && opts.outHeight <= MAX_DIM) {
                bmp = BitmapFactory.decodeFile(path);
            } else {
                int sampleSize = 1;
                int w = opts.outWidth, h = opts.outHeight;
                while (w / 2 >= MAX_DIM || h / 2 >= MAX_DIM) { sampleSize *= 2; w /= 2; h /= 2; }
                opts = new BitmapFactory.Options();
                opts.inSampleSize = sampleSize;
                Bitmap sampled = BitmapFactory.decodeFile(path, opts);
                if (sampled == null) {
                    Log.w("Icons", "Failed to decode " + path + " even with sample size " + sampleSize);
                    return null;
                }
                float scale = Math.min((float) MAX_DIM / sampled.getWidth(), (float) MAX_DIM / sampled.getHeight());
                bmp = Bitmap.createScaledBitmap(sampled, (int)(sampled.getWidth() * scale), (int)(sampled.getHeight() * scale), true);
                if (!sampled.isRecycled()) sampled.recycle();
                Log.i("Icons", "Auto-scaled " + new File(path).getName() +
                    " from " + opts.outWidth + "x" + opts.outHeight + " to " + bmp.getWidth() + "x" + bmp.getHeight());
            }
        } catch (Exception e) {
            Log.e("Icons", "Exception loading " + path + ": " + e.getMessage());
        }
        if (bmp == null) Log.w("Icons", "Final decode returned null for " + path);
        return bmp;
    }

    private boolean isDarkBitmap(Bitmap bmp) {
        int step = Math.max(1, Math.min(bmp.getWidth(), bmp.getHeight()) / 16);
        long totalLuminance = 0;
        int count = 0;
        for (int y = 0; y < bmp.getHeight(); y += step) {
            for (int x = 0; x < bmp.getWidth(); x += step) {
                int pixel = bmp.getPixel(x, y);
                int alpha = (pixel >> 24) & 0xff;
                if (alpha > 32) {
                    int r = (pixel >> 16) & 0xff;
                    int g = (pixel >> 8) & 0xff;
                    int b = pixel & 0xff;
                    totalLuminance += (r * 299L + g * 587L + b * 114L) / 1000L;
                    count++;
                }
            }
        }
        return count > 0 && (totalLuminance / count) < 50;
    }

    // An image picked in the app's own picker becomes the icon of the element chosen in
    // onBrowseIcon / onIconLongPress (or the override of a built-in icon).
    private void applyPickedIcon(File picked) {
        try {
            File iconsDir = getCustomIconsDir();
            if (!iconsDir.exists()) iconsDir.mkdirs();

            File dest;
            if (pendingBuiltinOverrideId >= 0) {
                dest = getBuiltinOverridePath(pendingBuiltinOverrideId);
                pendingBuiltinOverrideId = -1;
            } else {
                dest = new File(iconsDir, "icon_" + System.currentTimeMillis() + ".png");
            }

            try (InputStream in = new java.io.FileInputStream(picked);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(dest)) {
                byte[] buf = new byte[4096];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            }

            Bitmap loaded = loadAndScaleBitmap(dest.getAbsolutePath());
            if (loaded == null) {
                dest.delete();
                Log.w("Icons", "Picked file is not a valid image or could not be decoded: " + picked);
                WinToast.show(activity, UiStrings.get(R.string.ui_unable_to_set_icon), Toast.LENGTH_SHORT);
                pendingIconElement = null;
                return;
            }
            if (loaded.getWidth() != -1) {
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(dest)) {
                    loaded.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            }
            loaded.recycle();

            inputControlsView.invalidateIconCache();
            iconCache = null;

            if (pendingIconElement != null) {
                startEdit(pendingIconElement);
                pendingIconElement.setCustomIconPath(dest.getAbsolutePath());
                pendingIconElement.setIconId(0);
                profile.save();
                inputControlsView.invalidate();
                refreshElementSettings(pendingIconElement);
                endEdit();
                pendingIconElement = null;
            }
        } catch (Exception e) {
            Log.e("Icons", "Error saving picked icon: " + e.getMessage());
            pendingIconElement = null;
            pendingBuiltinOverrideId = -1;
            WinToast.show(activity, UiStrings.get(R.string.ui_unable_to_set_icon), Toast.LENGTH_SHORT);
        }
    }
}
