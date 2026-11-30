@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.winlator.cmod.ui.shortcut

import com.winlator.cmod.ui.theme.accentSliderColors
import com.winlator.cmod.ui.uiStr
import com.winlator.cmod.ui.theme.RevealSection
import com.winlator.cmod.contentdialog.DXVKConfig
import com.winlator.cmod.directaudio.DirectAudioDriver
import com.winlator.cmod.ssbs.ForceSsbs
import com.winlator.cmod.ui.theme.ThemedDialogTitle
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.winlator.cmod.ui.toast.WinToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatActivity
import com.winlator.cmod.R
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.box64.Box64PresetManager
import com.winlator.cmod.container.Container
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.container.SaveProfiles
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.container.ShortcutRelocation
import com.winlator.cmod.xserver.SurfaceFormat
import com.winlator.cmod.ui.library.HomeShortcuts
import com.winlator.cmod.core.GameSaveManager
import com.winlator.cmod.core.DefaultVersion
import com.winlator.cmod.core.FileUtils
import com.winlator.cmod.core.GPUInformation
import com.winlator.cmod.core.GpuTurbo
import com.winlator.cmod.core.OpenGLDriverDefaults
import com.winlator.cmod.core.StringUtils
import com.winlator.cmod.fexcore.FEXCorePresetManager
import com.winlator.cmod.inputcontrols.InputControlsManager
import com.winlator.cmod.midi.MidiManager
import com.winlator.cmod.core.ContainerSessionGate
import com.winlator.cmod.core.ShortcutCompanionProgram
import com.winlator.cmod.ui.filemanager.FileManagerController
import com.winlator.cmod.ui.filemanager.FilePickerDialog
import com.winlator.cmod.ui.library.LibraryScreenController
import com.winlator.cmod.ui.settings.CpuSelectorRow
import com.winlator.cmod.ui.settings.DriverOption
import com.winlator.cmod.ui.settings.DxvkAsyncMode
import com.winlator.cmod.ui.settings.EnvironmentVariablesEditor
import com.winlator.cmod.ui.settings.GpuSpoofSettingRow
import com.winlator.cmod.ui.settings.VulkanExtensionsDialog
import com.winlator.cmod.ui.settings.parseExtensionBlacklist
import com.winlator.cmod.ui.settings.DDrawWrapperChoice
import com.winlator.cmod.ui.settings.SettingChoice
import com.winlator.cmod.ui.settings.SettingDriverChoice
import com.winlator.cmod.ui.settings.SettingInstallChoice
import com.winlator.cmod.ui.settings.SettingMappedChoice
import com.winlator.cmod.ui.settings.emulator64Labels
import com.winlator.cmod.ui.settings.ResolutionField
import com.winlator.cmod.ui.settings.SettingText
import com.winlator.cmod.ui.settings.SettingToggle
import com.winlator.cmod.ui.settings.SettingsCard
import com.winlator.cmod.ui.settings.SettingsCatalog
import com.winlator.cmod.ui.settings.SettingsDivider
import com.winlator.cmod.ui.settings.WineRuntimeOption
import com.winlator.cmod.ui.settings.dxvkAsyncMode
import com.winlator.cmod.ui.settings.envPut
import com.winlator.cmod.ui.settings.envValue
import com.winlator.cmod.ui.settings.filterDxvkForVkd3d
import com.winlator.cmod.ui.settings.installAdrenoDriver
import com.winlator.cmod.ui.settings.installRuntimeComponent
import com.winlator.cmod.ui.settings.isDxvkCompatibleWithVkd3d
import com.winlator.cmod.ui.settings.pickCompatibleInstalledDxvk
import com.winlator.cmod.ui.settings.isTurnipDriver
import com.winlator.cmod.ui.settings.isVkd3dEnabled
import com.winlator.cmod.ui.settings.loadSettingsCatalog
import com.winlator.cmod.ui.settings.cachedWineRuntimeOptions
import com.winlator.cmod.ui.settings.initialSettingsCatalog
import com.winlator.cmod.ui.settings.loadWineRuntimeOptions
import com.winlator.cmod.ui.settings.localeDisplayValue
import com.winlator.cmod.ui.settings.normalizeLocaleValue
import com.winlator.cmod.ui.settings.normalizeResolution
import com.winlator.cmod.ui.settings.readConfig
import com.winlator.cmod.ui.settings.writeConfig
import com.winlator.cmod.ui.theme.ThemedDialog
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.winhandler.WinHandler
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.hairlineColor
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.winlator.cmod.ui.theme.AnimatedCategoryContent
import com.winlator.cmod.ui.theme.CategoryNavColumn
import com.winlator.cmod.ui.theme.CategoryNavEntry
import com.winlator.cmod.ui.theme.CategoryNavRow
import com.winlator.cmod.ui.theme.TablerIcons

private val shortcutComponentRowsV2 = listOf(
    "direct3d" to "Direct3D",
    "directsound" to "DirectSound",
    "directmusic" to "DirectMusic",
    "directshow" to "DirectShow",
    "directplay" to "DirectPlay",
    "xaudio" to "XAudio",
    "vcrun2010" to "Visual C++ 2010"
)

private val execArgumentPresetsV2 = listOf(
    "-force-gfx-direct",
    "-force-d3d11-singlethreaded",
    "-force-dx9",
    "-force-d3d9",
    "-force-d3d11",
    "--force-gfx-direct",
    "--force-d3d11-singlethreaded",
    "--force-dx9",
    "--force-d3d9",
    "--force-d3d11",
    "/d3d9"
)

private data class ShortcutCategoryItemV2(val label: String, val icon: ImageVector)

// The category labels are also the editor's page keys ("General" -> ...), so they stay English in
// code; only the name shown in the side list comes from resources.
private fun shortcutCategoryLabel(category: String): String = when (category) {
    "General" -> uiStr(R.string.ui_cat_general)
    "Video" -> uiStr(R.string.ui_cat_video)
    "Compatibility" -> uiStr(R.string.ui_cat_compatibility)
    "Input" -> uiStr(R.string.ui_cat_input)
    "Environment" -> uiStr(R.string.ui_cat_environment)
    "Advanced" -> uiStr(R.string.ui_cat_advanced)
    else -> category
}

private class ShortcutEditorStateV2(val shortcut: Shortcut) {
    val container: Container = shortcut.container
    val arm64 = container.getWineVersion().contains("arm64ec", true)

    var name by mutableStateOf(com.winlator.cmod.steam.SteamGames.displayName(shortcut))
    var executablePath by mutableStateOf(shortcut.path.let { command ->
        if (command.startsWith('"')) command.substring(1).substringBefore('"') else command
    })
    val canChangeExecutable = shortcut.getExtra("steamAppId").toIntOrNull() == null
    var companionExecutable by mutableStateOf(shortcut.getExtra(ShortcutCompanionProgram.EXTRA_PATH))
        private set

    fun selectCompanion(path: String) {
        companionExecutable = path
        extra(ShortcutCompanionProgram.EXTRA_PATH, path.ifEmpty { null })
    }
    var saveProfileMode by mutableStateOf(SaveProfiles.getMode(shortcut))
    var screen by mutableStateOf(normalizeResolution(shortcut.getExtra("screenSize", container.getScreenSize())))
    var perfHint by mutableStateOf(shortcut.isPerfHintEnabled())
        private set
    var presentMode by mutableStateOf(shortcut.getRendererPresentMode())
    var rendererDriver by mutableStateOf(shortcut.getRendererDriverId())
    var filterMode by mutableIntStateOf(shortcut.getRendererFilterMode())
    var surfaceFormat by mutableStateOf(shortcut.getSurfaceFormat())
    var surfaceUbwc by mutableStateOf(shortcut.isSurfaceUbwc())
    var graphicsDriver by mutableStateOf(StringUtils.parseIdentifier(shortcut.getExtra("graphicsDriver", container.getGraphicsDriver())))
    private val defaultDriverVersion = runCatching {
        val context = container.manager.context
        if (GPUInformation.isDriverSupported(DefaultVersion.WRAPPER_ADRENO, context)) DefaultVersion.WRAPPER_ADRENO else DefaultVersion.WRAPPER
    }.getOrDefault(DefaultVersion.WRAPPER)
    var graphicsConfig by mutableStateOf(
        shortcut.getExtra("graphicsDriverConfig", container.getGraphicsDriverConfig()).let { raw ->
            if (readConfig(raw, "version", ';').isBlank()) writeConfig(raw, "version", defaultDriverVersion, ';') else raw
        }
    )
    var driverVersion by mutableStateOf(readConfig(graphicsConfig, "version", ';').ifBlank { defaultDriverVersion })
    var vulkanVersion by mutableStateOf(readConfig(graphicsConfig, "vulkanVersion", ';').ifBlank { "1.3" })
    var maxMemory by mutableStateOf(readConfig(graphicsConfig, "maxDeviceMemory", ';').ifBlank { "0" })
    var memoryBudgetMode by mutableStateOf(readConfig(graphicsConfig, "memoryBudgetMode", ';').ifBlank { "off" })
    var graphicsPresentMode by mutableStateOf(readConfig(graphicsConfig, "presentMode", ';').ifBlank { "mailbox" })
    var disablePresentWait by mutableStateOf(readConfig(graphicsConfig, "disablePresentWait", ';') == "1")
    var resourceType by mutableStateOf(readConfig(graphicsConfig, "resourceType", ';').ifBlank { "auto" })
    var bcn by mutableStateOf(readConfig(graphicsConfig, "bcnEmulation", ';').ifBlank { "auto" })
    var bcnType by mutableStateOf(readConfig(graphicsConfig, "bcnEmulationType", ';').ifBlank { "compute" })
    var bcnCache by mutableStateOf(readConfig(graphicsConfig, "bcnEmulationCache", ';') == "1")
    var blacklistedExtensions by mutableStateOf(readConfig(graphicsConfig, "blacklistedExtensions", ';'))

