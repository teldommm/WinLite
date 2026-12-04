package com.winlator.cmod.ui

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.winlator.cmod.MainActivity
import com.winlator.cmod.ui.theme.WinZSystemBars
import com.winlator.cmod.ui.theme.setLegacySystemBarColors

fun applyAppFullscreen(activity: Activity?) {
    if (activity == null) return

    val window = activity.window
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setLegacySystemBarColors(android.graphics.Color.TRANSPARENT)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    // Portrait keeps the status bar visible, landscape is fully immersive.
    WinZSystemBars.apply(window, WinZSystemBars.isPortrait(activity.resources.configuration))
}

// Re-applies the app's fullscreen/immersive window setup while a landscape screen is shown
// (the system can bring the bars back, e.g. after a dialog). This used to also force the native
// Toolbar and bottom nav hidden on every frame; neither exists as a View anymore — MainShell
// owns all chrome — so only the fullscreen part remains.
@Composable
fun KeepLandscapeChromeHidden(activity: MainActivity?) {
    LaunchedEffect(activity) {
        applyAppFullscreen(activity)
        withFrameNanos { }
        applyAppFullscreen(activity)
    }
}

object ShellChrome {
    val LandscapeHeaderHeight = 54.dp
    val LandscapeNavHeight = 50.dp
    val LandscapeChromeMargin = 14.dp
    val LandscapeChromeGap = 8.dp

    @Composable
    fun isCompactLandscape(): Boolean = LocalConfiguration.current.screenWidthDp < 700

    fun landscapeStatusWidth(compact: Boolean): Dp = if (compact) 116.dp else 160.dp

    // Portrait: the bottom nav floats over tab content (64dp bar + 12dp bottom margin); anything
    // anchored to the bottom of a tab (FABs, last list rows) must clear it, plus a 12dp gap.
    val PortraitNavClearance = 88.dp

    // Portrait main header band (title row / search row share it, so opening search doesn't
    // push the content below).
    val PortraitHeaderHeight = 60.dp
}

// The persistent shell supplies the titles of its three destinations.
@Composable
fun LandscapeScreenHeader(title: String? = null) {
    KeepLandscapeChromeHidden(LocalContext.current as? MainActivity)
    Row(
        modifier = Modifier.fillMaxWidth().height(ShellChrome.LandscapeHeaderHeight)
            .padding(horizontal = ShellChrome.LandscapeChromeMargin),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (title != null) {
            Text(
                title,
                modifier = Modifier.fillMaxWidth(.30f),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
        }
    }
}

// Portrait counterpart to LandscapeScreenHeader: in portrait the bottom navigation is drawn
// by MainShell, so the screen only needs its title.
@Composable
fun PortraitMainHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
