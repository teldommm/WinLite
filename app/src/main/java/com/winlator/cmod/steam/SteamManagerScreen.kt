package com.winlator.cmod.steam

import com.winlator.cmod.ui.theme.ThemedDialogMessage
import com.winlator.cmod.ui.theme.ThemedDialogScrollBody
import com.winlator.cmod.ui.uiStr

import android.widget.ImageView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.winlator.cmod.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.itemsIndexed
import com.winlator.cmod.ui.theme.RevealOnEnter
import com.winlator.cmod.ui.theme.RevealSection
import com.winlator.cmod.ui.theme.WinZMotion
import com.winlator.cmod.ui.theme.TablerIcons
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.controlAccentColor
import org.json.JSONObject
import java.io.File

@Composable fun SteamManagerScreen(state: SteamUiSnapshot, initialTab: Int, onBack: () -> Unit, signOut: () -> Unit, openGame: (Int) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var query by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf("Recent") }
    val appsRead = rememberSteamLibrarySnapshot(context, state.library)
    val demosRead = rememberSteamLibrarySnapshot(context, state.library, filterType = "demo")
    val gamesRevision = SteamGames.version
    val apps = appsRead?.items.orEmpty()
    val installed = remember(apps) { apps.count { it.containerName == "Steam · Installed" } }
    val user = rememberSteamUserSnapshot(context)
    val profile = user.profile
    val owned = user.owned
    val achievementCache = user.achievements
    LaunchedEffect(state.signedIn, state.libraryLoading) {
        if (state.signedIn && !state.libraryLoading && !state.gameActive) SteamUserData.refreshProfile(context)
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)).imePadding()) {
        SteamTopBar("Steam", uiStr(R.string.steam_ui_subtitle), onBack = onBack) {
            IconButton(enabled = !state.gameActive && !state.downloading, onClick = {
                if (state.signedIn) { SteamSession.retryLibrary(); SteamUserData.refreshProfile(context, true) } else SteamSession.reconnect()
            }) { Icon(TablerIcons.Refresh, uiStr(R.string.steam_ui_refresh)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(TablerIcons.DotsVertical, uiStr(R.string.steam_ui_options)) }
                SteamMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(uiStr(R.string.steam_friends)) }, leadingIcon = { Icon(TablerIcons.Users, null) }, onClick = { menu = false; context.startActivity(android.content.Intent(context, SteamFriendsActivity::class.java)) })
                    DropdownMenuItem(text = { Text(uiStr(R.string.settings)) }, leadingIcon = { Icon(TablerIcons.Settings, null) }, onClick = { menu = false; context.startActivity(android.content.Intent(context, StoreSettingsActivity::class.java)) })
                    DropdownMenuItem(text = { Text(uiStr(R.string.steam_ui_sign_out)) }, leadingIcon = { Icon(TablerIcons.Logout, null) }, onClick = { menu = false; signOut() })
                }
            }
        }
        SteamTabRow(listOf(
            SteamTabItem(0, uiStr(R.string.steam_ui_games), TablerIcons.DeviceGamepad2), SteamTabItem(4, uiStr(R.string.steam_ui_demos), TablerIcons.DeviceGamepad),
            SteamTabItem(1, uiStr(R.string.steam_ui_downloads), TablerIcons.Download), SteamTabItem(2, uiStr(R.string.steam_ui_installed), TablerIcons.CircleCheck),
            SteamTabItem(3, uiStr(R.string.steam_ui_achievements), TablerIcons.Trophy)), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        RevealSection(state.restoring || (!state.signedIn && state.savedAccount)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(steamStatusText(state.status), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                if (state.restoring) com.winlator.cmod.ui.theme.WinZSpinner(18.dp, 2.dp)
                else if (!state.gameActive) TextButton(onClick = { SteamSession.reconnect() }) { Text(uiStr(R.string.steam_ui_retry)) }
            }
        }
        RevealSection(state.signedIn && state.libraryLoading) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(uiStr(R.string.steam_ui_loading_library, state.libraryProgress), style = MaterialTheme.typography.labelMedium)
                SteamProgress(state.libraryProgress / 100f, Modifier.fillMaxWidth())
            }
        }
        RevealSection(!(state.signedIn && state.libraryLoading) && state.libraryError.isNotEmpty()) { Text(state.libraryError, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        val revealed = remember { mutableSetOf<String>() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(tab, transitionSpec = { fadeIn(WinZMotion.enter()) togetherWith fadeOut(WinZMotion.exit()) }, label = "steamTab") { currentTab ->
        if (currentTab == 1) {
            SteamDownloadsScreen(state, openGame, Modifier.fillMaxSize(), showEmpty = currentTab == tab)
        } else if (currentTab == 3) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                item { SteamAccountCard(profile, state.signedIn, apps.size, installed) }
                item { SteamSectionTitle(uiStr(R.string.steam_ui_achievements), Modifier.padding(top = 0.dp)) }
                item { Text(uiStr(R.string.steam_ui_achievements_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 3.dp)) }
                itemsIndexed(achievementCache.keys.toList()) { index, id ->
                    val list = achievementCache[id].orEmpty()
                    RevealOnEnter("a$id", index, revealed, Modifier.fillMaxWidth()) {
                        SteamCard(Modifier.fillMaxWidth(), onClick = { openGame(id) }) {
                            SteamRow(TablerIcons.Trophy, apps.find { SteamLibrary.appId(it.shortcutPath) == id }?.name ?: uiStr(R.string.steam_ui_game),
                                uiStr(R.string.steam_ui_ach_count, list.count { it.unlocked }, list.size))
                        }
                    }
                }
            }
        } else {
            val snapshot = if (currentTab == 4) demosRead else appsRead
            val sourceApps = snapshot?.items.orEmpty()
            val libraryReady = snapshot != null && snapshot.source == state.library && snapshot.gamesRevision == gamesRevision &&
                !state.restoring && !state.libraryLoading && state.libraryError.isEmpty()
            val filtered = remember(sourceApps, query, currentTab) { sourceApps.filter { it.name.contains(query, true) && (currentTab != 2 || it.containerName == "Steam · Installed") } }
            val visible = remember(filtered, owned, sort) { sortSteamLibrary(filtered, owned, sort) }
            LazyVerticalGrid(if (grid) GridCells.Adaptive(160.dp) else GridCells.Fixed(1), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item(key = "account", span = { GridItemSpan(maxLineSpan) }) { SteamAccountCard(profile, state.signedIn, apps.size, installed) }
                item(key = "controls", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (currentTab == 2) uiStr(R.string.steam_ui_installed) else if (currentTab == 4) uiStr(R.string.steam_ui_demos) else uiStr(R.string.steam_ui_library), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                            IconButton(onClick = { search = !search }) { Icon(TablerIcons.Search, uiStr(R.string.steam_ui_search_games)) }
                            Box {
                                TextButton(onClick = { sorting = true }) { Icon(TablerIcons.ArrowsSort, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(steamSortLabel(sort)); Icon(TablerIcons.ChevronDown, null, Modifier.size(18.dp)) }
                                SteamMenu(sorting, { sorting = false }) { listOf("Recent", "Name", "Playtime").forEach { title -> SteamChoiceItem(steamSortLabel(title), title == sort) { sort = title; sorting = false } } }
                            }
                            IconButton(onClick = { grid = !grid }) { Icon(if (grid) TablerIcons.LayoutList else TablerIcons.LayoutGrid, uiStr(R.string.steam_ui_layout)) }
                        }
                        RevealSection(search) { SteamSearchField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) }
                    }
                }
                itemsIndexed(visible, key = { _, it -> it.id }) { index, app ->
                    val id = SteamLibrary.appId(app.shortcutPath)!!
                    val isInstalled = app.containerName == "Steam · Installed"
                    RevealOnEnter("g$currentTab-$id", index, revealed, Modifier.fillMaxWidth()) { SteamCard(Modifier.fillMaxWidth(), onClick = { openGame(id) }) {
                        SteamGameArt(id, isInstalled, Modifier.fillMaxWidth().padding(6.dp).aspectRatio(460f / 215f).clip(WinZShapes.Small))
                        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                val minutes = owned[id]?.optLong("playtimeForever")
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (minutes != null) Icon(TablerIcons.Clock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (minutes != null) "${"%.1f".format(minutes / 60.0)} h" else if (isInstalled) uiStr(R.string.steam_ui_installed_game) else uiStr(R.string.steam_ui_not_installed),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Surface(
                                onClick = { openGame(id) },
                                shape = WinZShapes.Small,
                                color = if (isInstalled) controlAccentColor() else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isInstalled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (isInstalled) TablerIcons.PlayerPlay else TablerIcons.Download,
                                        uiStr(if (isInstalled) R.string.steam_ui_game_details else R.string.steam_ui_download_game),
                                        Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    } }
                }
                if (visible.isEmpty() && libraryReady && currentTab == tab) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        val label = when {
                            query.isNotBlank() -> R.string.steam_ui_no_games
                            currentTab == 2 -> R.string.steam_ui_no_installed
                            currentTab == 4 -> R.string.steam_ui_no_demos
                            else -> R.string.steam_ui_no_games
                        }
                        Text(uiStr(label), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
            }
        }
    }
}

// What the game card shows. An installed game is also a WinLite shortcut: when it has its own picture there
// (the user's background, the downloaded banner, the user's own cover - the same pick as WinLite's game page), that
// picture is drawn over Steam's header, which stays under it until it is decoded and for games without one.
// A banner / wide picture fills the card; a portrait cover is shown whole over a dimmed copy of Steam's header.
@Composable internal fun SteamGameArt(id: Int, installed: Boolean, modifier: Modifier, cover: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val revision = SteamGames.version
    val own by produceState<Pair<android.graphics.Bitmap, Boolean>?>(null, id, installed, revision) {
        value = if (!installed) null else withContext(Dispatchers.IO) {
            runCatching {
                val shortcut = SteamGames.shortcut(context, id) ?: return@runCatching null
                val name = com.winlator.cmod.core.FileUtils.getBasename(shortcut.file.path)
                val root = android.os.Environment.getExternalStorageDirectory()
                fun pick(dir: String, file: String, wideOnly: Boolean): Pair<android.graphics.Bitmap, Boolean>? {
                    val f = File(File(root, dir), file)
                    if (!f.isFile || f.length() <= 0) return null
                    val bitmap = com.winlator.cmod.ui.library.LibraryImageCache.load(f.path) ?: return null
                    val wide = bitmap.width >= bitmap.height * 1.3f
                    return if (wideOnly && !wide) bitmap to false else bitmap to wide
                }
                pick("Winlator/banners", "$name.user.png", false)?.let { it.first to true }
                    ?: pick("Winlator/banners", "$name.png", false)?.let { it.first to true }
                    ?: pick("Winlator/covers", "$name.user.png", false)
            }.getOrNull()
        }
    }
    Box(modifier) {
        val asset = if (cover) "library_600x900_2x.jpg" else "header.jpg"
        if (!cover || own == null) {
            SteamArt("https://shared.steamstatic.com/store_item_assets/steam/apps/$id/$asset", Modifier.fillMaxSize())
        }
        own?.let { (bitmap, fill) ->
            val alpha by androidx.compose.animation.core.animateFloatAsState(1f, androidx.compose.animation.core.tween(320), label = "steamCardArt")
            Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
                if (fill || cover) {
                    androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .62f)))
                    androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().padding(vertical = 4.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                }
            }
        }
    }
}