    var audio by mutableStateOf(StringUtils.parseIdentifier(shortcut.getExtra("audioDriver", container.getAudioDriver())))
    var oboeProfile by mutableStateOf(shortcut.getExtra("oboeProfile", container.getExtra("oboeProfile", "low")))
    var oboeApi by mutableStateOf(shortcut.getExtra("oboeApi", container.getExtra("oboeApi", "auto")))
    var oboeAdaptive by mutableStateOf(shortcut.getExtra("oboeAdaptive", container.getExtra("oboeAdaptive", "1")) != "0")
    var oboeExclusive by mutableStateOf(shortcut.getExtra("oboeExclusive", container.getExtra("oboeExclusive", "0")) == "1")
    var directAudioMic by mutableStateOf(DirectAudioDriver.isMicEnabled(
        shortcut.getExtra(DirectAudioDriver.EXTRA_MIC, container.getExtra(DirectAudioDriver.EXTRA_MIC, "0"))))
    var wrapper by mutableStateOf(StringUtils.parseIdentifier(shortcut.getExtra("dxwrapper", container.getDXWrapper())))
    var wrapperConfig by mutableStateOf(shortcut.getExtra("dxwrapperConfig", container.getDXWrapperConfig()))
    var dxvkVersion by mutableStateOf(readConfig(wrapperConfig, "version", ',').ifBlank { DefaultVersion.DXVK })
    var vkd3dVersion by mutableStateOf(readConfig(wrapperConfig, "vkd3dVersion", ',').ifBlank { DefaultVersion.VKD3D })
    var vkd3dLevel by mutableStateOf(readConfig(wrapperConfig, "vkd3dLevel", ',').ifBlank { "12_1" })
    var frameRate by mutableStateOf(readConfig(wrapperConfig, "framerate", ',').ifBlank { "0" })
    var maxFrameLatency by mutableStateOf(readConfig(wrapperConfig, "maxFrameLatency", ',') == "1")
    var async by mutableStateOf(readConfig(wrapperConfig, "async", ',') == "1")
    var asyncCache by mutableStateOf(readConfig(wrapperConfig, "asyncCache", ',') == "1")
    var ddrawWrapper by mutableStateOf(readConfig(wrapperConfig, "ddrawrapper", ',').ifBlank { "wined3d" })
    var csmt by mutableStateOf(readConfig(wrapperConfig, "csmt", ',') != "0")
    var strictShaderMath by mutableStateOf(readConfig(wrapperConfig, "strict_shader_math", ',') == "1")
    var offscreenMode by mutableStateOf(readConfig(wrapperConfig, "OffscreenRenderingMode", ',').ifBlank { "fbo" })
    var wineRenderer by mutableStateOf(readConfig(wrapperConfig, "renderer", ',').ifBlank { "vulkan" })
    var videoMemory by mutableStateOf(readConfig(wrapperConfig, "videoMemorySize", ',').ifBlank { "2048" })

    private val emulatorRaw = StringUtils.parseIdentifier(shortcut.getExtra("emulator", container.getEmulator()))
    var emulator by mutableStateOf(if (!arm64) "Box64" else if (emulatorRaw.equals("FEXCore", true)) "FEXCore" else "WOWBox64")
    var emulator64Override by mutableStateOf(shortcut.getExtra(Container.EXTRA_EMULATOR64)
        .takeIf { it.isNotBlank() }?.let(Container::normalizeEmulator64).orEmpty())
    val emulator64: String get() = emulator64Override.ifBlank { container.emulator64 }
    var fexVersion by mutableStateOf(shortcut.getExtra("fexcoreVersion", container.getFEXCoreVersion().orEmpty()))
    var boxVersion by mutableStateOf(shortcut.getExtra("box64Version", container.getBox64Version().orEmpty()))
    var fexPreset by mutableStateOf(shortcut.getExtra("fexcorePreset", container.getFEXCorePreset()))
    // Force SSBS per game: "" follows the container, "1" forces on, "0" forces off.
    // Shown as a plain on/off switch; starts from the shortcut override, else from the container value.
    var forceSsbs by mutableStateOf(shortcut.getExtra("forceSsbs", "").let { if (it == "1" || it == "0") it == "1" else container.isForceSsbs() })
    var boxPreset by mutableStateOf(shortcut.getExtra("box64Preset", container.getBox64Preset()))

    var controlsProfile by mutableStateOf(shortcut.getExtra("controlsProfile", "0"))
    var fullscreen by mutableStateOf(
        shortcut.getExtra("fullscreenStretched").let { if (it.isBlank()) container.isFullscreenStretched() else it == "1" }
    )
    private var inputType by mutableIntStateOf(shortcut.getExtra("inputType", container.getInputType().toString()).toIntOrNull() ?: container.getInputType())
    var exclusive by mutableStateOf(shortcut.getExtra("exclusiveXInput").let { if (it.isBlank()) container.isExclusiveXInput() else it == "1" })
    var xinput by mutableStateOf((inputType and WinHandler.FLAG_INPUT_TYPE_XINPUT.toInt()) != 0)
    var dinput by mutableStateOf((inputType and WinHandler.FLAG_INPUT_TYPE_DINPUT.toInt()) != 0)
    var relativeMouse by mutableStateOf(shortcut.getExtra("enableRelativeMouse", "0") == "1")
    // Touch Mode: 0 Trackpad, 1 Touchscreen, 2 Off. Stored in the existing keys so old shortcuts
    // (and older app versions) read the same thing: "disableMouse" = 1 means Off, otherwise
    // "simTouchScreen" = 1 means Touchscreen. Off leaves simTouchScreen alone.
    var touchMode by mutableIntStateOf(
        when {
            shortcut.getExtra("disableMouse", "0") == "1" -> 2
            shortcut.getExtra("simTouchScreen", "0") == "1" -> 1
            else -> 0
        }
    )
    // On by default; stored only when turned off, like the other mouse toggles.
    var tapToClick by mutableStateOf(shortcut.getExtra("tapToClick", "1") != "0")
    var hideCursor by mutableStateOf(shortcut.getExtra("hideCursor", "0") == "1")
    var syncCpu by mutableStateOf(shortcut.getExtra("syncCpuTopology", if (container.isSyncCpuTopology()) "1" else "0") == "1")
    // Follows the container until the shortcut saves its own choice.
    var threadPlacement by mutableStateOf(shortcut.getExtra("threadPlacement", container.getExtra("threadPlacement", "0")) == "1")
    var gpuTurboMenu by mutableStateOf(shortcut.getExtra("gpuTurboMenu", container.getExtra("gpuTurboMenu", "0")) == "1")
    val cpu = mutableStateListOf<Boolean>().apply {
        val count = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val selected = shortcut.getExtra("cpuList", container.getCPUList(true)).split(',').map(String::trim).toSet()
        addAll(List(count) { it.toString() in selected })
    }

