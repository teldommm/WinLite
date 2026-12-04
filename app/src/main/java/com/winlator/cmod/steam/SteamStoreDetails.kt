package com.winlator.cmod.steam

import com.winlator.cmod.ui.theme.TablerIcons
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.R
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.ui.uiStr
import com.winlator.cmod.ui.library.GameStats
import com.winlator.cmod.ui.library.GameStatsLoader
import com.winlator.cmod.ui.settings.SettingToggle
import com.winlator.cmod.ui.settings.SettingsCard
import com.winlator.cmod.ui.settings.SettingsDivider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal object SteamStoreMetadata {
    fun fetch(id: Int): JSONObject {
        val connection = URL("https://store.steampowered.com/api/appdetails?appids=$id&cc=us&l=english").openConnection() as HttpURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/json")
        return try {
            if (connection.responseCode != 200) return JSONObject()
            val text = connection.inputStream.bufferedReader().use { it.readText().take(1500000) }
            JSONObject(text).optJSONObject(id.toString())?.optJSONObject("data") ?: JSONObject()
        } finally { connection.disconnect() }
    }
    fun cloudListing(id: Int): JSONObject {
        val future = CompletableFuture<JSONObject>()
        SteamSession.work {
            try {
                check(SteamSession.signedIn && !SteamSession.gameActive)
                future.complete(JSONObject(SteamSession.session?.getCloudFileList(id) ?: error("Steam Cloud unavailable")))
            } catch (error: Throwable) { future.completeExceptionally(error) }
        }
        return future.get(35, TimeUnit.SECONDS)
    }
}

// What the sheet read last time for a game (PICS info + store page). Opening the sheet again shows it at once,
// so Version / Language and the text do not appear (and shift everything) on every open; it is refreshed behind.
private val detailsCache = java.util.concurrent.ConcurrentHashMap<String, Pair<JSONObject, JSONObject>>()

