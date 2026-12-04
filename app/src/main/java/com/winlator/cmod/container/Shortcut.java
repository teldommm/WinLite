package com.winlator.cmod.container;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Environment;
import android.util.Log;

import com.winlator.cmod.core.ContainerSessionGate;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.StringUtils;
import com.winlator.cmod.xserver.SurfaceFormat;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Shortcut {
    public final Container container;
    public final String name;
    public String path;
    public Bitmap icon;
    public final File file;
    public File iconFile;
    public final String wmClass;
    private final JSONObject extraData = new JSONObject();
    private Bitmap coverArt;
    private String customCoverArtPath;

    private static final String COVER_ART_DIR = "app_data/cover_arts/";
    private static final Pattern INLINE_EXEC_ARGS = Pattern.compile(
            "(?i)^(?:\"[^\"]+\"|[^\"].*\\.(?:exe|lnk|bat|cmd|msi))(\\s+.+)$");

    public Shortcut(Container container, File file) {
        this.container = container;
        this.file = file;

        String execArgs = "";
        Bitmap icon = null;
        File iconFile = null;
        String wmClass = "";

        File[] iconDirs = {container.getIconsDir(64), container.getIconsDir(48), container.getIconsDir(32), container.getIconsDir(16)};
        String section = "";

        int index;
        for (String line : FileUtils.readLines(file)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[")) {
                section = line.substring(1, line.indexOf("]"));
            }
            else {
                index = line.indexOf("=");
                if (index == -1) continue;
                String key = line.substring(0, index);
                String value = line.substring(index+1);

                if (section.equals("Desktop Entry")) {
                    if (key.equals("Exec")) execArgs = value;
                    if (key.equals("Icon")) {
                        for (File iconDir : iconDirs) {
                            File potentialIcon = new File(iconDir, value+".png");
                            if (!potentialIcon.exists()) potentialIcon = new File(iconDir, value+".ico");

                            if (potentialIcon.isFile()){
                                icon = BitmapFactory.decodeFile(potentialIcon.getPath());
                                iconFile = potentialIcon;
                                break;
                            }
                        }
                    }
                    if (key.equals("StartupWMClass")) wmClass = value;
                }
                else if (section.equals("Extra Data")) {
                    try {
                        extraData.put(key, value);
                    }
                    catch (JSONException e) {}
                }
            }
        }

        try {
            File externalStorage = Environment.getExternalStorageDirectory();
            File customIconsDir = new File(externalStorage, "Winlator/icons");
            String baseName = FileUtils.getBasename(file.getPath());
            File customIcon = new File(customIconsDir, baseName + ".png");

            if (customIcon.exists()) {
                Bitmap customBitmap = BitmapFactory.decodeFile(customIcon.getAbsolutePath());
                if (customBitmap != null) {
                    icon = customBitmap;
                    iconFile = customIcon;
                }
            }

            // The icon the user picked themselves (NAME.user.png) is the one shown; iconFile keeps
            // pointing at the extracted icon, which is what gets copied along with the shortcut.
            File userIcon = new File(customIconsDir, baseName + ".user.png");
            if (userIcon.isFile() && userIcon.length() > 0) {
                Bitmap userBitmap = BitmapFactory.decodeFile(userIcon.getAbsolutePath());
                if (userBitmap != null) icon = userBitmap;
            }
        } catch (Exception e) {}

        this.name = FileUtils.getBasename(file.getPath());

        this.icon = icon;
        this.iconFile = iconFile;

        int wineCommandEnd = wineCommandEnd(execArgs);
        this.path = wineCommandEnd != 0 ? StringUtils.unescape(execArgs.substring(wineCommandEnd)) : execArgs;

        this.wmClass = wmClass;

        this.customCoverArtPath = getExtra("customCoverArtPath");
        loadCoverArt();
        Container.checkObsoleteOrMissingProperties(extraData);
    }

    private static int wineCommandEnd(String command) {
        if (command.startsWith("wine ")) return 5;
        int offset = command.indexOf(" wine ");
        if (offset == -1) offset = command.indexOf("/wine ");
        return offset == -1 ? 0 : offset + 6;
    }

    /** Changes the launch target on disk and in this instance. The caller holds the edit lease. */
    public boolean setExecutablePath(String executable) {
        if (!file.isFile() || !file.getName().endsWith(".desktop") ||
                executable.indexOf('"') >= 0 || executable.indexOf('\r') >= 0 || executable.indexOf('\n') >= 0) {
            return false;
        }

        File staged = null;
        try {
            List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            int desktop = -1;
            int exec = -1;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.equals("[Desktop Entry]")) desktop = i;
                else if (desktop >= 0 && line.startsWith("[")) break;
                else if (desktop >= 0 && line.startsWith("Exec=")) exec = i;
            }
            if (desktop == -1) return false;

            String oldCommand = exec < 0 ? "" : lines.get(exec).trim().substring(5);
            int wineCommandEnd = wineCommandEnd(oldCommand);
            String prefix = wineCommandEnd == 0 ? "wine " : oldCommand.substring(0, wineCommandEnd);
            Matcher oldTarget = INLINE_EXEC_ARGS.matcher(oldCommand.substring(wineCommandEnd));
            String arguments = oldTarget.matches() ? oldTarget.group(1) : "";
            String encodedPath = "\"" + executable.replace("\\", "\\\\\\\\") + "\"";
            String entry = "Exec=" + prefix + encodedPath + arguments;
            if (exec < 0) lines.add(desktop + 1, entry);
            else lines.set(exec, entry);

            staged = File.createTempFile("shortcut-exe-", ".tmp", file.getAbsoluteFile().getParentFile());
            Files.write(staged.toPath(), lines, StandardCharsets.UTF_8);
            Files.move(staged.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            path = StringUtils.unescape(encodedPath + arguments);
            return true;
        } catch (IOException e) {
            Log.w("Shortcut", "Could not update executable", e);
            return false;
        } finally {
            if (staged != null) staged.delete();
        }
    }

    private void loadCoverArt() {
        if (customCoverArtPath != null && !customCoverArtPath.isEmpty()) {
            File customCoverArtFile = new File(customCoverArtPath);
            if (customCoverArtFile.isFile()) {
                this.coverArt = BitmapFactory.decodeFile(customCoverArtFile.getPath());
                return;
            }
        }
        File defaultCoverArtFile = new File(COVER_ART_DIR, this.name + ".png");
        if (defaultCoverArtFile.isFile()) {
            this.coverArt = BitmapFactory.decodeFile(defaultCoverArtFile.getPath());
        }
    }

    public String getExtra(String name) { return getExtra(name, ""); }

    public String getExtra(String name, String fallback) {
        try { return extraData.has(name) ? extraData.getString(name) : fallback; }
        catch (JSONException e) { return fallback; }
    }

    public void putExtra(String name, String value) {
        try {
            if (value != null) {
                extraData.put(name, value);
            }
            else extraData.remove(name);
        }
        catch (JSONException e) {}
    }

    // Environment variables of a shortcut: once the shortcut has its own list ("envVars" extra,
    // possibly empty), it fully replaces the container's one at launch. Without it the shortcut
    // simply uses the container's variables.
    public boolean hasOwnEnvVars() {
        return extraData.has("envVars");
    }

    public String getEffectiveEnvVars() {
        return getEffectiveEnvVars(container);
    }

    /** @param base the container the shortcut is actually launched with (may differ from {@link #container}). */
    public String getEffectiveEnvVars(Container base) {
        if (hasOwnEnvVars()) return getExtra("envVars");
        return (base != null ? base : container).getEnvVars();
    }

    public void setOwnEnvVars(String envVars) {
        putExtra("envVars", envVars != null ? envVars : "");
    }

    /** Drops the shortcut's own list: it follows the container's variables again. */
    public void resetEnvVarsToContainer() {
        putExtra("envVars", null);
    }

    public void saveData() {
        if (!file.getName().endsWith(".desktop")) return;

        StringBuilder content = new StringBuilder("[Desktop Entry]\n");
        String containerId = null;
        boolean inExtraData = false;
        for (String line : FileUtils.readLines(file)) {
            if (line.startsWith("container_id:")) {
                if (containerId == null) containerId = line;
            } else if (line.trim().equals("[Extra Data]")) {
                inExtraData = true;
            } else if (!inExtraData && !line.trim().equals("[Desktop Entry]") && !line.isEmpty()) {
                content.append(line).append('\n');
            }
        }
        if (extraData.length() > 0) {
            content.append("\n[Extra Data]\n");
            Iterator<String> keys = extraData.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                try {
                    String value = extraData.getString(key);
                    content.append(key).append('=').append(value).append('\n');
                } catch (JSONException ignored) {}
            }
        }
        if (containerId != null) content.append(containerId).append('\n');
        FileUtils.writeString(file, content.toString());
    }

    public void genUUID() {
        if (getExtra("uuid").equals("")) {
            putExtra("uuid", UUID.randomUUID().toString());
            saveData();
        }
    }

    public File getPipelineCacheDir() {
        return pipelineCacheDir(container, file);
    }

    private static File pipelineCacheDir(Container owner, File shortcutFile) {
        if (!shortcutFile.getName().endsWith(".desktop")) return null;
        try {
            File desktop = owner.getDesktopDir().getCanonicalFile();
            if (!desktop.equals(shortcutFile.getAbsoluteFile().getParentFile().getCanonicalFile())) return null;

            String key = UUID.nameUUIDFromBytes(shortcutFile.getName().getBytes(StandardCharsets.UTF_8)).toString();
            return owner.getWrapperPipelineCacheDir(key);
        } catch (IOException e) {
            Log.w("Shortcut", "Could not resolve wrapper pipeline cache directory", e);
            return null;
        }
    }

    /** The caller must hold the container's edit lease. */
    public boolean deleteFileAndPipelineCache() {
        return delete(false);
    }

    private boolean delete(boolean removeLaunchers) {
        if (!file.delete()) return false;
        if (removeLaunchers) deleteCompanionLaunchers();
        File cache = getPipelineCacheDir();
        if (cache != null && Files.exists(cache.toPath(), LinkOption.NOFOLLOW_LINKS) && !FileUtils.delete(cache)) {
            Log.w("Shortcut", "Could not delete wrapper pipeline cache " + cache);
        }
        return true;
    }

    public boolean deleteFromLibrary() {
        if (!ContainerSessionGate.edit(container.id)) return false;
        try {
            return delete(true);
        } finally {
            ContainerSessionGate.edited(container.id);
        }
    }

    private void deleteCompanionLaunchers() {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return;
        String base = name.substring(0, dot);
        new File(file.getParentFile(), base + ".lnk").delete();
        new File(file.getParentFile(), base + ".bat").delete();
    }

    public void movePipelineCache(Container target, File targetFile) {
        File source = getPipelineCacheDir();
        File destination = pipelineCacheDir(target, targetFile);
        if (source == null || destination == null || !source.isDirectory()) return;
        try {
            Files.createDirectories(destination.getParentFile().toPath());
            Files.move(source.toPath(), destination.toPath());
        } catch (IOException e) {
            Log.w("Shortcut", "Could not move wrapper pipeline cache " + source, e);
        }
    }

    /**
     * Moves the shortcut to another container (the shortcut settings' container switch): the copy
     * is written first, the old .desktop and its .lnk/.bat go only once it is there. Everything in
     * the .desktop moves with it (settings, uuid, save profile id). Returns the new .desktop, or
     * null if target is this container, already has a shortcut with this name, or the copy failed.
     */
    public File moveToContainer(Container target) {
        if (target == null || target.id == container.id) return null;
        File dst = new File(target.getDesktopDir(), file.getName());
        if (dst.exists()) return null;
        File desktopDir = target.getDesktopDir();
        if (!desktopDir.isDirectory()) desktopDir.mkdirs();
        if (!cloneToContainer(target) || !dst.isFile()) return null;
        // The .lnk goes too: a .lnk without its .desktop is turned back into a shortcut on load.
        deleteCompanionLaunchers();
        if (file.delete()) movePipelineCache(target, dst);
        else Log.w("Shortcut", "Moved, but could not delete the old shortcut " + file);
        return dst;
    }

    public boolean cloneToContainer(Container newContainer) {
        try {
            // The copy carries the same save profile id, so the game keeps its saves in the other container.
            SaveProfiles.ensureId(this);
            File newShortcutFile = new File(newContainer.getDesktopDir(), this.file.getName());
            ArrayList<String> lines = FileUtils.readLines(this.file);
            StringBuilder updatedContent = new StringBuilder();
            boolean containerIdFound = false;

            for (String line : lines) {
                if (line.startsWith("container_id:")) {
                    updatedContent.append("container_id:").append(newContainer.id).append("\n");
                    containerIdFound = true;
                } else {
                    updatedContent.append(line).append("\n");
                }
            }

            if (!containerIdFound) {
                updatedContent.append("container_id:").append(newContainer.id).append("\n");
            }

            FileUtils.writeString(newShortcutFile, updatedContent.toString());

            if (this.iconFile != null && this.iconFile.isFile()) {
                File newIconFile = new File(newContainer.getIconsDir(64), this.iconFile.getName());
                FileUtils.copy(this.iconFile, newIconFile);
            }

            return true;
        } catch (Exception e) {
            Log.e("Shortcut", "Failed to clone shortcut to new container", e);
            return false;
        }
    }

    public String getExecutable() {
        String exe = "";
        try {
            List<String> lines = Files.readAllLines(file.toPath());
            for (String line : lines) {
                if (line.startsWith("Exec")) {
                    exe = line.substring(line.lastIndexOf("\\") + 1, line.length()).replaceAll("\\s+$", "");
                    break;
                }
            }
        }
        catch (IOException e) {
            throw new RuntimeException(e);
        }

        return exe;
    }

    /** Pixel order of the X server's buffers for this shortcut (the container's when it has none). */
    public SurfaceFormat getSurfaceFormat() {
        String v = getExtra("surfaceFormat", null);
        if (v == null || v.isEmpty()) return container.getSurfaceFormat();
        return SurfaceFormat.fromId(v);
    }
    public void setSurfaceFormat(SurfaceFormat format) {
        putExtra("surfaceFormat", (format != null ? format : SurfaceFormat.DEFAULT).id);
    }

    /** UBWC-compressed swapchain buffers (the container's setting when the shortcut has none). */
    public boolean isSurfaceUbwc() {
        String v = getExtra("surfaceUbwc", null);
        if (v == null || v.isEmpty()) return container.isSurfaceUbwc();
        return "1".equals(v);
    }
    public void setSurfaceUbwc(boolean enabled) {
        putExtra("surfaceUbwc", enabled ? "1" : "0");
    }

    public boolean isPerfHintEnabled() {
        return "1".equals(getExtra("perfHint", "0"));
    }

    public void setPerfHintEnabled(boolean enabled) {
        putExtra("perfHint", enabled ? "1" : "0");
    }

    public int getDisplayMode() {
        String mode = getExtra("displayMode");
        if (mode.length() == 1) {
            int value = mode.charAt(0) - '0';
            if (value >= Container.DISPLAY_MODE_ASPECT_FIT && value <= Container.DISPLAY_MODE_INTEGER_SCALING) {
                return value;
            }
        }

        String legacy = getExtra("fullscreenStretched");
        if ("1".equals(legacy)) return Container.DISPLAY_MODE_FULLSCREEN;
        if ("0".equals(legacy)) return Container.DISPLAY_MODE_ASPECT_FIT;
        return container.getDisplayMode();
    }

    public void setDisplayMode(int value) {
        putExtra("displayMode", Integer.toString(value));
        putExtra("fullscreenStretched", value == Container.DISPLAY_MODE_FULLSCREEN ? "1" : "0");
    }

    public String getRendererPresentMode() {
        String v = getExtra("rendererPresentMode", null);
        return v != null && !v.isEmpty() ? v : container.getRendererPresentMode();
    }
    public void setRendererPresentMode(String v) { putExtra("rendererPresentMode", v != null ? v : "fifo"); }

    public boolean getRendererSwapRB() {
        String value = getExtra("rendererSwapRB", null);
        return value != null ? "1".equals(value) : container.getRendererSwapRB();
    }

    public void setRendererSwapRB(boolean enabled) { putExtra("rendererSwapRB", enabled ? "1" : "0"); }

    public String getRendererDriverId() {
        String v = getExtra("rendererDriverId", null);
        return v != null ? v : container.getRendererDriverId();
    }
    public void setRendererDriverId(String v) { putExtra("rendererDriverId", v != null ? v : ""); }

    public int getRendererFilterMode() {
        String v = getExtra("rendererFilterMode", null);
        try { return v != null && !v.isEmpty() ? Integer.parseInt(v) : container.getRendererFilterMode(); }
        catch (NumberFormatException e) { return 0; }
    }
    public void setRendererFilterMode(int v) { putExtra("rendererFilterMode", String.valueOf(v)); }
}
