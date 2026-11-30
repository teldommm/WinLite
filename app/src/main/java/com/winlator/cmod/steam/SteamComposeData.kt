package com.winlator.cmod.steam

import android.content.Context
import androidx.compose.runtime.*
import com.winlator.cmod.ui.library.LibraryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Last list / snapshot read, kept for the process: a screen that opens again starts from it (and refreshes it behind),
// so the library, the profile and the playtimes are there on the first frame instead of popping in and shifting the page.
internal data class SteamLibrarySnapshot(val source: String, val gamesRevision: Int, val items: List<LibraryItem>)

private val libraryCache = java.util.concurrent.ConcurrentHashMap<String, SteamLibrarySnapshot>()
@Volatile private var userSnapshotCache: SteamUserSnapshot? = null

/** Name of a game from the library list the manager has already read (no disk access), or null. */
internal fun cachedSteamGameName(id: Int): String? =
    libraryCache.values.asSequence().flatMap { it.items.asSequence() }.firstOrNull { SteamLibrary.appId(it.shortcutPath) == id }?.name?.takeIf { it.isNotBlank() }

@Composable
internal fun rememberSteamLibrarySnapshot(context: Context, json: String, filterType: String = "game"): SteamLibrarySnapshot? {
    val gamesRevision = SteamGames.version
    val artworkRevision = SteamLibrary.artworkVersion
    val snapshot by produceState(libraryCache[filterType], json, gamesRevision, artworkRevision, filterType) {
        val items = withContext(Dispatchers.IO) { SteamLibrary.items(context, json, filterType) }
        val updated = SteamLibrarySnapshot(json, gamesRevision, items)
        libraryCache[filterType] = updated
        value = updated
    }
    return snapshot
}

internal data class SteamUserSnapshot(val profile: JSONObject = JSONObject(), val owned: Map<Int, JSONObject> = emptyMap(), val achievements: Map<Int, List<SteamUserData.Achievement>> = emptyMap())
@Composable internal fun rememberSteamUserSnapshot(context: Context): SteamUserSnapshot {
    val revision = SteamUserData.contentRevision.intValue
    val snapshot by produceState(userSnapshotCache ?: SteamUserSnapshot(), revision) {
        value = withContext(Dispatchers.IO) {
            val games = SteamUserData.owned(context)
            SteamUserSnapshot(SteamUserData.profile(context), (0 until games.length()).map { games.getJSONObject(it) }.associateBy { it.optInt("appId") }, SteamUserData.cachedAchievements(context))
        }
        userSnapshotCache = value
    }
    return snapshot
}

internal data class SteamGameSnapshot(val ready: Boolean = false, val info: JSONObject = JSONObject(), val play: JSONObject? = null, val achievements: List<SteamUserData.Achievement>? = null)
// Last snapshot of each game: reopening a game page / sheet starts from it, so the achievements count and the
// other values are there on the first frame instead of arriving (and moving things) after every open.
private val snapshotCache = java.util.concurrent.ConcurrentHashMap<Int, SteamGameSnapshot>()

@Composable internal fun rememberSteamGameSnapshot(context: Context, id: Int): SteamGameSnapshot {
    val revision = SteamUserData.contentRevision.intValue
    val snapshot by produceState(snapshotCache[id] ?: SteamGameSnapshot(), id, revision, SteamGames.version) {
        value = withContext(Dispatchers.IO) {
            SteamGameSnapshot(true, runCatching { SteamGames.info(context, id) }.getOrDefault(JSONObject()), SteamUserData.game(context, id),
                SteamUserData.achievementData(context, id)?.let { SteamUserData.parseAchievements(it, id) })
        }
        snapshotCache[id] = value
    }
    return snapshot
}