    var startup by mutableIntStateOf(shortcut.getExtra("startupSelection", container.getStartupSelection().toString()).toIntOrNull()?.coerceIn(0, 2) ?: 0)
    var sharpnessEffect by mutableStateOf(shortcut.getExtra("sharpnessEffect", "None"))
    var sharpnessLevel by mutableStateOf(shortcut.getExtra("sharpnessLevel", "100"))
    var sharpnessDenoise by mutableStateOf(shortcut.getExtra("sharpnessDenoise", "100"))
    var lcAll by mutableStateOf(shortcut.getExtra("lc_all", container.getLC_ALL()))
    var midiSoundFont by mutableStateOf(shortcut.getExtra("midiSoundFont", container.getMIDISoundFont()))
    var execArgs by mutableStateOf(shortcut.getExtra("execArgs"))
    // What the game actually gets: the shortcut's own list, or the container's one until the
    // shortcut is edited (then it is saved as the shortcut's own list).
    var envVars by mutableStateOf(OpenGLDriverDefaults.effectiveEnvironment(container, shortcut))
    var hasOwnEnvironment by mutableStateOf(shortcut.hasOwnEnvVars())
    var winlatorHudMode by mutableIntStateOf(
        shortcut.getExtra("hudMode", container.getExtra("hudMode", if (container.isShowFPS) "1" else "0")).toIntOrNull() ?: 0
    )
    var dxvkHud by mutableStateOf(!envValue(envVars, "DXVK_HUD").isNullOrBlank())
    var renderingMode by mutableStateOf(renderingModeOf(envVars))
    val components = mutableStateMapOf<String, Int>().apply {
        putAll(parseShortcutComponentsV2(shortcut.getExtra("wincomponents", container.getWinComponents())))
    }

    var revision by mutableIntStateOf(0)
    var installing by mutableStateOf<Set<String>>(emptySet())

    private fun save() = shortcut.saveData()

    // Environment edits arrive on every keystroke; writing the shortcut file each time is wasteful
    // (main-thread disk I/O), so it is written 500 ms after the last change. flushEnvironmentSave()
    // is called before anything that reads the file or moves it (launch, rename, container change).
    private val envSaveHandler = Handler(Looper.getMainLooper())
    private var envSavePending = false
    private val envSaveRunnable = Runnable {
        envSavePending = false
        save()
    }

    fun flushEnvironmentSave() {
        envSaveHandler.removeCallbacks(envSaveRunnable)
        if (envSavePending) {
            envSavePending = false
            save()
        }
    }

    fun resetEnvironmentToContainer() {
        envSaveHandler.removeCallbacks(envSaveRunnable)
        envSavePending = false
        shortcut.resetEnvVarsToContainer()
        envVars = OpenGLDriverDefaults.effectiveEnvironment(container, null)
        dxvkHud = !envValue(envVars, "DXVK_HUD").isNullOrBlank()
        renderingMode = renderingModeOf(envVars)
        hasOwnEnvironment = false
        save()
    }

    fun extra(key: String, value: String?) {
        shortcut.putExtra(key, value)
        save()
    }

    fun graphics(key: String, value: String) {
        graphicsConfig = writeConfig(graphicsConfig, key, value, ';')
        shortcut.putExtra("graphicsDriverConfig", graphicsConfig)
        save()
    }

    /** Replaces the whole graphicsDriverConfig (several keys at once, saved once). */
    fun replaceGraphicsConfig(value: String) {
        graphicsConfig = value
        shortcut.putExtra("graphicsDriverConfig", graphicsConfig)
        save()
    }

    fun wrapperValue(key: String, value: String) {
        wrapperConfig = writeConfig(wrapperConfig, key, value, ',')
        shortcut.putExtra("dxwrapperConfig", wrapperConfig)
        save()
    }

    fun selectDxvkVersion(version: String) {
        dxvkVersion = version
        wrapperValue("version", version)
        when (dxvkAsyncMode(version)) {
            DxvkAsyncMode.NONE -> {
                async = false; asyncCache = false
                wrapperValue("async", "0"); wrapperValue("asyncCache", "0")
            }
            DxvkAsyncMode.ASYNC -> {
                async = true; asyncCache = false
                wrapperValue("async", "1"); wrapperValue("asyncCache", "0")
            }
            DxvkAsyncMode.GPL_ASYNC -> {
                async = true; asyncCache = true
                wrapperValue("async", "1"); wrapperValue("asyncCache", "1")
            }
        }
    }

    fun setEnvironment(raw: String) {
        // Keep the dedicated toggles in sync when the same variables are edited in the
        // Environment tab (removing DXVK_HUD there used to leave the "DXVK HUD" switch on).
        dxvkHud = !envValue(raw, "DXVK_HUD").isNullOrBlank()
        renderingMode = renderingModeOf(raw)
        envVars = raw
        // Stored even when empty: "no variables" is a valid choice and must not fall back to the
        // container's list (putExtra(null) used to bring the deleted variables back).
        shortcut.setOwnEnvVars(envVars)
        hasOwnEnvironment = true
        envSaveHandler.removeCallbacks(envSaveRunnable)
        envSavePending = true
        envSaveHandler.postDelayed(envSaveRunnable, 500)
    }

    fun selectGraphicsDriver(value: String) {
        graphicsDriver = value
        shortcut.putExtra("graphicsDriver", value)
        save()
    }

    fun updateDxvkHud(enabled: Boolean) {
        dxvkHud = enabled
        setEnvironment(envPut(envVars, "DXVK_HUD", if (enabled) "fps,devinfo,gpuload,version" else null))
    }

    fun applyRenderingMode(mode: String) {
        renderingMode = mode
        // Only swap the sysmem/gmem flag; other TU_DEBUG flags the user set (noconform, nolrz, ...)
        // used to be wiped whenever a rendering mode was picked.
        val otherFlags = envValue(envVars, "TU_DEBUG").orEmpty().split(',')
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.equals("sysmem", true) && !it.equals("gmem", true) }
        val flags = when (mode) {
            "Sysmem" -> otherFlags + "sysmem"
            "Gmem" -> otherFlags + "gmem"
            else -> otherFlags
        }
        var next = envPut(envVars, "TU_DEBUG", flags.joinToString(",").ifEmpty { null })
        next = envPut(next, "TU_AUTOTUNE_ALGO", if (mode == "Autotuner Profiled") "profiled" else null)
        setEnvironment(next)
    }

    fun saveRenderer() {
        shortcut.setRendererPresentMode(presentMode)
        shortcut.setRendererDriverId(rendererDriver)
        shortcut.setRendererFilterMode(filterMode)
        shortcut.setSurfaceFormat(surfaceFormat)
        shortcut.setSurfaceUbwc(surfaceUbwc)
        save()
    }

    fun savePerfHint(enabled: Boolean) {
        perfHint = enabled
        shortcut.setPerfHintEnabled(enabled)
        save()
    }

    fun saveInput() {
        inputType = 0
        if (xinput) inputType = inputType or WinHandler.FLAG_INPUT_TYPE_XINPUT.toInt()
        if (dinput) inputType = inputType or WinHandler.FLAG_INPUT_TYPE_DINPUT.toInt()
        shortcut.putExtra("inputType", inputType.toString())
        shortcut.putExtra("exclusiveXInput", if (exclusive) "1" else "0")
        save()
    }

    fun saveCpu() {
        shortcut.putExtra("cpuList", cpu.indices.filter { cpu[it] }.joinToString(","))
        shortcut.putExtra("syncCpuTopology", if (syncCpu) "1" else "0")
        shortcut.putExtra("threadPlacement", if (threadPlacement) "1" else "0")
        shortcut.putExtra("gpuTurboMenu", if (gpuTurboMenu) "1" else "0")
        save()
    }

    fun saveComponents() {
        shortcut.putExtra("wincomponents", shortcutComponentRowsV2.joinToString(",") { (key, _) -> "$key=${components[key] ?: 0}" })
        save()
    }
}