@Composable
internal fun SteamStoreDetails(
    id: Int,
    installed: Boolean,
    state: SteamUiSnapshot,
    game: SteamGameSnapshot,
    onManageSaves: () -> Unit
) {
    val context = LocalContext.current
    var tab by rememberSaveable(id) { mutableIntStateOf(0) }
    var branch by remember(id) { mutableStateOf(SteamInstallOptions.branch(context, id)) }
    var language by remember(id) { mutableStateOf(SteamInstallOptions.language(context, id)) }
    var branchMenu by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }
    val cacheKey = "$id-$installed"
    val gameRevision = SteamGames.version
    val loaded by produceState<Pair<JSONObject, JSONObject>?>(detailsCache[cacheKey], id, state.signedIn, state.gameActive, installed, gameRevision) {
        val fresh = withContext(Dispatchers.IO) {
            Pair(
                runCatching { if (state.signedIn && !state.gameActive) SteamSession.info(id) else JSONObject() }.getOrDefault(JSONObject()),
                runCatching { SteamStoreMetadata.fetch(id) }.getOrDefault(JSONObject())
            )
        }
        // A failed refresh (offline, signed out) must not blank what was already shown.
        if (fresh.second.length() > 0 || fresh.first.length() > 0 || value == null) value = fresh
        if (fresh.second.length() > 0) detailsCache[cacheKey] = fresh
    }
    val dataReady = loaded != null
    val installedRecord = game.info
    val pics = loaded?.first?.takeIf { it.length() > 0 } ?: installedRecord
    val store = loaded?.second ?: JSONObject()
    val branches = remember(pics) { SteamCatalog.branches(pics) }
    val languages = remember(pics) { SteamCatalog.languages(pics) }
    val inventory = remember(state.entitlementLibrary) { JSONObject(state.entitlementLibrary) }
    val licensesReady = state.signedIn && SteamCatalog.packageMetadataReady(inventory)
    val canChangeInstall = !state.downloading && !state.gameActive && state.installRequestId == 0
    var excludedDlc by remember(id) { mutableStateOf(SteamInstallOptions.excludedDlc(context, id)) }
    val ownedDlc = remember(inventory) { SteamCatalog.ownedAppIds(inventory) }
    val downloadableDlc = remember(pics, language) { SteamCatalog.dlcDepotApps(pics, language).values.toSet() }
    val selectableDlc = remember(downloadableDlc, ownedDlc) { downloadableDlc.intersect(ownedDlc) }
    val selectedDlc = selectableDlc - excludedDlc
    val installedDlc = remember(installedRecord) { SteamCatalog.installedDlcIds(installedRecord) }
    val estimate by produceState<SteamCatalog.DepotSizes?>(null, installed, pics, branch, language, inventory,
        state.signedIn, state.gameActive, selectedDlc) {
        value = null
        if (!installed) value = withContext(Dispatchers.IO) {
            runCatching {
                val lookup = if (state.signedIn && !state.gameActive) SteamSession::info else null
                val depots = SteamCatalog.depots(pics, branch, language, selectedDlc, lookup)
                SteamCatalog.estimateSizes(depots, inventory)
            }.getOrNull()
        }
    }
    val installedSize by produceState<String?>(null, id, installed, installedRecord) {
        value = if (!installed || installedRecord.length() == 0) null else withContext(Dispatchers.IO) {
            runCatching { SteamStorage.directory(context, installedRecord) }.getOrNull()?.let { steamDiskSize(it) }
        }
    }
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeCount++ }
    val shortcut by produceState<Shortcut?>(null, id, installed, gameRevision) {
        value = if (installed) withContext(Dispatchers.IO) {
            runCatching { SteamGames.shortcut(context, id) }.getOrNull()
        } else null
    }
    val localStats by produceState(GameStats(), shortcut, resumeCount) {
        value = withContext(Dispatchers.IO) { shortcut?.let { GameStatsLoader.load(context, it) } ?: GameStats() }
    }
    val recordedBranch = installedRecord.optString("winliteInstallBranch", "public")
    val recordedLanguage = installedRecord.optString("winliteInstallLanguage", "english")
    val ach = game.achievements
    var showCloud by remember(id) { mutableStateOf(false) }
    val tabs = listOf(
        uiStr(R.string.steam_store_details),
        uiStr(R.string.steam_ui_achievements),
        uiStr(R.string.steam_store_dlc),
        uiStr(R.string.steam_store_cloud),
        uiStr(R.string.steam_store_media)
    )
    LaunchedEffect(tab, id, state.signedIn, state.gameActive) {
        if (tab == 1 && state.signedIn && !state.gameActive) SteamUserData.refreshAchievements(context, id)
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        SteamTabRow(tabs.mapIndexed { index, title -> SteamTabItem(index, title) }, tab) { tab = it }
        val scroll = rememberScrollState()
        LaunchedEffect(tab) { if (scroll.value > 0) scroll.animateScrollTo(0, tween(200)) }
        // The tab body is cross-faded; the box around it follows the new height smoothly instead of jumping.
        Box(Modifier.fillMaxWidth().animateContentSize(tween(240, easing = FastOutSlowInEasing)).heightIn(min = 96.dp, max = 270.dp).verticalScroll(scroll)) {
          AnimatedContent(
            targetState = tab,
            transitionSpec = { (fadeIn(tween(200, delayMillis = 80)) togetherWith fadeOut(tween(110))).using(SizeTransform(clip = false) { _, _ -> snap() }) },
            label = "steamStoreTab"
          ) { page ->
           Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = if (page == 0) Arrangement.Top else Arrangement.spacedBy(10.dp)
           ) {
            when (page) {
                0 -> {
                    // Every block eases in when its data arrives (SteamReveal); each carries its own bottom gap so the
                    // spacing appears with it. With cached data they are already there on the first frame.
                    val gap = Modifier.padding(bottom = 10.dp)
                    val description = store.optString("short_description")
                        .replace(Regex("<[^>]+>"), "").trim()
                    SteamGameInfoPanel(installed, localStats, game.play, estimate, installedSize)
                    Spacer(Modifier.height(10.dp))
                    SteamReveal(pics.optJSONObject("depots") != null) {
                        Column(gap) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    SteamDropdownButton(uiStr(R.string.steam_store_version) + ": " + branch, Modifier.fillMaxWidth(),
                                        enabled = canChangeInstall) { branchMenu = true }
                                    SteamMenu(branchMenu, { branchMenu = false }) {
                                        branches.forEach { option ->
                                            SteamChoiceItem(option, option == branch) {
                                                SteamInstallOptions.setBranch(context, id, option)
                                                branch = option
                                                branchMenu = false
                                            }
                                        }
                                    }
                                }
                                Box(Modifier.weight(1f)) {
                                    SteamDropdownButton(uiStr(R.string.steam_store_language) + ": " + language, Modifier.fillMaxWidth(),
                                        enabled = canChangeInstall) { languageMenu = true }
                                    SteamMenu(languageMenu, { languageMenu = false }) {
                                        languages.forEach { option ->
                                            SteamChoiceItem(option, option == language) {
                                                SteamInstallOptions.setLanguage(context, id, option)
                                                language = option
                                                languageMenu = false
                                            }
                                        }
                                    }
                                }
                            }
                            SteamReveal(installed && (recordedBranch != branch || recordedLanguage != language)) {
                                SteamPrimaryButton(uiStr(R.string.steam_store_apply_options), Modifier.padding(top = 10.dp),
                                    enabled = state.signedIn && canChangeInstall,
                                    icon = TablerIcons.Download) { SteamSession.install(id) }
                            }
                        }
                    }
                    SteamReveal(dataReady && description.isNotBlank()) { Text(description, gap, style = MaterialTheme.typography.bodyMedium) }
                    val common = pics.optJSONObject("common")
                    val associations = common?.optJSONObject("associations")
                    val extended = pics.optJSONObject("extended")
                    for ((type, label) in listOf("developer" to R.string.steam_ui_developer, "publisher" to R.string.steam_ui_publisher)) {
                        val entries = store.optJSONArray("${type}s")
                        val names = (0 until (entries?.length() ?: 0)).mapNotNull { index ->
                            entries?.optString(index)?.takeIf { it.isNotBlank() }
                        }
                        val fallback = associations?.keys()?.asSequence()?.mapNotNull { key -> associations.optJSONObject(key) }
                            ?.filter { it.optString("type") == type }?.map { it.optString("name") }
                            ?.filter { it.isNotBlank() }?.distinct()?.joinToString(", ").orEmpty()
                        val value = names.joinToString(", ").ifBlank { fallback }.ifBlank { extended?.optString(type).orEmpty() }
                        SteamReveal(value.isNotBlank()) { Text("${uiStr(label)}: $value", gap, style = MaterialTheme.typography.bodySmall) }
                    }
                    val release = store.optJSONObject("release_date")?.optString("date").orEmpty().ifBlank {
                        common?.optLong("steam_release_date")?.takeIf { it > 0 }?.let {
                            DateFormat.getDateInstance().format(Date(it * 1000L))
                        }.orEmpty()
                    }
                    SteamReveal(release.isNotBlank()) { Text(uiStr(R.string.steam_ui_release, release), gap, style = MaterialTheme.typography.bodySmall) }
                }
                1 -> {
                    if (ach == null) {
                        Text(uiStr(if (SteamUserData.busy("achievements-$id")) R.string.steam_ui_loading_achievements else R.string.steam_ui_connect_achievements))
                        if (state.signedIn && !state.gameActive)
                            SteamSecondaryButton(uiStr(R.string.steam_ui_refresh_info), icon = TablerIcons.Refresh) { SteamUserData.refreshAchievements(context, id, true) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(uiStr(R.string.steam_ui_ach_count, ach.count { it.unlocked }, ach.size), Modifier.weight(1f))
                            IconButton(
                                enabled = state.signedIn && !state.gameActive && !SteamUserData.busy("achievements-$id"),
                                onClick = { SteamUserData.refreshAchievements(context, id, true) }
                            ) { Icon(TablerIcons.Refresh, uiStr(R.string.steam_ui_refresh_info)) }
                        }
                        ach.forEach { achievement ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(if (achievement.unlocked) TablerIcons.CircleCheck else TablerIcons.Lock,
                                    null, Modifier.size(18.dp), tint = if (achievement.unlocked) controlAccentColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(achievement.title, style = MaterialTheme.typography.labelLarge)
                                    if (achievement.description.isNotBlank())
                                        Text(achievement.description, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (achievement.unlockedAt > 0) {
                                        Text(DateFormat.getDateInstance().format(Date(achievement.unlockedAt * 1000L)),
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (achievement.icon.isNotBlank()) {
                                    SteamArt(achievement.icon, Modifier.size(32.dp).clip(WinZShapes.Small))
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val dlcJson = store.optJSONArray("dlc") ?: JSONArray()
                    val ids = ((0 until dlcJson.length()).mapNotNull { index ->
                        dlcJson.optInt(index).takeIf { it > 0 }
                    } + SteamCatalog.dlcIds(pics) + installedDlc).distinct()
                    val names by produceState<Map<Int, String>>(emptyMap(), ids, state.signedIn, state.gameActive) {
                        value = if (!state.signedIn || state.gameActive) emptyMap() else withContext(Dispatchers.IO) {
                            ids.take(60).mapNotNull { dlcId ->
                                currentCoroutineContext().ensureActive()
                                val name = runCatching {
                                    SteamSession.info(dlcId).optJSONObject("common")?.optString("name")
                                }.getOrNull().orEmpty()
                                if (name.isNotBlank()) dlcId to name else null
                            }.toMap()
                        }
                    }
                    if (ids.isEmpty()) {
                        Text(uiStr(R.string.steam_store_no_dlc))
                    } else {
                        val canSelect = licensesReady && canChangeInstall
                        val selectable = ids.filter { it in selectableDlc }
                        val additional = ids - selectable.toSet()
                        if (!licensesReady) {
                            Text(uiStr(if (state.signedIn) R.string.steam_dlc_wait_licenses else R.string.steam_dlc_sign_in),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selectable.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SteamSecondaryButton(uiStr(R.string.steam_dlc_select_all), Modifier.weight(1f),
                                    enabled = canSelect && selectedDlc.size < selectable.size) {
                                    excludedDlc = excludedDlc - selectableDlc
                                    SteamInstallOptions.setExcludedDlc(context, id, excludedDlc)
                                }
                                SteamSecondaryButton(uiStr(R.string.steam_dlc_select_none), Modifier.weight(1f),
                                    enabled = canSelect && selectedDlc.isNotEmpty()) {
                                    excludedDlc = excludedDlc + selectableDlc
                                    SteamInstallOptions.setExcludedDlc(context, id, excludedDlc)
                                }
                            }
                            SettingsCard {
                                selectable.forEachIndexed { index, dlcId ->
                                    if (index > 0) SettingsDivider()
                                    SettingToggle(names[dlcId] ?: "DLC $dlcId", dlcId in selectedDlc, canSelect) { checked ->
                                        excludedDlc = if (checked) excludedDlc - dlcId else excludedDlc + dlcId
                                        SteamInstallOptions.setExcludedDlc(context, id, excludedDlc)
                                    }
                                    if (dlcId in installedDlc) {
                                        Text(uiStr(R.string.steam_dlc_installed), Modifier.padding(start = 14.dp, bottom = 6.dp),
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (installed) {
                                SteamPrimaryButton(uiStr(R.string.steam_dlc_install_selected), Modifier.fillMaxWidth(),
                                    enabled = canSelect && selectedDlc.isNotEmpty(), icon = TablerIcons.Download) {
                                    SteamSession.install(id, requireDlc = true)
                                }
                            }
                        }
                        additional.forEach { dlcId ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(TablerIcons.Apps, null, Modifier.size(18.dp))
                                Column {
                                    Text(names[dlcId] ?: "DLC $dlcId", style = MaterialTheme.typography.bodyMedium)
                                    val label = when {
                                        dlcId in installedDlc -> R.string.steam_dlc_installed
                                        !licensesReady -> null
                                        dlcId !in ownedDlc -> R.string.steam_dlc_not_owned
                                        else -> R.string.steam_dlc_no_content
                                    }
                                    label?.let { Text(uiStr(it), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    if (installed) SteamSecondaryButton(uiStr(R.string.ui_saves), icon = TablerIcons.CloudUpload, onClick = onManageSaves)
                    val cloud by produceState<Pair<JSONObject?, String>>(null to "", id, state.signedIn, state.gameActive, page) {
                        value = if (state.signedIn && !state.gameActive) withContext(Dispatchers.IO) {
                            runCatching { SteamStoreMetadata.cloudListing(id) }
                                .fold({ it to "" }, { null to (it.message ?: "Steam Cloud unavailable") })
                        } else null to ""
                    }
                    if (!state.signedIn) Text(uiStr(R.string.steam_ui_enable_signin))
                    else if (cloud.second.isNotBlank()) {
                        Text(cloud.second, color = MaterialTheme.colorScheme.error)
                        Text(uiStr(R.string.steam_cloud_client_fallback), style = MaterialTheme.typography.bodySmall)
                    } else if (cloud.first == null) Text(uiStr(R.string.steam_native_cloud_checking))
                    else {
                        val files = cloud.first?.optJSONArray("files") ?: JSONArray()
                        val remote = (0 until files.length()).map { files.getJSONObject(it) }.filter { it.optInt("persistState") == 0 }
                        Text(uiStr(R.string.steam_cloud_files_found, remote.size))
                        remote.maxOfOrNull { it.optLong("timestamp") }?.takeIf { it > 0 }?.let {
                            Text(uiStr(R.string.steam_cloud_save_date, DateFormat.getDateTimeInstance().format(Date(it * 1000))))
                        }
                    }
                    if (shortcut != null) {
                        SteamPrimaryButton(uiStr(R.string.steam_cloud_saves), enabled = state.signedIn && !state.gameActive && !SteamNativeCloud.busy,
                            icon = TablerIcons.CloudUpload) { showCloud = true }
                    } else Text(uiStr(R.string.steam_store_cloud_setup), style = MaterialTheme.typography.bodySmall)
                }
                4 -> {
                    val images = store.optJSONArray("screenshots") ?: JSONArray()
                    val movies = store.optJSONArray("movies") ?: JSONArray()
                    if (images.length() == 0 && movies.length() == 0) Text(uiStr(R.string.steam_store_no_media))
                    else {
                        val pictures = (0 until images.length()).mapNotNull { images.optJSONObject(it)?.optString("path_thumbnail")?.takeIf { url -> url.startsWith("https://") } }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            items(pictures) { url ->
                                SteamArt(url, Modifier.width(220.dp).aspectRatio(16f / 9f).clip(WinZShapes.Small).clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                })
                            }
                        }
                        if (movies.length() > 0) {
                            Text(uiStr(R.string.steam_store_videos))
                            for (i in 0 until movies.length()) {
                                val movie = movies.optJSONObject(i) ?: continue
                                val url = movie.optJSONObject("mp4")?.optString("max") ?: ""
                                SteamSecondaryButton(movie.optString("name").ifBlank { uiStr(R.string.steam_store_videos) }, Modifier.fillMaxWidth(),
                                    enabled = url.startsWith("https://"), icon = TablerIcons.PlayerPlay) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }
                            }
                        }
                    }
                }
            }
           }
          }
        }
    }
    if (showCloud) shortcut?.let {
        SteamNativeCloudPanel(id, it.container, { showCloud = false })
    }
}
