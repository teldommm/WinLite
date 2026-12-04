package com.winlator.cmod.container;

import android.os.Environment;
import android.util.Log;

import com.winlator.cmod.box64.Box64Preset;
import com.winlator.cmod.core.DefaultVersion;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.KeyValueSet;
import com.winlator.cmod.core.WineInfo;
import com.winlator.cmod.core.WineThemeManager;
import com.winlator.cmod.directaudio.DirectAudioDriver;
import com.winlator.cmod.fexcore.FEXCorePreset;
import com.winlator.cmod.winhandler.WinHandler;
import com.winlator.cmod.xserver.SurfaceFormat;
import com.winlator.cmod.xenvironment.ImageFs;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.Iterator;

public class Container {
    public static final String DEFAULT_ENV_VARS = "ZINK_DESCRIPTORS=lazy ZINK_DEBUG=compact MESA_SHADER_CACHE_DISABLE=false MESA_SHADER_CACHE_MAX_SIZE=512MB WRAPPER_PIPELINE_CACHE=0 WRAPPER_PIPELINE_CACHE_MAX_SIZE=512MB mesa_glthread=true WINEESYNC=1 TU_DEBUG=noconform VKD3D_SHADER_MODEL=6_6";
    public static final String DEFAULT_SCREEN_SIZE = "1280x720";