@Composable
internal fun ShortcutEditorV2(
    activity: AppCompatActivity,
    shortcut: Shortcut,
    onShortcutsChanged: () -> Unit,
    close: () -> Unit,
    onMoved: ((String) -> Unit)? = null
) {
    val context: android.content.Context = activity
    val dialogView = LocalView.current
    val state = remember(shortcut.file.path) {
        OpenGLDriverDefaults.initialize(context, shortcut.container)
        OpenGLDriverDefaults.migrateShortcutEnvironment(shortcut)
        ShortcutEditorStateV2(shortcut)
    }
    val scope = rememberCoroutineScope()
    DisposableEffect(state) {
        onDispose { state.flushEnvironmentSave() }
    }
    val manager = remember { ContainerManager(context) }
    val containers = remember { manager.containers.toList() }

    val runtimeOptions by produceState(cachedWineRuntimeOptions()) {
        value = loadWineRuntimeOptions(context)
    }
    fun environmentLabel(container: Container): String {
        val runtime = runtimeOptions.firstOrNull { it.id == container.wineVersion }?.label
            ?: container.wineVersion
        return "${container.name} · $runtime"
    }

    val screenEntries = remember { context.resources.getStringArray(R.array.screen_size_entries).toList() }
    val graphicsEntries = remember { context.resources.getStringArray(R.array.graphics_driver_entries).toList() }
    val audioEntries = remember { context.resources.getStringArray(R.array.audio_driver_entries).toList() }
    val wrapperEntries = remember { context.resources.getStringArray(R.array.dxwrapper_entries).toList() }
    val localeEntries = remember { listOf("Default") + context.resources.getStringArray(R.array.some_lc_all).toList() }
    val soundFonts = remember { loadShortcutSoundFontsV2(context) }
    val fexPresets = remember { FEXCorePresetManager.getPresets(context).associate { it.id to it.name } }
    val boxPresets = remember { Box64PresetManager.getPresets("box64", context).associate { it.id to it.name } }
    val profiles = remember {
        linkedMapOf("0" to uiStr(R.string.ui_none)).apply {
            InputControlsManager(context).getProfiles(true).forEach { put(it.id.toString(), it.name) }
        }
    }
    // Starts from the cached/local catalog so rows don't pop in (see initialSettingsCatalog).
    val initialCatalog = remember(state.arm64) {
        initialSettingsCatalog(
            context, state.arm64, state.dxvkVersion, state.vkd3dVersion,
            state.fexVersion, state.boxVersion, state.driverVersion
        )
    }
    val catalog by produceState<SettingsCatalog?>(initialCatalog, state.arm64, state.revision, state.dxvkVersion, state.vkd3dVersion, state.driverVersion) {
        value = loadSettingsCatalog(
            context, state.arm64, state.dxvkVersion, state.vkd3dVersion,
            state.fexVersion, state.boxVersion, state.driverVersion
        )
    }

    fun installRuntime(type: String, version: String, done: (String) -> Unit) {
        val key = "$type:$version"
        if (key in state.installing) return
        state.installing = state.installing + key
        scope.launch {
            val outcome = installRuntimeComponent(context, type, version)
            val installed = outcome.id
            state.installing = state.installing - key
            if (installed == null) WinToast.show(context, outcome.failureText(uiStr(R.string.ui_unable_to_install, version)), Toast.LENGTH_SHORT, dialogView)
            else {
                done(installed)
                state.revision++
                WinToast.show(context, uiStr(R.string.ui_installed, version), Toast.LENGTH_SHORT, dialogView)
            }
        }
    }

    fun installDriver(option: DriverOption) {
        val key = "driver:${option.remoteUrl ?: option.id}"
        if (key in state.installing) return
        state.installing = state.installing + key
        scope.launch {
            val outcome = installAdrenoDriver(context, option)
            val installed = outcome.id
            state.installing = state.installing - key
            if (installed == null) WinToast.show(context, outcome.failureText(uiStr(R.string.ui_unable_to_install, option.label)), Toast.LENGTH_SHORT, dialogView)
            else {
                state.driverVersion = installed
                state.graphics("version", installed)
                state.revision++
                WinToast.show(context, uiStr(R.string.ui_installed, option.label), Toast.LENGTH_SHORT, dialogView)
            }
        }
    }

    fun closeEditor() {
        state.flushEnvironmentSave()
        val rename = renameShortcutV2(shortcut, state.name)
        if (rename is ShortcutRenameResult.Renamed) {
            // The save profile folder follows the shortcut's name (it is found by id, not by name).
            val newName = rename.newName
            val oldName = shortcut.name
            Thread {
                SaveProfiles.onShortcutRenamed(shortcut, newName)
                GameSaveManager.onShortcutRenamed(oldName, newName)
            }.start()
        }
        onShortcutsChanged()
        close()
        when (rename) {
            is ShortcutRenameResult.Renamed ->
                WinToast.show(context, uiStr(R.string.ui_renamed_to, rename.newName), Toast.LENGTH_SHORT)
            ShortcutRenameResult.NameTaken ->
                WinToast.show(context, uiStr(R.string.ui_couldn_t_rename_that_name_is_already_used), Toast.LENGTH_LONG)
            ShortcutRenameResult.Failed ->
                WinToast.show(context, uiStr(R.string.ui_couldn_t_rename_the_shortcut), Toast.LENGTH_LONG)
            ShortcutRenameResult.Unchanged -> Unit
        }
    }

    fun enterContainer() {
        state.flushEnvironmentSave()
        activity.startActivity(Intent(activity, XServerDisplayActivity::class.java).putExtra("container_id", state.container.id))
    }

    fun changeExecutable(companion: Boolean) {
        val container = state.container
        val driveC = File(container.rootDir, ".wine/drive_c")
        val previous = state.companionExecutable.takeIf { companion && it.isNotEmpty() }
            ?.let { ShortcutCompanionProgram.resolveFile(driveC, it) }
        val startDir = previous?.parentFile ?: LibraryScreenController.resolveExeFile(shortcut)?.parentFile
        val pickerTitle = if (companion) R.string.ui_select_companion_executable else R.string.ui_select_game_executable
        FilePickerDialog.showExecutable(dialogView, uiStr(pickerTitle), startDir, driveC) { file ->
            if (!file.isFile || !file.canRead() || !file.extension.equals("exe", ignoreCase = true)) {
                WinToast.show(context, uiStr(pickerTitle), Toast.LENGTH_SHORT, dialogView)
                return@showExecutable
            }
            if (!ContainerSessionGate.edit(container.id)) {
                WinToast.show(context, uiStr(R.string.ui_change_executable_busy), Toast.LENGTH_SHORT, dialogView)
                return@showExecutable
            }
            try {
                state.flushEnvironmentSave()
                val path = runCatching {
                    val root = driveC.canonicalFile.toPath()
                    val target = file.canonicalFile.toPath()
                    if (target.startsWith(root)) "C:\\" + root.relativize(target).toString().replace('/', '\\')
                    else file.absolutePath
                }.getOrNull()
                if (path == null || (companion && path.any { it in "\"<>|?*" || it.isISOControl() }) ||
                    !FileManagerController.ensureExternalStorageMapped(container, file)) {
                    WinToast.show(context, uiStr(R.string.ui_could_not_change_executable), Toast.LENGTH_LONG, dialogView)
                } else if (companion) {
                    state.selectCompanion(path)
                } else if (shortcut.setExecutablePath(path)) {
                    state.executablePath = path
                    onShortcutsChanged()
                } else {
                    WinToast.show(context, uiStr(R.string.ui_could_not_change_executable), Toast.LENGTH_LONG, dialogView)
                }
            } finally {
                ContainerSessionGate.edited(container.id)
            }
        }
    }

    // Switches the game to another container (moves the shortcut; a copy is the Library's Clone).
    fun changeContainer(targetId: Int) {
        val target = containers.firstOrNull { it.id == targetId } ?: return
        if (target.id == state.container.id) return
        state.flushEnvironmentSave()
        if (File(target.desktopDir, shortcut.file.name).exists()) {
            WinToast.show(context, uiStr(R.string.ui_already_has_a_shortcut_named, target.name, shortcut.name), Toast.LENGTH_LONG, dialogView)
            return
        }
        val moved = shortcut.moveToContainer(target)
        if (moved == null) {
            WinToast.show(context, uiStr(R.string.ui_couldn_t_move_the_shortcut_to, target.name), Toast.LENGTH_LONG, dialogView)
            return
        }
        HomeShortcuts.updatePinned(context, Shortcut(target, moved))
        // Architecture guard (arm64ec DXVK/VKD3D, DirectAudio) for the moved shortcut; the
        // container-deletion salvage path (ShortcutRelocation.moveAll) uses the same helper.
        ShortcutRelocation.sanitizeForContainer(Shortcut(target, moved), target)
        // A Steam game keeps its Steam files inside the prefix, so it must be set up again in the new container.
        shortcut.getExtra("steamAppId").toIntOrNull()?.let { steamId ->
            Shortcut(target, moved).apply { putExtra("steamConfigured", "0"); saveData() }
            context.getSharedPreferences("steam-settings", 0).edit().putInt("steam-container-$steamId", target.id).apply()
            com.winlator.cmod.steam.SteamGames.changed()
        }
        onShortcutsChanged()
        close()
        WinToast.show(context, uiStr(R.string.ui_moved_to, target.name), Toast.LENGTH_SHORT)
        onMoved?.invoke(moved.path)
    }

    var category by remember { mutableStateOf("General") }
    val categories = listOf(
        ShortcutCategoryItemV2("General", TablerIcons.Settings),
        ShortcutCategoryItemV2("Video", TablerIcons.DeviceDesktop),
        ShortcutCategoryItemV2("Compatibility", TablerIcons.Adjustments),
        ShortcutCategoryItemV2("Input", TablerIcons.DeviceGamepad),
        ShortcutCategoryItemV2("Environment", TablerIcons.Terminal),
        ShortcutCategoryItemV2("Advanced", TablerIcons.Terminal)
    )
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = ::closeEditor) { Icon(TablerIcons.ArrowLeft, uiStr(R.string.ui_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        val navEntries = categories.map { CategoryNavEntry(it.label, shortcutCategoryLabel(it.label), it.icon) }
        val categoryOrder = categories.map { it.label }
        // One list state for the page; it goes back to the top when the category changes (the
        // outgoing page is animating out, so a leftover scroll offset would look wrong).
        // A fresh state per category: the new page starts at the top in the same frame it appears
        // (resetting the scroll afterwards showed one frame at the old offset, then a jump).
        val pageListState = remember(category) { androidx.compose.foundation.lazy.LazyListState() }
        if (landscape) {
            Row(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    Modifier.width(220.dp).fillMaxHeight(),
                    shape = WinZShapes.Medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, hairlineColor())
                ) {
                    // Scrolls as one column (title + items) so the sliding pill, which sits
                    // inside it, moves with the items.
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            uiStr(R.string.ui_shortcut_settings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(8.dp)
                        )
                        CategoryNavColumn(navEntries, category, { category = it }, Modifier.fillMaxWidth())
                    }
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight(),
                    state = pageListState,
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        AnimatedCategoryContent(category, categoryOrder, vertical = true) { page ->
                            ShortcutCategoryV2(
                                page, state, catalog, screenEntries, graphicsEntries, audioEntries,
                                wrapperEntries, localeEntries, soundFonts, fexPresets, boxPresets,
                                profiles, containers, ::environmentLabel, ::changeContainer, ::enterContainer, ::changeExecutable,
                                ::installRuntime, ::installDriver, context
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                CategoryNavRow(navEntries, category, { category = it })
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    state = pageListState,
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        AnimatedCategoryContent(category, categoryOrder, vertical = false) { page ->
                            ShortcutCategoryV2(
                                page, state, catalog, screenEntries, graphicsEntries, audioEntries,
                                wrapperEntries, localeEntries, soundFonts, fexPresets, boxPresets,
                                profiles, containers, ::environmentLabel, ::changeContainer, ::enterContainer, ::changeExecutable,
                                ::installRuntime, ::installDriver, context
                            )
                        }
                    }
                }
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun ShortcutCategoryV2(
    category: String,
    s: ShortcutEditorStateV2,
    catalog: SettingsCatalog?,
    screenEntries: List<String>,
    graphicsEntries: List<String>,
    audioEntries: List<String>,
    wrapperEntries: List<String>,
    localeEntries: List<String>,
    soundFonts: List<String>,
    fexPresets: Map<String, String>,
    boxPresets: Map<String, String>,
    profiles: Map<String, String>,
    containers: List<Container>,
    environmentLabel: (Container) -> String,
    changeContainer: (Int) -> Unit,
    enterContainer: () -> Unit,
    changeExecutable: (Boolean) -> Unit,
    installRuntime: (String, String, (String) -> Unit) -> Unit,
    installDriver: (DriverOption) -> Unit,
    context: Context
) {
    when (category) {
        "General" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCard {
                SettingText(uiStr(R.string.ui_name), s.name) { s.name = it }
                if (s.canChangeExecutable) {
                    SettingsDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { changeExecutable(false) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(uiStr(R.string.ui_game_executable), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                s.executablePath.ifBlank { uiStr(R.string.ui_select_game_executable) },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis
                            )
                        }
                        Icon(TablerIcons.FolderOpen, contentDescription = null)
                    }
                }
                SettingsDivider()
                Row(
                    Modifier.fillMaxWidth().clickable { changeExecutable(true) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(uiStr(R.string.ui_companion_executable), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            s.companionExecutable.ifBlank { uiStr(R.string.ui_off) },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis
                        )
                    }
                    if (s.companionExecutable.isEmpty()) {
                        Icon(TablerIcons.FolderOpen, contentDescription = null)
                    } else {
                        IconButton(onClick = { s.selectCompanion("") }) {
                            Icon(TablerIcons.X, uiStr(R.string.ui_clear_companion_executable))
                        }
                    }
                }
            }
            SettingsCard {
                val currentLabel = environmentLabel(s.container)
                if (containers.size > 1) {
                    val labels = containers.associate { it.id to environmentLabel(it) }
                    SettingChoice(uiStr(R.string.ui_cat_environment), currentLabel, labels.values.toList()) { selected ->
                        labels.entries.firstOrNull { it.value == selected }?.key?.let(changeContainer)
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(uiStr(R.string.ui_cat_environment), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(currentLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                SettingsDivider()
                // Off: saves stay in the container. Own: Winlator/saves/<Game>. Shared: Winlator/saves/_Common.
                val saveProfileLabels = linkedMapOf(
                    SaveProfiles.MODE_OFF to uiStr(R.string.ui_off),
                    SaveProfiles.MODE_OWN to uiStr(R.string.ui_own_folder),
                    SaveProfiles.MODE_SHARED to uiStr(R.string.ui_shared_common)
                )
                SettingChoice(uiStr(R.string.ui_save_profile), saveProfileLabels[s.saveProfileMode] ?: uiStr(R.string.ui_off), saveProfileLabels.values.toList()) { selected ->
                    val mode = saveProfileLabels.entries.firstOrNull { it.value == selected }?.key ?: SaveProfiles.MODE_OFF
                    s.saveProfileMode = mode
                    SaveProfiles.setMode(s.shortcut, mode)
                }
                SettingsDivider()
                Button(
                    onClick = enterContainer,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = controlAccentColor(), contentColor = Color.White)
                ) {
                    Icon(TablerIcons.PlayerPlay, null)
                    Spacer(Modifier.size(7.dp))
                    Text(uiStr(R.string.ui_enter_container))
                }
            }
            SettingsCard {
                val visibleAudioEntries = DirectAudioDriver.audioEntriesFor(audioEntries, s.container.getWineVersion())
                SettingChoice(uiStr(R.string.ui_audio_driver), visibleAudioEntries.firstOrNull { StringUtils.parseIdentifier(it).equals(s.audio, true) } ?: s.audio, visibleAudioEntries) {
                    s.audio = StringUtils.parseIdentifier(it); s.extra("audioDriver", s.audio)
                }
                RevealSection(visible = DirectAudioDriver.isSelected(s.audio)) {
                    SettingsDivider()
                    SettingToggle(uiStr(R.string.ui_microphone), s.directAudioMic) {
                        s.directAudioMic = it
                        s.extra(DirectAudioDriver.EXTRA_MIC, if (it) "1" else "0")
                        if (it) DirectAudioDriver.requestMicPermission(context)
                    }
                }
                RevealSection(visible = s.audio == "oboe") {
                    SettingsDivider()
                    val latencyLabel = when (s.oboeProfile) {
                        "ultra" -> uiStr(R.string.ui_low_latency)
                        "stable" -> uiStr(R.string.ui_stable)
                        else -> uiStr(R.string.ui_automatic)
                    }
                    SettingChoice(uiStr(R.string.ui_oboe_latency), latencyLabel, listOf(uiStr(R.string.ui_automatic), uiStr(R.string.ui_low_latency), uiStr(R.string.ui_stable))) {
                        s.oboeProfile = when (it) {
                            uiStr(R.string.ui_low_latency) -> "ultra"
                            uiStr(R.string.ui_stable) -> "stable"
                            else -> "low"
                        }
                        s.extra("oboeProfile", s.oboeProfile)
                    }
                    SettingsDivider()
                    val apiLabel = when (s.oboeApi) {
                        "aaudio" -> "AAudio"
                        "opensles" -> "OpenSL ES"
                        else -> uiStr(R.string.ui_automatic)
                    }
                    SettingChoice(uiStr(R.string.ui_oboe_backend), apiLabel, listOf(uiStr(R.string.ui_automatic), "AAudio", "OpenSL ES")) {
                        s.oboeApi = when (it) {
                            "AAudio" -> "aaudio"
                            "OpenSL ES" -> "opensles"
                            else -> "auto"
                        }
                        s.extra("oboeApi", s.oboeApi)
                    }
                }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_fullscreen_stretched), s.fullscreen) {
                    s.fullscreen = it; s.extra("fullscreenStretched", if (it) "1" else "0")
                }
            }
            SettingsCard {
                val hudEntries = listOf(uiStr(R.string.ui_off), uiStr(R.string.ui_classic), uiStr(R.string.ui_modern))
                SettingChoice(uiStr(R.string.ui_winlator_hud), hudEntries.getOrElse(s.winlatorHudMode) { uiStr(R.string.ui_off) }, hudEntries) {
                    s.winlatorHudMode = hudEntries.indexOf(it).coerceAtLeast(0)
                    s.extra("hudMode", s.winlatorHudMode.toString())
                }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_dxvk_hud), s.dxvkHud) { s.updateDxvkHud(it) }
            }
            SettingsCard {
                val locale = localeDisplayValue(s.lcAll)
                SettingChoice(uiStr(R.string.ui_locale_lc_all), locale, localeEntries) {
                    s.lcAll = normalizeLocaleValue(it)
                    s.extra("lc_all", s.lcAll.ifBlank { null })
                }
                SettingsDivider()
                val sound = s.midiSoundFont.ifBlank { uiStr(R.string.disabled) }
                SettingChoice(uiStr(R.string.ui_midi_soundfont), sound, soundFonts) {
                    s.midiSoundFont = if (it == uiStr(R.string.disabled)) "" else it; s.extra("midiSoundFont", s.midiSoundFont)
                }
            }
        }

        "Video" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCard {
                var customScreenSelected by remember {
                    mutableStateOf(screenEntries.none { normalizeResolution(it).equals(s.screen, true) })
                }
                val screenChoice = if (customScreenSelected) "Custom"
                else screenEntries.firstOrNull { normalizeResolution(it).equals(s.screen, true) } ?: "Custom"
                SettingChoice(uiStr(R.string.ui_screen_size), screenChoice, screenEntries) {
                    if (it.equals("Custom", true)) {
                        customScreenSelected = true
                    } else {
                        customScreenSelected = false
                        s.screen = normalizeResolution(it)
                        s.extra("screenSize", s.screen)
                    }
                }
                RevealSection(visible = screenChoice == "Custom") {
                    SettingsDivider()
                    ResolutionField(s.screen) { value ->
                        s.screen = value
                        s.extra("screenSize", value)
                    }
                }
                SettingsDivider()
                val renderer = if (s.perfHint) "Vulkan perf" else "Vulkan"
                SettingChoice(uiStr(R.string.ui_renderer), renderer, listOf("Vulkan", "Vulkan perf")) {
                    s.savePerfHint(it == "Vulkan perf")
                }
                SettingsDivider()
                SettingChoice(
                    uiStr(R.string.ui_surface_format),
                    s.surfaceFormat.label,
                    SurfaceFormat.values().map { it.label }
                ) {
                    s.surfaceFormat = SurfaceFormat.fromLabel(it)
                    s.saveRenderer()
                }
                // UBWC compression only works with RGBA buffers (and only on proprietary Adreno).
                RevealSection(visible = s.surfaceFormat == SurfaceFormat.RGBA) {
                    SettingsDivider()
                    SettingToggle(uiStr(R.string.ui_surface_ubwc), s.surfaceUbwc) {
                        s.surfaceUbwc = it
                        s.saveRenderer()
                    }
                }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_present_mode), s.presentMode, listOf("fifo", "mailbox")) {
                    s.presentMode = it
                    s.saveRenderer()
                }
                catalog?.let { c ->
                    SettingsDivider()
                    SettingMappedChoice(uiStr(R.string.ui_renderer_driver), s.rendererDriver, c.rendererDrivers) {
                        s.rendererDriver = it
                        s.saveRenderer()
                    }
                }
                SettingsDivider()
                // Saved filterMode ids: 0 Bilinear, 1 Nearest, 2 SGSR, 3 SGSR+ (the former FSR mode),
                // 4 Lanczos2, 5 Color Boost, 6 SGSR HQ. Mode 7 (NIS) was removed; the renderer
                // remaps it to SGSR when it loads from old saved settings.
                // Display order: SGSR+ between SGSR and SGSR HQ.
                val filterIds = listOf(0, 1, 2, 3, 6, 4, 5)
                val filters = listOf("Bilinear", "Nearest neighbor", "Snapdragon Super Resolution", "Snapdragon Super Resolution+", "Snapdragon Super Resolution HQ", "Lanczos 2 (16-tap)", "Color Boost")
                SettingChoice(uiStr(R.string.ui_texture_filter), filters[filterIds.indexOf(s.filterMode).coerceAtLeast(0)], filters) {
                    s.filterMode = filterIds[filters.indexOf(it).coerceAtLeast(0)]
                    s.saveRenderer()
                }
            }
            SettingsCard {
                SettingChoice("Graphics Driver", graphicsEntries.firstOrNull { StringUtils.parseIdentifier(it).equals(s.graphicsDriver, true) } ?: s.graphicsDriver, graphicsEntries) {
                    s.selectGraphicsDriver(StringUtils.parseIdentifier(it))
                }
                catalog?.let { c ->
                    SettingsDivider()
                    SettingDriverChoice("Driver Version", s.driverVersion, c.drivers, s.installing, installDriver) {
                        s.driverVersion = it; s.graphics("version", it)
                    }
                }
                SettingsDivider()
                ShortcutVulkanExtensionsV2(context, s.driverVersion, s.blacklistedExtensions) {
                    s.blacklistedExtensions = it; s.graphics("blacklistedExtensions", it)
                }
                RevealSection(visible = isTurnipDriver(s.driverVersion)) {
                    SettingsDivider()
                    SettingChoice("Rendering Mode", s.renderingMode, listOf("None", "Sysmem", "Gmem", "Autotuner Profiled")) { s.applyRenderingMode(it) }
                }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_vulkan_version), s.vulkanVersion, listOf("1.1", "1.2", "1.3", "1.4")) { s.vulkanVersion = it; s.graphics("vulkanVersion", it) }
                SettingsDivider()
                GpuSpoofSettingRow(s.graphicsConfig) { s.replaceGraphicsConfig(it) }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_max_device_memory), s.maxMemory, listOf("0", "512", "1024", "2048", "4096", "8192", "12288", "16384")) {
                    s.maxMemory = it; s.graphics("maxDeviceMemory", it)
                }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_memory_budget_mode), s.memoryBudgetMode, listOf("off", "proportional", "emulated")) {
                    s.memoryBudgetMode = it; s.graphics("memoryBudgetMode", it)
                }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_driver_present_mode), s.graphicsPresentMode, listOf("mailbox", "fifo", "immediate", "relaxed")) {
                    s.graphicsPresentMode = it; s.graphics("presentMode", it)
                }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_disable_present_wait), s.disablePresentWait) { s.disablePresentWait = it; s.graphics("disablePresentWait", if (it) "1" else "0") }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_resource_type), s.resourceType, listOf("auto", "dmabuf", "ahb", "opaque")) { s.resourceType = it; s.graphics("resourceType", it) }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_bcn_emulation), s.bcn, listOf("none", "partial", "full", "auto")) { s.bcn = it; s.graphics("bcnEmulation", it) }
                SettingsDivider()
                SettingChoice(uiStr(R.string.ui_bcn_emulation_type), s.bcnType, listOf("software", "compute")) { s.bcnType = it; s.graphics("bcnEmulationType", it) }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_bcn_emulation_cache), s.bcnCache) { s.bcnCache = it; s.graphics("bcnEmulationCache", if (it) "1" else "0") }
            }
        }

        "Compatibility" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCard {
                val shown = wrapperEntries.firstOrNull { StringUtils.parseIdentifier(it).equals(s.wrapper, true) } ?: s.wrapper
                SettingChoice(uiStr(R.string.dxwrapper), shown, wrapperEntries) { s.wrapper = StringUtils.parseIdentifier(it); s.extra("dxwrapper", s.wrapper) }
                if (s.wrapper.contains("dxvk", true)) {
                    catalog?.let { c ->
                        val dxvkCatalog = filterDxvkForVkd3d(c.dxvk, s.vkd3dVersion)
                        SettingsDivider()
                        SettingInstallChoice(uiStr(R.string.ui_dxvk_version), s.dxvkVersion, dxvkCatalog, s.installing, "DXVK",
                            { v -> installRuntime("DXVK", v) { installed -> s.selectDxvkVersion(installed) } }) { s.selectDxvkVersion(it) }
                        SettingsDivider()
                        SettingInstallChoice(uiStr(R.string.ui_vkd3d_version), s.vkd3dVersion, c.vkd3d, s.installing, "VKD3D",
                            { v -> installRuntime("VKD3D", v) { installed ->
                                s.vkd3dVersion = installed
                                s.wrapperValue("vkd3dVersion", installed)
                                if (isVkd3dEnabled(installed) && !isDxvkCompatibleWithVkd3d(s.dxvkVersion)) {
                                    pickCompatibleInstalledDxvk(c.dxvk)?.let(s::selectDxvkVersion)
                                }
                            } }) {
                            s.vkd3dVersion = it
                            s.wrapperValue("vkd3dVersion", it)
                            if (isVkd3dEnabled(it) && !isDxvkCompatibleWithVkd3d(s.dxvkVersion)) {
                                pickCompatibleInstalledDxvk(c.dxvk)?.let(s::selectDxvkVersion)
                            }
                        }
                    }
                    SettingsDivider()
                    SettingChoice(uiStr(R.string.ui_vkd3d_feature_level), s.vkd3dLevel, listOf("12_0", "12_1", "12_2", "11_1", "11_0", "10_1", "10_0", "9_3", "9_2", "9_1")) { s.vkd3dLevel = it; s.wrapperValue("vkd3dLevel", it) }
                    SettingsDivider()
                    SettingText(uiStr(R.string.ui_frame_rate), s.frameRate) { s.frameRate = it.filter(Char::isDigit).take(4); s.wrapperValue("framerate", s.frameRate.ifBlank { "0" }) }
                    SettingsDivider()
                    SettingToggle(uiStr(R.string.ui_dxvk_max_frame_latency), s.maxFrameLatency) { s.maxFrameLatency = it; s.wrapperValue("maxFrameLatency", if (it) "1" else "0") }
                    SettingsDivider()
                    SettingChoice(uiStr(R.string.ui_dxvk_anisotropic_filtering), DXVKConfig.ANISOTROPY_LABELS.getOrElse(DXVKConfig.ANISOTROPY_VALUES.indexOf(readConfig(s.wrapperConfig, "anisotropy", ','))) { DXVKConfig.ANISOTROPY_LABELS[0] }, DXVKConfig.ANISOTROPY_LABELS.toList()) {
                        s.wrapperValue("anisotropy", DXVKConfig.ANISOTROPY_VALUES[DXVKConfig.ANISOTROPY_LABELS.indexOf(it).coerceAtLeast(0)])
                    }
                    SettingsDivider()
                    SettingChoice(uiStr(R.string.ui_dxvk_texture_sharpness), DXVKConfig.LOD_BIAS_LABELS.getOrElse(DXVKConfig.LOD_BIAS_VALUES.indexOf(readConfig(s.wrapperConfig, "lodBias", ','))) { DXVKConfig.LOD_BIAS_LABELS[0] }, DXVKConfig.LOD_BIAS_LABELS.toList()) {
                        s.wrapperValue("lodBias", DXVKConfig.LOD_BIAS_VALUES[DXVKConfig.LOD_BIAS_LABELS.indexOf(it).coerceAtLeast(0)])
                    }
                    val asyncMode = dxvkAsyncMode(s.dxvkVersion)
                    RevealSection(visible = asyncMode != DxvkAsyncMode.NONE) {
                        SettingsDivider()
                        SettingToggle(uiStr(R.string.ui_async), s.async) { s.async = it; s.wrapperValue("async", if (it) "1" else "0") }
                    }
                    RevealSection(visible = asyncMode == DxvkAsyncMode.GPL_ASYNC) {
                        SettingsDivider()
                        SettingToggle(uiStr(R.string.ui_async_cache), s.asyncCache) { s.asyncCache = it; s.wrapperValue("asyncCache", if (it) "1" else "0") }
                    }
                    SettingsDivider()
                    DDrawWrapperChoice(s.ddrawWrapper) { s.ddrawWrapper = it; s.wrapperValue("ddrawrapper", it) }
                } else {
                    SettingsDivider()
                    SettingToggle("CSMT", s.csmt) { s.csmt = it; s.wrapperValue("csmt", if (it) "3" else "0") }
                    SettingsDivider()
                    SettingToggle(uiStr(R.string.strict_shader_math), s.strictShaderMath) { s.strictShaderMath = it; s.wrapperValue("strict_shader_math", if (it) "1" else "0") }
                    SettingsDivider()
                    SettingChoice(uiStr(R.string.ui_offscreen_rendering_mode), s.offscreenMode, listOf("fbo", "backbuffer")) { s.offscreenMode = it; s.wrapperValue("OffscreenRenderingMode", it) }
                    SettingsDivider()
                    SettingChoice(uiStr(R.string.ui_wine_renderer), s.wineRenderer, listOf("vulkan", "gl")) { s.wineRenderer = it; s.wrapperValue("renderer", it) }
                    SettingsDivider()
                    SettingText(uiStr(R.string.ui_video_memory), s.videoMemory) { s.videoMemory = it.filter(Char::isDigit).take(6); s.wrapperValue("videoMemorySize", s.videoMemory) }
                }
            }
            SettingsCard {
                if (s.arm64) {
                    SettingChoice(uiStr(R.string.ui_32_bit_emulator), s.emulator, listOf("FEXCore", "WOWBox64")) {
                        s.emulator = it; s.extra("emulator", if (it == "FEXCore") "FEXCore" else "Box64")
                    }
                    SettingsDivider()
                    val x64Choices = mapOf(
                        "" to uiStr(R.string.ui_container_default_emulator, emulator64Labels.getValue(s.container.emulator64))
                    ) + emulator64Labels
                    SettingMappedChoice(uiStr(R.string.ui_64_bit_emulator), s.emulator64Override, x64Choices) {
                        s.emulator64Override = it
                        s.extra(Container.EXTRA_EMULATOR64, it.ifBlank { null })
                    }
                    val fex64 = s.emulator64 == Container.DEFAULT_EMULATOR
                    RevealSection(visible = fex64 || s.emulator == Container.DEFAULT_EMULATOR) {
                        catalog?.let { c ->
                            SettingsDivider()
                            SettingInstallChoice(uiStr(if (fex64) R.string.ui_fexcore_version else R.string.ui_fexcore_version_32), s.fexVersion, c.fex, s.installing, "FEXCore",
                                { v -> installRuntime("FEXCore", v) { installed -> s.fexVersion = installed; s.extra("fexcoreVersion", installed) } }) {
                                s.fexVersion = it; s.extra("fexcoreVersion", it)
                            }
                        }
                        SettingsDivider()
                        SettingMappedChoice(uiStr(if (fex64) R.string.fexcore_preset else R.string.ui_fexcore_preset_32), s.fexPreset, fexPresets) { s.fexPreset = it; s.extra("fexcorePreset", it) }
                    }
                    RevealSection(visible = ForceSsbs.isSupportedWine(s.container.getWineVersion())) {
                        SettingsDivider()
                        SettingToggle(uiStr(R.string.ui_force_ssbs), s.forceSsbs) { s.forceSsbs = it; s.extra("forceSsbs", if (it) "1" else "0") }
                    }
                }
                RevealSection(visible = !s.arm64 || s.emulator == "WOWBox64") {
                    catalog?.let { c ->
                        val versionCatalog = if (s.arm64) c.wow else c.box
                        val type = if (s.arm64) "WOWBox64" else "Box64"
                        SettingsDivider()
                        SettingInstallChoice(uiStr(R.string.ui_version, type), s.boxVersion, versionCatalog, s.installing, type,
                            { v -> installRuntime(type, v) { installed -> s.boxVersion = installed; s.extra("box64Version", installed) } }) {
                            s.boxVersion = it; s.extra("box64Version", it)
                        }
                    }
                }
                RevealSection(visible = !s.arm64 || s.emulator == "WOWBox64" || s.emulator64 == Container.EMULATOR64_BOX64EC) {
                    SettingsDivider()
                    SettingMappedChoice(uiStr(R.string.box64_preset), s.boxPreset, boxPresets) { s.boxPreset = it; s.extra("box64Preset", it) }
                }
            }
        }

        "Input" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCard {
                SettingMappedChoice(uiStr(R.string.ui_controls_profile), s.controlsProfile, profiles) { s.controlsProfile = it; s.extra("controlsProfile", it.takeUnless { id -> id == "0" }) }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_exclusive_input), s.exclusive) {
                    s.exclusive = it
                    if (!it) { s.xinput = true; s.dinput = true } else if (s.xinput && s.dinput) s.dinput = false
                    s.saveInput()
                }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_enable_xinput), s.xinput, s.exclusive) { s.xinput = it; if (s.exclusive && it && s.dinput) s.dinput = false; s.saveInput() }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_enable_dinput), s.dinput, s.exclusive) { s.dinput = it; if (s.exclusive && it && s.xinput) s.xinput = false; s.saveInput() }
                SettingsDivider()
                val touchModes = listOf(uiStr(R.string.ui_trackpad), uiStr(R.string.ui_touchscreen), uiStr(R.string.ui_off))
                SettingChoice(uiStr(R.string.ui_touch_mode), touchModes[s.touchMode.coerceIn(0, 2)], touchModes) { selected ->
                    s.touchMode = touchModes.indexOf(selected).coerceAtLeast(0)
                    if (s.touchMode == 2) {
                        s.extra("disableMouse", "1")
                    } else {
                        s.extra("disableMouse", null)
                        s.extra("simTouchScreen", if (s.touchMode == 1) "1" else "0")
                    }
                }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_relative_mouse), s.relativeMouse) { s.relativeMouse = it; s.extra("enableRelativeMouse", if (it) "1" else null) }
                // Touch-surface only, so hidden while Touch Mode is Off (value kept).
                RevealSection(visible = s.touchMode != 2) {
                    SettingsDivider()
                    // Mouse input keeps working; only the drawn cursor overlay is hidden
                    // (games with their own software cursor, titles that never hide the Windows one).
                    SettingToggle(uiStr(R.string.ui_hide_cursor), s.hideCursor) { s.hideCursor = it; s.extra("hideCursor", if (it) "1" else null) }
                    SettingsDivider()
                    SettingToggle(uiStr(R.string.ui_tap_to_click), s.tapToClick) { s.tapToClick = it; s.extra("tapToClick", if (it) null else "0") }
                }
            }
        }

        "Environment" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EnvironmentVariablesEditor(s.envVars, onChanged = { s.setEnvironment(it) })
            if (s.hasOwnEnvironment) {
                // The shortcut keeps its own copy of the variables; this makes it follow the
                // container's list again (and pick up later changes made there).
                TextButton(
                    onClick = { s.resetEnvironmentToContainer() },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(uiStr(R.string.ui_reset_to_container_variables)) }
            }
        }

        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCard {
                val startupEntries = listOf(
                    uiStr(R.string.ui_load_all_services),
                    uiStr(R.string.ui_load_essential_services),
                    uiStr(R.string.ui_stop_all_services)
                )
                SettingChoice(uiStr(R.string.ui_startup_selection), startupEntries[s.startup], startupEntries) {
                    s.startup = startupEntries.indexOf(it).coerceAtLeast(0); s.extra("startupSelection", s.startup.toString())
                }
            }
            SettingsCard {
                SettingToggle(uiStr(R.string.ui_sync_cpu_topology), s.syncCpu) { s.syncCpu = it; s.saveCpu() }
                SettingsDivider()
                SettingToggle(uiStr(R.string.ui_thread_placement), s.threadPlacement) { s.threadPlacement = it; s.saveCpu() }
                SettingsDivider()
                if (GpuTurbo.isSupported()) {
                    SettingToggle(uiStr(R.string.ui_gpu_turbo_menu), s.gpuTurboMenu) { s.gpuTurboMenu = it; s.saveCpu() }
                    SettingsDivider()
                }
                CpuSelectorRow(uiStr(R.string.processor_affinity), s.cpu) { index, checked -> s.cpu[index] = checked; s.saveCpu() }
            }
            SettingsCard {
                SettingChoice(uiStr(R.string.ui_sharpness_effect), s.sharpnessEffect, listOf("None", "CAS", "DLS")) {
                    s.sharpnessEffect = it; s.extra("sharpnessEffect", it)
                }
                RevealSection(visible = s.sharpnessEffect != "None") {
                    SettingsDivider()
                    SharpnessSliderV2(uiStr(R.string.ui_sharpness_level), s.sharpnessLevel) {
                        s.sharpnessLevel = it; s.extra("sharpnessLevel", it)
                    }
                    SettingsDivider()
                    SharpnessSliderV2(uiStr(R.string.ui_sharpness_denoise), s.sharpnessDenoise) {
                        s.sharpnessDenoise = it; s.extra("sharpnessDenoise", it)
                    }
                }
            }
            ExecArgumentsEditorV2(s.execArgs) {
                s.execArgs = it; s.extra("execArgs", it.ifBlank { null })
            }
            SettingsCard {
                shortcutComponentRowsV2.forEachIndexed { index, (key, label) ->
                    val entries = listOf(uiStr(R.string.ui_builtin_wine), uiStr(R.string.ui_native_windows))
                    val selected = entries[(s.components[key] ?: 0).coerceIn(0, 1)]
                    SettingChoice(label, selected, entries) {
                        s.components[key] = entries.indexOf(it).coerceAtLeast(0); s.saveComponents()
                    }
                    if (index != shortcutComponentRowsV2.lastIndex) SettingsDivider()
                }
            }
        }
    }
}

