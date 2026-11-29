package com.winlator.cmod.steam

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.ui.library.SteamGameSheet
import com.winlator.cmod.ui.theme.TablerIcons
import com.winlator.cmod.ui.theme.WinZOverlayTheme
import com.winlator.cmod.ui.theme.WinZProgressBar
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.ui.theme.destructiveColor
import com.winlator.cmod.ui.theme.hairlineColor
import com.winlator.cmod.ui.uiStr
import java.io.File

object SteamSheets {
    @Composable fun MenuEntries(context: Context, dismiss: () -> Unit) {
        listOf(uiStr(R.string.steam_ui_manage_games) to TablerIcons.DeviceGamepad2, uiStr(R.string.steam_ui_manage_downloads) to TablerIcons.Download).forEachIndexed { index, (title, icon) ->
            DropdownMenuItem(text = { Text(title) }, leadingIcon = { Icon(icon, null) }, onClick = {
                dismiss(); context.startActivity(Intent(context, SteamActivity::class.java).putExtra("steam_tab", index))
            })
        }
    }

    fun game(context: Context, id: Int) {
        val activity = context as? AppCompatActivity ?: return
        if (!SteamSettings.enabled(activity)) return
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val tag = "steam-game-sheet"
        if (root.findViewWithTag<View>(tag) != null) return
        activity.startForegroundService(Intent(activity, SteamService::class.java))
        val view = ComposeView(activity).apply {
            this.tag = tag
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        }
        view.setContent {
            WinZOverlayTheme {
                Game(activity, id, observeSteam()) { root.removeView(view) }
            }
        }
        root.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    @Composable
    internal fun Game(activity: AppCompatActivity, id: Int, state: SteamUiSnapshot, onClosed: () -> Unit) {
        val revision = SteamGames.version
        val installed = remember(id, revision) { File(activity.filesDir, "steam-library/$id.json").isFile }
        val game = rememberSteamGameSnapshot(activity, id)
        val title = cachedSteamGameName(id)
            ?: game.info.optJSONObject("common")?.optString("name")?.takeIf { it.isNotBlank() }
            ?: state.name.takeIf { state.id == id && it.isNotBlank() }
            ?: uiStr(R.string.steam_ui_game)
        val currentTitle by rememberUpdatedState(title)
        var favorite by remember(id) {
            mutableStateOf(activity.getSharedPreferences("steam-settings", 0).getBoolean("favorite-$id", false))
        }
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(id) {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }

        SteamGameSheet(title, onClosed) { dismiss ->
            val actions = remember(activity, id) { SteamDetailController(activity, id, { currentTitle }, dismiss) }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SteamGameArt(id, installed, Modifier.size(40.dp, 54.dp).clip(WinZShapes.Small), cover = true)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = {
                    favorite = !favorite
                    actions.onFavorite(favorite)
                }) {
                    Icon(
                        if (favorite) TablerIcons.HeartFilled else TablerIcons.Heart,
                        uiStr(if (favorite) R.string.steam_ui_unfavorite else R.string.steam_ui_favorite),
                        tint = if (favorite) controlAccentColor() else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (installed) InstalledGameMenu(actions)
            }
            Spacer(Modifier.height(8.dp))
            if (installed) {
                InstalledGameLaunch(activity, id, state, actions)
            } else {
                val paused = state.id == id && state.downloadPending && !state.downloading
                SteamAccentButton(
                    uiStr(if (paused) R.string.steam_ui_resume else R.string.steam_ui_download),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    enabled = state.signedIn && !state.downloading && !state.gameActive && state.installRequestId == 0,
                    icon = if (paused) TablerIcons.PlayerPlay else TablerIcons.Download
                ) {
                    if (paused) SteamSession.resumeDownload(id) else SteamSession.install(id)
                }
            }
            if (state.downloading && state.id == id) SteamDownloadPanel(state)
            else if (state.installRequestId == id) {
                WinZProgressBar(null, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            } else if (state.installErrorAppId == id && state.installError.isNotBlank() && state.signedIn) {
                Text(state.installError, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } else if (!state.signedIn) {
                Text(steamStatusText(state.status), Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(max = 48.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!state.restoring && !state.gameActive) SteamSecondaryButton(
                    uiStr(if (state.savedAccount) R.string.steam_ui_retry_connection else R.string.steam_ui_connect),
                    Modifier.padding(horizontal = 16.dp), icon = if (state.savedAccount) TablerIcons.Refresh else TablerIcons.BrandSteam
                ) {
                    if (state.savedAccount) SteamSession.reconnect()
                    else {
                        dismiss()
                        activity.startActivity(Intent(activity, SteamActivity::class.java))
                    }
                }
            }
            SteamStoreDetails(id, installed, state, game, onManageSaves = actions::onSaves)
        }
    }
}

@Composable
private fun InstalledGameMenu(actions: SteamDetailController) {
    var expanded by remember { mutableStateOf(false) }
    val entries = listOf(
        Triple(R.string.ui_configure, TablerIcons.Settings, actions::onConfigure),
        Triple(R.string.ui_enter_container, TablerIcons.Server, actions::onArguments),
        Triple(R.string.ui_add_to_home, TablerIcons.Home, actions::onHome),
        Triple(R.string.steam_ui_uninstall, TablerIcons.Trash, actions::onRemove)
    )
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(TablerIcons.DotsVertical, uiStr(R.string.steam_ui_options))
        }
        SteamMenu(expanded, { expanded = false }) {
            for ((label, icon, action) in entries) {
                val color = if (label == R.string.steam_ui_uninstall) destructiveColor() else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    text = { Text(uiStr(label), color = color) },
                    leadingIcon = { Icon(icon, null, tint = color) },
                    onClick = {
                        expanded = false
                        action()
                    }
                )
            }
        }
    }
}

@Composable
private fun InstalledGameLaunch(context: Context, id: Int, state: SteamUiSnapshot, actions: SteamDetailController) {
    val mode = SteamSettings.mode(context, id)
    val offline = SteamSettings.clientOffline(context, id)
    val progress = SteamLaunch.modeStatus(id)
    val enabled = progress?.busy != true && !state.gameActive
    var expanded by remember { mutableStateOf(false) }
    val modes = listOf(
        "RealSteam" to R.string.steam_ui_client,
        "RealSteamOffline" to R.string.steam_ui_client_offline,
        "Goldberg" to R.string.steam_ui_offline
    )
    val selected = if (mode == "RealSteam" && offline) "RealSteamOffline" else mode
    val label = modes.firstOrNull { it.first == selected }?.second ?: R.string.steam_ui_offline
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SteamAccentButton(uiStr(label), Modifier.weight(1f), enabled, TablerIcons.PlayerPlay, onClick = actions::onPlay)
            LaunchOption(TablerIcons.FolderOpen, uiStr(R.string.steam_ui_choose_exe), enabled, actions::onSteamExecutable)
            Box {
                LaunchOption(TablerIcons.ChevronDown, uiStr(R.string.steam_ui_launch), enabled) { expanded = true }
                SteamMenu(expanded, { expanded = false }) {
                    for ((value, name) in modes) {
                        SteamChoiceItem(uiStr(name), selected == value) {
                            expanded = false
                            actions.onSteamMode(value)
                        }
                    }
                }
            }
        }
        if (progress?.busy == true) {
            WinZProgressBar(if (progress.total > 0) (progress.done.toFloat() / progress.total).coerceIn(0f, 1f) else null)
            Text(uiStr(when (progress.stage) {
                "download" -> R.string.steam_mode_downloading
                "verify" -> R.string.steam_mode_verifying
                "extract" -> R.string.steam_mode_extracting
                "client" -> R.string.steam_mode_client
                else -> R.string.steam_mode_preparing
            }), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (progress != null && progress.error.isNotBlank()) {
            Text(progress.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LaunchOption(icon: ImageVector, description: String, enabled: Boolean, click: () -> Unit) {
    Surface(
        onClick = click, enabled = enabled, modifier = Modifier.size(48.dp),
        shape = WinZShapes.Medium, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .42f),
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, description, Modifier.size(22.dp), tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else .38f))
        }
    }
}
