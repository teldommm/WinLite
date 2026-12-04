package com.winlator.cmod.steam

import com.winlator.cmod.ui.theme.ThemedDialogDismissAction
import com.winlator.cmod.ui.theme.ThemedDialogMessage
import com.winlator.cmod.ui.theme.ThemedDialogScrollBody
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.winlator.cmod.ui.theme.WinZShapes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.ui.filemanager.FilePickerDialog
import com.winlator.cmod.ui.theme.RevealSection
import com.winlator.cmod.ui.theme.TablerIcons
import com.winlator.cmod.ui.uiStr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class StoreSettingsActivity : ImmersiveSteamActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); supportActionBar?.hide()
        setContent { StoreTheme {
            var error by remember { mutableStateOf("") }
            var tier by remember { mutableIntStateOf(SteamDownloadSettings.tier(this)) }
            var speedMenu by remember { mutableStateOf(false) }
            var rateLimit by remember { mutableLongStateOf(SteamDownloadSettings.rateLimit(this)) }
            var rateLimitOpen by remember { mutableStateOf(false) }
            var help by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            val activity = this@StoreSettingsActivity
            var folder by remember { mutableStateOf(SteamStorage.root(activity).path) }
            var updatingFolder by remember { mutableStateOf(false) }
            fun updateFolder(directory: File) {
                if (updatingFolder) return
                updatingFolder = true
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { SteamStorage.setRoot(activity, directory) }
                        }
                        error = result.exceptionOrNull()?.message.orEmpty()
                        folder = SteamStorage.root(activity).path
                    } finally {
                        updatingFolder = false
                    }
                }
            }
            fun chooseDownloadFolder() {
                val blocked = runCatching { SteamStorage.checkRootChangeAllowed() }.exceptionOrNull()
                if (blocked != null) {
                    error = blocked.message.orEmpty()
                    return
                }
                // Select the parent because SteamStorage creates the WinLiteSteam subfolder.
                val start = File(folder).let { if (it.name == "WinLiteSteam") it.parentFile else it }
                FilePickerDialog.showFolder(
                    activity,
                    uiStr(R.string.steam_store_location),
                    FilePickerDialog.nearestDir(start?.path)
                ) { updateFolder(it) }
            }
            fun speedLabel(index: Int) = uiStr(when (index) { 0 -> R.string.steam_ui_slow; 3 -> R.string.steam_ui_blazing; else -> R.string.steam_ui_fast })
            val enabled = SteamSettings.enabled(this@StoreSettingsActivity)
            Column(Modifier.fillMaxSize().storeBackground().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
                SteamTopBar("Steam", onBack = { finish() })
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    StoreSection {
                        SteamToggleRow(TablerIcons.BrandSteam, uiStr(R.string.steam_ui_integration), uiStr(R.string.steam_integration_short), enabled) { value ->
                            error = runCatching { SteamSettings.setEnabled(this@StoreSettingsActivity, value) }.exceptionOrNull()?.message.orEmpty()
                            if (!value) help = uiStr(R.string.steam_ui_disabled_help)
                        }
                    }
                    if (error.isNotEmpty()) Text(steamStatusText(error), Modifier.padding(horizontal = 3.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    RevealSection(enabled) {
                      Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        SteamSectionTitle(uiStr(R.string.steam_store_features))
                        StoreSection {
                            listOf("achievement-notifications" to R.string.steam_achievement_notifications, "achievement-sync" to R.string.steam_achievement_sync, "social" to R.string.steam_friends).forEachIndexed { index, (key, label) ->
                                var checked by remember(key) { mutableStateOf(getSharedPreferences("steam-settings", 0).getBoolean(key, key == "achievement-notifications")) }
                                if (index > 0) SteamDivider()
                                SteamToggleRow(when (key) { "social" -> TablerIcons.Users; "achievement-sync" -> TablerIcons.Refresh; else -> TablerIcons.Trophy }, uiStr(label), null, checked, enabled = !SteamSession.gameActive) { value ->
                                    checked = value; getSharedPreferences("steam-settings", 0).edit().putBoolean(key, value).apply()
                                    if (key == "social") SteamSession.work { SteamSession.session?.setAutoPersonaOnline(value); SteamSession.session?.setPersonaState(if (value) 1 else 0); if (value) SteamSocial.appEvent(this@StoreSettingsActivity) }
                                    if (key == "achievement-sync" && value) SteamAchievements.syncPending(this@StoreSettingsActivity)
                                }
                            }
                            SteamDivider()
                            SteamRow(
                                TablerIcons.FolderOpen,
                                uiStr(R.string.steam_store_location),
                                folder,
                                enabled = !updatingFolder,
                                onClick = ::chooseDownloadFolder
                            )
                        }
                        StoreSection {
                            Box {
                                SteamRow(TablerIcons.Gauge, uiStr(R.string.steam_ui_download_speed), speedLabel(tier), onClick = { speedMenu = true },
                                    trailing = { Icon(TablerIcons.ChevronDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
                                SteamMenu(speedMenu, { speedMenu = false }) {
                                    SteamDownloadSettings.tiers.forEach { index -> SteamChoiceItem(speedLabel(index), index == tier) { tier = index; SteamDownloadSettings.setTier(this@StoreSettingsActivity, index); speedMenu = false } }
                                }
                            }
                            SteamDivider()
                            SteamRow(
                                TablerIcons.Gauge,
                                uiStr(R.string.steam_download_limit),
                                if (rateLimit == 0L) uiStr(R.string.steam_download_unlimited)
                                else uiStr(R.string.steam_download_limit_value, SteamDownloadSettings.rateLimitText(rateLimit)),
                                onClick = { rateLimitOpen = true }
                            )
                        }
                      }
                    }
                }
            }
            if (rateLimitOpen) {
                var input by remember { mutableStateOf(SteamDownloadSettings.rateLimitText(rateLimit)) }
                val bytes = SteamDownloadSettings.parseRateLimit(input)
                SteamDialog(onDismissRequest = { rateLimitOpen = false }, cardWidth = 340.dp) {
                    ThemedDialogScrollBody {
                        ThemedDialogMessage(uiStr(R.string.steam_download_limit_hint))
                        OutlinedTextField(
                            value = input,
                            onValueChange = { if (it.length <= 8) input = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(uiStr(R.string.steam_download_limit)) },
                            singleLine = true,
                            shape = WinZShapes.Medium,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SteamSecondaryButton(uiStr(R.string.cancel), Modifier.weight(1f)) { rateLimitOpen = false }
                        SteamPrimaryButton(uiStr(R.string.ok), Modifier.weight(1f), enabled = bytes != null) {
                            bytes?.let {
                                SteamDownloadSettings.setRateLimit(activity, it)
                                rateLimit = it
                                rateLimitOpen = false
                            }
                        }
                    }
                }
            }
            if (help.isNotBlank()) SteamDialog(onDismissRequest = { help = "" }, cardWidth = 300.dp) {
                ThemedDialogScrollBody { ThemedDialogMessage(help) }
                Spacer(Modifier.height(12.dp))
                ThemedDialogDismissAction(onDismiss = { help = "" })
            }
        } }
    }
}
