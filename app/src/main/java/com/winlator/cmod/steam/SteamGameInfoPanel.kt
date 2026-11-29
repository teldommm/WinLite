package com.winlator.cmod.steam

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.ui.library.GameStats
import com.winlator.cmod.ui.library.formatBinarySize
import com.winlator.cmod.ui.library.formatLastPlayed
import com.winlator.cmod.ui.library.formatPlaytime
import com.winlator.cmod.ui.theme.dividerColor
import com.winlator.cmod.ui.uiStr
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

@Composable
internal fun SteamGameInfoPanel(
    installed: Boolean,
    localStats: GameStats,
    history: JSONObject?,
    estimate: SteamCatalog.DepotSizes?,
    installedSize: String?
) {
    val playtime = maxOf(localStats.playtimeMillis, (history?.optLong("playtimeForever") ?: 0L) * 60_000L)
    val lastPlayed = maxOf(localStats.lastPlayedMillis, (history?.optLong("rtimeLastPlayed") ?: 0L) * 1000L)
    val dash = "—"
    if (installed || playtime > 0) {
        SteamDetailRow(uiStr(R.string.ui_stat_playtime), if (playtime > 0) formatPlaytime(playtime) else dash)
    }
    if (installed) {
        SteamDetailRow(uiStr(R.string.ui_stat_plays), localStats.playCount.takeIf { it > 0 }?.toString() ?: dash)
    }
    if (installed || lastPlayed > 0) {
        SteamDetailRow(uiStr(R.string.ui_stat_last_played), if (lastPlayed > 0) formatLastPlayed(lastPlayed) else dash)
    }
    val sizeLabel = when {
        installed -> R.string.steam_store_on_disk
        estimate?.download != null || estimate?.onDisk == null -> R.string.steam_store_download_size
        else -> R.string.steam_store_install_estimate
    }
    val size = if (installed) installedSize else (estimate?.download ?: estimate?.onDisk)?.let(::formatSteamEstimate)
    SteamDetailRow(uiStr(sizeLabel), size ?: dash)
}

@Composable
private fun SteamDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
    }
    HorizontalDivider(color = dividerColor())
}

private fun formatSteamEstimate(bytes: Long): String =
    if (bytes >= 1073741824L) "%.1f GiB".format(bytes / 1073741824.0) else "%.1f MiB".format(bytes / 1048576.0)

internal suspend fun steamDiskSize(directory: File): String? {
    if (!directory.isDirectory || Files.isSymbolicLink(directory.toPath())) return null
    val deadline = SystemClock.uptimeMillis() + 3000L
    var bytes = 0L
    var entries = 0
    for (file in directory.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }) {
        if (entries++ % 256 == 0) currentCoroutineContext().ensureActive()
        if (entries > 150_000 || SystemClock.uptimeMillis() > deadline) {
            return bytes.takeIf { it > 0 }?.let { formatBinarySize(it) + "+" }
        }
        if (file.isFile && !Files.isSymbolicLink(file.toPath())) bytes += file.length()
    }
    return formatBinarySize(bytes)
}