    /**
     * Screen size for a NEW container on this device, chosen to fill the panel's shape instead of always
     * letterboxing to 16:9. Panels at 16:9 or wider keep {@link #DEFAULT_SCREEN_SIZE} (a wider guest desktop
     * only costs pixels, most games are 16:9). 16:10 and 3:2 panels get 1280x800; 4:3 and squarer ones
     * (Retroid Pocket Nova/Classic/Mini, foldable inner screens) get 1280x960. Existing containers are
     * never touched.
     */
    public static String defaultScreenSizeFor(android.content.Context context) {
        if (context == null) return DEFAULT_SCREEN_SIZE;
        try {
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager)
                    context.getSystemService(android.content.Context.DISPLAY_SERVICE);
            android.view.Display display = dm != null
                    ? dm.getDisplay(android.view.Display.DEFAULT_DISPLAY) : null;
            if (display == null) return DEFAULT_SCREEN_SIZE;
            android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
            display.getRealMetrics(metrics);
            return defaultScreenSizeForPanel(metrics.widthPixels, metrics.heightPixels);
        } catch (Throwable t) {
            return DEFAULT_SCREEN_SIZE;
        }
    }

    /** The orientation does not matter: only the long/short side ratio of the panel is used. */
    public static String defaultScreenSizeForPanel(int width, int height) {
        if (width <= 0 || height <= 0) return DEFAULT_SCREEN_SIZE;
        float ratio = (float) Math.max(width, height) / Math.min(width, height);
        if (ratio < 1.467f) return "1280x960";  // 4:3 and squarer (halfway between 4:3 and 16:10)
        if (ratio < 1.689f) return "1280x800";  // 16:10 and 3:2 (halfway between 16:10 and 16:9)
        return DEFAULT_SCREEN_SIZE;             // 16:9 and wider
    }
    public static final String DEFAULT_GRAPHICS_DRIVER = "wrapper";
    public static final String AUDIO_ALSA_OBOE = "alsa-oboe";
    public static final String AUDIO_PULSE_OBOE = "pulseaudio-oboe";
    public static final String DEFAULT_AUDIO_DRIVER = AUDIO_ALSA_OBOE;
    public static final String DEFAULT_EMULATOR = "FEXCore";
    public static final String EXTRA_EMULATOR64 = "emulator64";
    public static final String EMULATOR64_BOX64EC = "Box64EC";
    public static final String DEFAULT_DXWRAPPER = "dxvk+vkd3d";
    public static final String DEFAULT_DXWRAPPERCONFIG = "version=" + DefaultVersion.DXVK + ",framerate=0,maxFrameLatency=1,async=0,asyncCache=0" + ",vkd3dVersion=" + DefaultVersion.VKD3D + ",vkd3dLevel=12_1" + ",ddrawrapper=" + Container.DEFAULT_DDRAWRAPPER + ",csmt=3" + ",videoMemorySize=2048" + ",strict_shader_math=1" + ",OffscreenRenderingMode=fbo" + ",renderer=gl";
    public static final String DEFAULT_GRAPHICSDRIVERCONFIG =
            "vulkanVersion=1.3" + ";version=" + ";blacklistedExtensions=" + ";maxDeviceMemory=0" + ";memoryBudgetMode=off" + ";presentMode=mailbox" + ";disablePresentWait=0" + ";resourceType=auto" + ";bcnEmulation=auto" + ";bcnEmulationType=compute" + ";bcnEmulationCache=0";
    public static final String DEFAULT_DDRAWRAPPER = "none";
    public static final String DEFAULT_WINCOMPONENTS = "direct3d=1,directsound=0,directmusic=0,directshow=0,directplay=0,xaudio=0,vcrun2010=1";
    public static final String FALLBACK_WINCOMPONENTS = "direct3d=1,directsound=1,directmusic=1,directshow=1,directplay=1,xaudio=1,vcrun2010=1";
    public static final String DEFAULT_DRIVES = "F:"+Environment.getExternalStorageDirectory().getAbsolutePath()+"D:"+Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    public static final byte STARTUP_SELECTION_NORMAL = 0;
    public static final byte STARTUP_SELECTION_ESSENTIAL = 1;
    public static final byte STARTUP_SELECTION_AGGRESSIVE = 2;
    public static final byte MAX_DRIVE_LETTERS = 26;
    public final int id;
    private String name;
    private String screenSize = DEFAULT_SCREEN_SIZE;
    private String envVars = DEFAULT_ENV_VARS;
    private String graphicsDriver = DEFAULT_GRAPHICS_DRIVER;
    private String graphicsDriverConfig = DEFAULT_GRAPHICSDRIVERCONFIG;
    private String dxwrapper = DEFAULT_DXWRAPPER;
    private String dxwrapperConfig = "";
    private String wincomponents = DEFAULT_WINCOMPONENTS;
    private String audioDriver = DEFAULT_AUDIO_DRIVER;
    private String drives = DEFAULT_DRIVES;
    private String wineVersion = WineInfo.MAIN_WINE_VERSION.identifier();
    private boolean showFPS;
    private String rendererPresentMode = "fifo";
    private boolean rendererSwapRB;
    private String rendererDriverId = "system";
    private int rendererFilterMode = 0;
    public static final int DISPLAY_MODE_ASPECT_FIT = 0;
    public static final int DISPLAY_MODE_FULLSCREEN = 1;
    public static final int DISPLAY_MODE_SOFT_STRETCH = 2;
    public static final int DISPLAY_MODE_INTEGER_SCALING = 3;

    private int displayMode = DISPLAY_MODE_ASPECT_FIT;
    private byte startupSelection = STARTUP_SELECTION_ESSENTIAL;
    private String cpuList;
    private String cpuListWoW64;
    private boolean syncCpuTopology = false;
    private String desktopTheme = WineThemeManager.DEFAULT_DESKTOP_THEME;
    private String fexcoreVersion;
    private String fexcorePreset = FEXCorePreset.INTERMEDIATE;
    // Force SSBS (arm64ec only, on by default): WINE_FORCE_SSBS=1 for layers carrying the ntdll fix plus
    // libssbs.so preloaded for layers that predate it. Always serialized so an "off" survives a reload.
    private boolean forceSsbs = true;
    private String box64Preset = Box64Preset.COMPATIBILITY;
    private File rootDir;
    private JSONObject extraData;
    private String midiSoundFont = "";
    private int inputType = WinHandler.DEFAULT_INPUT_TYPE;
    private String lc_all = "";
    private String box64Version;
    private String emulator;
    private boolean exclusiveXInput = true;
    private ContainerManager containerManager;



    public Container(int id) {
        this.id = id;
        this.name = "Container-"+id;
    }

    public Container(int id, ContainerManager containerManager) {
        this.id = id;
        this.name = "Container-"+id;
        this.containerManager = containerManager;
    }

    public ContainerManager getManager() {
        return containerManager;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getScreenSize() {
        return screenSize;
    }

    public void setScreenSize(String screenSize) {
        this.screenSize = screenSize;
    }

    public String getEnvVars() {
        return envVars;
    }

    public void setEnvVars(String envVars) {
        this.envVars = envVars != null ? envVars : "";
    }

    public String getGraphicsDriver() {
        return graphicsDriver;
    }

    public void setGraphicsDriver(String graphicsDriver) {
        this.graphicsDriver = graphicsDriver;
    }

    public String getGraphicsDriverConfig() {
        return this.graphicsDriverConfig;
    }

    public void setGraphicsDriverConfig(String graphicsDriverConfig) {
        this.graphicsDriverConfig = graphicsDriverConfig;
    }

    public String getRendererPresentMode() { return rendererPresentMode; }
    public void setRendererPresentMode(String v) { this.rendererPresentMode = v != null ? v : "fifo"; }
    public boolean getRendererSwapRB() { return rendererSwapRB; }
    public void setRendererSwapRB(boolean value) { rendererSwapRB = value; }
    public String getRendererDriverId() { return rendererDriverId; }
    public void setRendererDriverId(String v) { this.rendererDriverId = v != null ? v : ""; }
    public int getRendererFilterMode() { return rendererFilterMode; }
    public void setRendererFilterMode(int v) { this.rendererFilterMode = v; }

    /** Pixel order of the X server's buffers for this container (RGBA unless BGRA was chosen). */
    public SurfaceFormat getSurfaceFormat() {
        return SurfaceFormat.fromId(getExtra("surfaceFormat", null));
    }
    public void setSurfaceFormat(SurfaceFormat format) {
        putExtra("surfaceFormat", (format != null ? format : SurfaceFormat.DEFAULT).id);
    }

    /** UBWC-compressed swapchain buffers (proprietary Adreno, RGBA only). Off by default. */
    public boolean isSurfaceUbwc() {
        return "1".equals(getExtra("surfaceUbwc", "0"));
    }
    public void setSurfaceUbwc(boolean enabled) {
        putExtra("surfaceUbwc", enabled ? "1" : "0");
    }

    /** Android PerformanceHint session on the renderer thread (power-HAL boost per frame). */
    public boolean isPerfHintEnabled() {
        return "1".equals(getExtra("perfHint", "0"));
    }
    public void setPerfHintEnabled(boolean enabled) {
        putExtra("perfHint", enabled ? "1" : "0");
    }

    public String getDXWrapper() {
        return dxwrapper;
    }

    public void setDXWrapper(String dxwrapper) {
        this.dxwrapper = dxwrapper;
    }

    public String getDXWrapperConfig() {
        return dxwrapperConfig;
    }

    public void setDXWrapperConfig(String dxwrapperConfig) {
        this.dxwrapperConfig = dxwrapperConfig != null ? dxwrapperConfig : "";
    }

    public String getAudioDriver() {
        return audioDriver;
    }

    public static String resolveAudioDriver(String audioDriver) {
        if (AUDIO_PULSE_OBOE.equals(audioDriver) || DirectAudioDriver.IDENTIFIER.equals(audioDriver)) {
            return audioDriver;
        }
        return DEFAULT_AUDIO_DRIVER;
    }

    public void setAudioDriver(String audioDriver) {
        this.audioDriver = audioDriver;
    }

    public String getWinComponents() {
        return wincomponents;
    }

    public void setWinComponents(String wincomponents) {
        this.wincomponents = wincomponents;
    }

    public String getDrives() {
        return drives;
    }

    public void setDrives(String drives) {
        this.drives = drives;
    }

    public String getLC_ALL() {
        return lc_all;
    }

    public void setLC_ALL(String lc_all) {
        this.lc_all = lc_all;
    }

    public boolean isFullscreenStretched() { return displayMode == DISPLAY_MODE_FULLSCREEN; }

    public int getDisplayMode() { return displayMode; }

    public void setDisplayMode(int value) {
        displayMode = value >= DISPLAY_MODE_ASPECT_FIT && value <= DISPLAY_MODE_INTEGER_SCALING
                ? value : DISPLAY_MODE_ASPECT_FIT;
    }

    public boolean isShowFPS() {
        return showFPS;
    }

    public void setFullscreenStretched(boolean fullscreenStretched) {
        setDisplayMode(fullscreenStretched ? DISPLAY_MODE_FULLSCREEN : DISPLAY_MODE_ASPECT_FIT);
    }

    public void setShowFPS(boolean showFPS) {
        this.showFPS = showFPS;
    }

    public byte getStartupSelection() {
        return startupSelection;
    }

    public void setStartupSelection(byte startupSelection) {
        this.startupSelection = startupSelection;
    }

    public String getCPUList() {
        return getCPUList(false);
    }

    public String getCPUList(boolean allowFallback) {
        return cpuList != null ? cpuList : (allowFallback ? getFallbackCPUList() : null);
    }

    public void setCPUList(String cpuList) {
        this.cpuList = cpuList != null && !cpuList.isEmpty() ? cpuList : null;
    }

    public String getCPUListWoW64() {
        return getCPUListWoW64(false);
    }

    public String getCPUListWoW64(boolean allowFallback) {
        return cpuListWoW64 != null ? cpuListWoW64 : (allowFallback ? getFallbackCPUListWoW64() : null);
    }

    public void setCPUListWoW64(String cpuListWoW64) {
        this.cpuListWoW64 = cpuListWoW64 != null && !cpuListWoW64.isEmpty() ? cpuListWoW64 : null;
    }

    public boolean isSyncCpuTopology() {
        return syncCpuTopology;
    }

    public void setSyncCpuTopology(boolean syncCpuTopology) {
        this.syncCpuTopology = syncCpuTopology;
    }

    public void setFEXCoreVersion(String version) {
        this.fexcoreVersion = version;
    }

    public String getFEXCoreVersion() {
        return this.fexcoreVersion;
    }

    public void setFEXCorePreset(String preset) {
        this.fexcorePreset = preset;
    }

    public String getFEXCorePreset() {
        return fexcorePreset;
    }

    public void setForceSsbs(boolean forceSsbs) {
        this.forceSsbs = forceSsbs;
    }

    public boolean isForceSsbs() {
        return this.forceSsbs;
    }

    public String getBox64Preset() {
        return box64Preset;
    }

    public void setBox64Preset(String box64Preset) {
        this.box64Preset = box64Preset;
    }

    public String getBox64Version() { return box64Version; }

    public void setBox64Version(String version) { this.box64Version = version; }

    public void setEmulator(String emulator) {
        this.emulator = emulator;
    }

    public String getEmulator() {
        return this.emulator;
    }

    public static String normalizeEmulator64(String value) {
        return value != null && EMULATOR64_BOX64EC.equalsIgnoreCase(value.trim())
                ? EMULATOR64_BOX64EC : DEFAULT_EMULATOR;
    }

    public String getEmulator64() {
        return normalizeEmulator64(getExtra(EXTRA_EMULATOR64));
    }

    public File getRootDir() {
        return rootDir;
    }

    public File getCacheDir() {
        return getManagedCacheDir(".cache");
    }

    public File getWrapperPipelineCacheRoot() {
        return getManagedCacheDir(".wrapper-pipeline-cache");
    }

    public File getDesktopPipelineCacheDir() {
        return getWrapperPipelineCacheDir("desktop");
    }

    File getWrapperPipelineCacheDir(String key) {
        File cacheRoot = getWrapperPipelineCacheRoot();
        return cacheRoot != null ? getCacheChild(cacheRoot, key) : null;
    }

    private File getManagedCacheDir(String name) {
        if (rootDir == null || FileUtils.isSymlink(rootDir)) return null;
        try {
            return getCacheChild(rootDir.getCanonicalFile(), name);
        } catch (IOException e) {
            Log.w("Container", "Could not resolve cache directory for container " + id, e);
            return null;
        }
    }

    private static File getCacheChild(File parent, String name) {
        File dir = new File(parent, name);
        if (FileUtils.isSymlink(dir) || (dir.exists() && !dir.isDirectory())) return null;
        return dir;
    }

    /** Call off the main thread while holding the container's edit lease. */
    public boolean clearCaches() {
        File cache = getCacheDir();
        File pipeline = getWrapperPipelineCacheRoot();
        boolean cacheCleared = cache != null && (!cache.exists() || FileUtils.clear(cache));
        boolean pipelineCleared = pipeline != null && (!pipeline.exists() || FileUtils.clear(pipeline));
        if (cacheCleared) {
            putExtra("desktopTheme", null);
            saveData();
        }
        return cacheCleared && pipelineCleared;
    }

    public void setRootDir(File rootDir) {
        this.rootDir = rootDir;
    }

    public void setExtraData(JSONObject extraData) {
        this.extraData = extraData;
    }

    public String getExtra(String name) {
        return getExtra(name, "");
    }

    public String getExtra(String name, String fallback) {
        try {
            return extraData != null && extraData.has(name) ? extraData.getString(name) : fallback;
        }
        catch (JSONException e) {
            return fallback;
        }
    }

    public void putExtra(String name, Object value) {
        if (extraData == null) extraData = new JSONObject();
        try {
            if (value != null) {
                extraData.put(name, value);
            }
            else extraData.remove(name);
        }
        catch (JSONException e) {}
    }

    public String getWineVersion() {
        return wineVersion;
    }

    public void setWineVersion(String wineVersion) {
        this.wineVersion = wineVersion;
    }


    public File getConfigFile() {
        return new File(rootDir, ".container");
    }

    public File getDesktopDir() {
        return new File(rootDir, ".wine/drive_c/users/"+ImageFs.USER+"/Desktop/");
    }

    public File getStartMenuDir() {
        return new File(rootDir, ".wine/drive_c/ProgramData/Microsoft/Windows/Start Menu/");
    }

    public File getIconsDir(int size) {
        return new File(rootDir, ".local/share/icons/hicolor/"+size+"x"+size+"/apps/");
    }

    public String getDesktopTheme() {
        return desktopTheme;
    }

    public void setDesktopTheme(String desktopTheme) {
        this.desktopTheme = desktopTheme;
    }

    public String getMIDISoundFont() {
        return midiSoundFont;
    }

    public void setMidiSoundFont(String fileName) {
        midiSoundFont = fileName;
    }

    public int getInputType() {
        return inputType;
    }

    public void setInputType(int inputType) {
        this.inputType = inputType;
    }


    public boolean isExclusiveXInput() {
        return exclusiveXInput;
    }

    public void setExclusiveXInput(boolean exclusiveXInput) {
        this.exclusiveXInput = exclusiveXInput;
    }


    public Iterable<String[]> drivesIterator() {
        return drivesIterator(drives);
    }

    public static Iterable<String[]> drivesIterator(final String drives) {
        final int[] index = {drives.indexOf(":")};
        final String[] item = new String[2];
        return () -> new Iterator<String[]>() {
            @Override
            public boolean hasNext() {
                return index[0] != -1;
            }

            @Override
            public String[] next() {
                item[0] = String.valueOf(drives.charAt(index[0]-1));
                int nextIndex = drives.indexOf(":", index[0]+1);
                item[1] = drives.substring(index[0]+1, nextIndex != -1 ? nextIndex-1 : drives.length());
                index[0] = nextIndex;
                return item;
            }
        };
    }

    public void saveData() {
        try {
            JSONObject data = new JSONObject();
            data.put("id", id);
            data.put("name", name);
            data.put("screenSize", screenSize);
            data.put("envVars", envVars);
            data.put("cpuList", cpuList);
            data.put("cpuListWoW64", cpuListWoW64);
            if (syncCpuTopology) data.put("syncCpuTopology", true);
            data.put("graphicsDriver", graphicsDriver);
            data.put("graphicsDriverConfig", getGraphicsDriverConfig());
            data.put("rendererPresentMode", rendererPresentMode);
            if (rendererSwapRB) data.put("rendererSwapRB", true);
            if (!rendererDriverId.isEmpty()) data.put("rendererDriverId", rendererDriverId);
            if (rendererFilterMode != 0) data.put("rendererFilterMode", rendererFilterMode);
            data.put("emulator", emulator);
            data.put("dxwrapper", dxwrapper);
            data.put("dxwrapperConfig", getDXWrapperConfig());
            data.put("audioDriver", audioDriver);
            data.put("wincomponents", wincomponents);
            data.put("drives", drives);
            data.put("showFPS", showFPS);
            data.put("fullscreenStretched", isFullscreenStretched());
            data.put("displayMode", displayMode);
            data.put("inputType", inputType);
            data.put("startupSelection", startupSelection);
            data.put("box64Version", box64Version);
            data.put("fexcorePreset", fexcorePreset);
            data.put("forceSsbs", forceSsbs);
            data.put("fexcoreVersion", fexcoreVersion);
            data.put("box64Preset", box64Preset);
            data.put("desktopTheme", desktopTheme);
            data.put("extraData", extraData);
            data.put("midiSoundFont", midiSoundFont);
            data.put("lc_all", lc_all);
            data.put("exclusiveXInput", exclusiveXInput);
            if (!WineInfo.isMainWineVersion(wineVersion)) data.put("wineVersion", wineVersion);
            FileUtils.writeString(getConfigFile(), data.toString());
        }
        catch (JSONException e) {}
    }


    public void loadData(JSONObject data) throws JSONException {
        wineVersion = WineInfo.MAIN_WINE_VERSION.identifier();
        dxwrapperConfig = "";
        checkObsoleteOrMissingProperties(data);
        int legacyDisplayMode = data.optBoolean("fullscreenStretched", false)
                ? DISPLAY_MODE_FULLSCREEN : DISPLAY_MODE_ASPECT_FIT;
        setDisplayMode(data.optInt("displayMode", legacyDisplayMode));

        for (Iterator<String> it = data.keys(); it.hasNext(); ) {
            String key = it.next();
            switch (key) {
                case "name" :
                    setName(data.getString(key));
                    break;
                case "screenSize" :
                    setScreenSize(data.getString(key));
                    break;
                case "envVars" :
                    setEnvVars(data.getString(key));
                    break;
                case "cpuList" :
                    setCPUList(data.getString(key));
                    break;
                case "cpuListWoW64" :
                    setCPUListWoW64(data.getString(key));
                    break;
                case "syncCpuTopology" :
                    setSyncCpuTopology(data.getBoolean(key));
                    break;
                case "graphicsDriver" :
                    setGraphicsDriver(data.getString(key));
                    break;
                case "graphicsDriverConfig" :
                    setGraphicsDriverConfig(data.getString(key));
                    break;
                case "rendererPresentMode" :
                    rendererPresentMode = data.getString(key);
                    break;
                case "rendererSwapRB":
                    rendererSwapRB = data.getBoolean(key);
                    break;
                case "rendererDriverId":
                    rendererDriverId = data.getString(key);
                    break;
                case "rendererFilterMode" :
                    rendererFilterMode = data.getInt(key);
                    break;
                case "emulator":
                    setEmulator(data.getString(key));
                    break;
                case "wincomponents" :
                    setWinComponents(data.getString(key));
                    break;
                case "dxwrapper" :
                    setDXWrapper(data.getString(key));
                    break;
                case "dxwrapperConfig" :
                    setDXWrapperConfig(data.getString(key));
                    break;
                case "drives" :
                    setDrives(data.getString(key));
                    break;
                case "showFPS" :
                    setShowFPS(data.getBoolean(key));
                    break;
                case "inputType" :
                    setInputType(data.getInt(key));
                    break;
                case "startupSelection" :
                    setStartupSelection((byte)data.getInt(key));
                    break;
                case "extraData" : {
                    setExtraData(data.getJSONObject(key));
                    break;
                }
                case "wineVersion" :
                    setWineVersion(data.getString(key));
                    break;
                case "box64Version":
                    setBox64Version(data.getString(key));
                    break;
                case "fexcoreVersion":
                    setFEXCoreVersion(data.getString(key));
                    break;
                case "fexcorePreset":
                    setFEXCorePreset(data.getString(key));
                    break;
                case "forceSsbs":
                    setForceSsbs(data.getBoolean(key));
                    break;
                case "box64Preset" :
                    setBox64Preset(data.getString(key));
                    break;
                case "audioDriver" :
                    setAudioDriver(data.getString(key));
                    break;
                case "desktopTheme" :
                    setDesktopTheme(data.getString(key));
                    break;
                case "midiSoundFont" :
                    setMidiSoundFont(data.getString(key));
                    break;
                case "lc_all" :
                    setLC_ALL(data.getString(key));
                    break;
                case "exclusiveXInput" :
                    setExclusiveXInput(data.getBoolean(key));
                    break;
            }
        }
    }

    public static void checkObsoleteOrMissingProperties(JSONObject data) {
        try {
            if (data.has("dxcomponents")) {
                data.put("wincomponents", data.getString("dxcomponents"));
                data.remove("dxcomponents");
            }
            if (data.has("dxwrapper")) {
                String dxwrapper = data.getString("dxwrapper");
                if (dxwrapper.equals("original-wined3d")) {
                    data.put("dxwrapper", DEFAULT_DXWRAPPER);
                }
                else if (dxwrapper.startsWith("d8vk-") || dxwrapper.startsWith("dxvk-")) {
                    data.put("dxwrapper", dxwrapper);
                }
            }
            if (data.has("graphicsDriver")) {
                String graphicsDriver = data.getString("graphicsDriver");
                if (graphicsDriver.equals("wrapper") || graphicsDriver.equals("turnip-zink") || graphicsDriver.equals("turnip") || graphicsDriver.equals("llvmpipe")) {
                    data.put("graphicsDriver", DEFAULT_GRAPHICS_DRIVER);
                }
            }
            KeyValueSet wincomponents1 = new KeyValueSet(DEFAULT_WINCOMPONENTS);
            KeyValueSet wincomponents2 = new KeyValueSet(data.getString("wincomponents"));
            String result = "";
            for (String[] wincomponent1 : wincomponents1) {
                String value = wincomponent1[1];
                for (String[] wincomponent2 : wincomponents2) {
                    if (wincomponent1[0].equals(wincomponent2[0])) {
                        value = wincomponent2[1];
                        break;
                    }
                }
                result += (!result.isEmpty() ? "," : "")+wincomponent1[0]+"="+value;
            }
            data.put("wincomponents", result);
        }
        catch (JSONException e) {}
    }

    public static String getFallbackCPUList() {
        String cpuList = "";
        int numProcessors = Runtime.getRuntime().availableProcessors();
        for (int i = 0; i < numProcessors; i++) cpuList += (!cpuList.isEmpty() ? "," : "")+i;
        return cpuList;
    }

    public static String getFallbackCPUListWoW64() {
        String cpuList = "";
        int numProcessors = Runtime.getRuntime().availableProcessors();
        for (int i = numProcessors / 2; i < numProcessors; i++) cpuList += (!cpuList.isEmpty() ? "," : "")+i;
        return cpuList;
    }

}