@Composable
private fun SharpnessSliderV2(label: String, value: String, onChanged: (String) -> Unit) {
    val numeric = value.toFloatOrNull()?.coerceIn(0f, 100f) ?: 100f
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(numeric.roundToInt().toString(), fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = numeric,
            onValueChange = { onChanged(it.roundToInt().coerceIn(0, 100).toString()) },
            valueRange = 0f..100f,
            colors = accentSliderColors()
        )
    }
}

@Composable
private fun ExecArgumentsEditorV2(value: String, onChanged: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingsCard {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onChanged,
                label = { Text(uiStr(R.string.ui_exec_arguments)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = WinZShapes.Small
            )
            Box {
                IconButton(onClick = { open = true }) { Icon(TablerIcons.DotsVertical, null) }
                DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    shape = WinZShapes.Medium,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    val accent = controlAccentColor()
                    execArgumentPresetsV2.forEach { arg ->
                        val alreadyAdded = value.split(' ').contains(arg)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    arg,
                                    color = if (alreadyAdded) accent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (alreadyAdded) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            trailingIcon = { if (alreadyAdded) Icon(TablerIcons.Check, null, tint = accent) },
                            onClick = {
                                if (!alreadyAdded) onChanged(listOf(value.trim(), arg).filter(String::isNotBlank).joinToString(" "))
                                open = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutVulkanExtensionsV2(context: Context, driver: String, blacklisted: String, onChanged: (String) -> Unit) {
    val extensions = remember(driver) { runCatching { GPUInformation.enumerateExtensions(driver, context).toList().sorted() }.getOrDefault(emptyList()) }
    if (extensions.isEmpty()) {
        SettingText(uiStr(R.string.ui_disabled_vulkan_extensions), blacklisted, 2) { onChanged(it.replace(" ", "")) }
        return
    }
    val disabled = parseExtensionBlacklist(blacklisted)
    val enabledCount = extensions.count { it !in disabled }
    var showDialog by remember { mutableStateOf(false) }
    Surface(
        onClick = { showDialog = true },
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(uiStr(R.string.ui_vulkan_extensions), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(uiStr(R.string.ui_of_enabled, enabledCount, extensions.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        }
    }
    // Was ThemedAlertHost.multiChoice: that inserts its overlay into the hosting Activity's
    // android.R.id.content, which sits *behind* the separate full-screen ComponentDialog window
    // this editor is shown in (see ShortcutSettingsComposeDialog) — so tapping this row never
    // showed anything. ThemedDialog uses Compose's own Dialog(), which attaches to whichever
    // window is currently hosting the composition, so it renders correctly here too.
    if (showDialog) {
        VulkanExtensionsDialog(
            extensions = extensions,
            blacklisted = blacklisted,
            onDismiss = { showDialog = false },
            onDone = {
                showDialog = false
                onChanged(it)
            }
        )
    }
}

private fun loadShortcutSoundFontsV2(context: Context): List<String> {
    val result = linkedSetOf(uiStr(R.string.disabled), MidiManager.DEFAULT_SF2_FILE)
    MidiManager.getSoundFontDir(context).listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }?.forEach { result.add(it.name) }
    return result.toList()
}

private fun parseShortcutComponentsV2(raw: String): Map<String, Int> {
    val result = mutableMapOf<String, Int>()
    raw.split(',').forEach { token ->
        val split = token.indexOf('=')
        if (split > 0) result[token.substring(0, split)] = token.substring(split + 1).toIntOrNull()?.coerceIn(0, 1) ?: 0
    }
    shortcutComponentRowsV2.forEach { (key, _) -> result.putIfAbsent(key, 0) }
    return result
}

private sealed class ShortcutRenameResult {
    object Unchanged : ShortcutRenameResult()
    object NameTaken : ShortcutRenameResult()
    object Failed : ShortcutRenameResult()
    class Renamed(val newName: String) : ShortcutRenameResult()
}

private fun renameShortcutV2(shortcut: Shortcut, requested: String): ShortcutRenameResult {
    val clean = requested.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
    if (clean.isBlank() || clean == shortcut.name) return ShortcutRenameResult.Unchanged

    val parent = shortcut.file.parentFile
    val oldName = shortcut.name
    val ext = shortcut.file.extension.takeIf { it.isNotBlank() } ?: "desktop"
    val target = File(parent, "$clean.$ext")
    if (target.exists()) return ShortcutRenameResult.NameTaken
    if (!shortcut.file.renameTo(target)) return ShortcutRenameResult.Failed
    shortcut.movePipelineCache(shortcut.container, target)

    val oldLink = File(parent, "$oldName.lnk")
    if (oldLink.isFile) {
        val newLink = File(parent, "$clean.lnk")
        if (!newLink.exists()) oldLink.renameTo(newLink)
    }
    return ShortcutRenameResult.Renamed(clean)
}

private fun renderingModeOf(env: String): String {
    val tuDebug = envValue(env, "TU_DEBUG")?.split(',').orEmpty()
    return when {
        envValue(env, "TU_AUTOTUNE_ALGO").equals("profiled", true) -> "Autotuner Profiled"
        tuDebug.any { it.trim().equals("gmem", true) } -> "Gmem"
        tuDebug.any { it.trim().equals("sysmem", true) } -> "Sysmem"
        else -> "None"
    }
}