@Composable internal fun SteamArt(url: String, modifier: Modifier) {
    AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, update = { if (it.tag != url) { it.tag = url; Glide.with(it).load(url).error(R.drawable.icon_wine).into(it) } }, onRelease = { Glide.with(it).clear(it) }, modifier = modifier)
}

@Composable
private fun SteamDownloadsScreen(state: SteamUiSnapshot, openGame: (Int) -> Unit, modifier: Modifier, showEmpty: Boolean) {
    val context = LocalContext.current
    var confirmRemove by remember(state.id) { mutableStateOf(false) }
    val installed = state.id > 0 && File(context.filesDir, "steam-library/${state.id}.json").isFile
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        item { SteamSectionTitle(uiStr(R.string.steam_ui_downloads), Modifier.padding(top = 0.dp)) }
        if (state.id > 0) item {
            SteamCard(Modifier.fillMaxWidth(), shape = WinZShapes.Large) {
                SteamArt("https://shared.steamstatic.com/store_item_assets/steam/apps/${state.id}/header.jpg", Modifier.fillMaxWidth().aspectRatio(460f / 215f))
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(state.name, style = MaterialTheme.typography.titleLarge)
                    Text(if (state.downloading) uiStr(R.string.steam_ui_downloading) else if (state.downloadPending) uiStr(R.string.steam_ui_paused) else uiStr(R.string.steam_ui_installed_game), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.downloading) {
                        if (state.total > 0 && !state.downloadFinalizing) {
                            SteamProgress(state.done.toFloat() / state.total, Modifier.fillMaxWidth())
                        } else com.winlator.cmod.ui.theme.WinZProgressBar(null, Modifier.fillMaxWidth())
                    }
                    if (state.downloading) Text(downloadTimingText(state), style = MaterialTheme.typography.bodySmall)
                    Text("${state.done / 1048576} / ${state.total / 1048576} MB", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.downloading) {
                            SteamOutlineButton(uiStr(R.string.steam_ui_pause), enabled = !state.downloadFinalizing, icon = TablerIcons.PlayerPause) { SteamSession.cancel() }
                        } else if (state.downloadPending) {
                            SteamAccentButton(uiStr(R.string.steam_ui_resume), enabled = state.signedIn && !state.gameActive && state.installRequestId == 0, icon = TablerIcons.Download) { SteamSession.resumeDownload(state.id) }
                            if (!installed) {
                                SteamOutlineButton(uiStr(R.string.steam_download_cancel_delete), enabled = !state.gameActive && state.installRequestId == 0, icon = TablerIcons.Trash) { confirmRemove = true }
                            }
                        } else if (installed) {
                            SteamAccentButton(uiStr(R.string.steam_ui_view_game), icon = TablerIcons.DeviceGamepad2) { openGame(state.id) }
                        }
                    }
                    if (state.status.startsWith("Download failed"))
                        Text(steamStatusText(state.status), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (showEmpty && !state.restoring && !state.downloading && state.installRequestId == 0) {
            item {
                SteamCard(Modifier.fillMaxWidth()) {
                    SteamRow(TablerIcons.CircleCheck, uiStr(R.string.steam_ui_no_downloads), uiStr(R.string.steam_ui_choose_download), trailing = null)
                }
            }
        }
    }
    if (confirmRemove && state.id > 0 && !installed && !state.downloading) {
        SteamDialog(onDismissRequest = { confirmRemove = false }, cardWidth = 320.dp) {
            com.winlator.cmod.ui.theme.ThemedDialogTitle(uiStr(R.string.steam_download_cancel_delete), showDivider = false)
            ThemedDialogScrollBody { ThemedDialogMessage(uiStr(R.string.steam_download_cancel_confirm)) }
            Spacer(Modifier.height(12.dp))
            SteamDialogButtons { button ->
                SteamSecondaryButton(uiStr(R.string.steam_ui_cancel), button) { confirmRemove = false }
                SteamPrimaryButton(uiStr(R.string.steam_download_cancel_delete), button, destructive = true) {
                    confirmRemove = false
                    SteamSession.discardPaused(state.id)
                }
            }
        }
    }
}

@Composable private fun SteamAccountCard(profile: JSONObject, connected: Boolean, games: Int, installed: Int) {
    SteamCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val hash = profile.optString("avatarHash")
            if (hash.matches(Regex("[a-fA-F0-9]{40}")) && hash.any { it != '0' }) SteamArt("https://avatars.akamai.steamstatic.com/${hash}_medium.jpg", Modifier.size(40.dp).clip(WinZShapes.Small))
            else SteamIconTile(TablerIcons.BrandSteam)
            Column(Modifier.weight(1f)) {
                Text(profile.optString("playerName").ifBlank { uiStr(R.string.steam_ui_profile) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).background(if (connected) androidx.compose.ui.graphics.Color(0xFF43A047) else MaterialTheme.colorScheme.onSurfaceVariant, androidx.compose.foundation.shape.CircleShape))
                    Text(if (connected) uiStr(R.string.steam_ui_connected) else uiStr(R.string.steam_ui_offline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            listOf(games to uiStr(R.string.steam_ui_games), installed to uiStr(R.string.steam_ui_installed)).forEach { (count, label) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(count.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}
