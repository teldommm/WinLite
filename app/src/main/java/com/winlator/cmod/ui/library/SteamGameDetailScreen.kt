package com.winlator.cmod.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.winlator.cmod.ui.theme.DialogScrimColor
import com.winlator.cmod.ui.theme.WinZMotion
import com.winlator.cmod.ui.theme.WinZShapes
import kotlin.math.roundToInt

/** In-window overlay so the executable picker and local save manager can open above it. */
@Composable
internal fun SteamGameSheet(title: String, onClosed: () -> Unit, content: @Composable (() -> Unit) -> Unit) {
    val transition = remember { MutableTransitionState(false).apply { targetState = true } }
    val requestClose = { transition.targetState = false }
    val closed by rememberUpdatedState(onClosed)
    BackHandler { requestClose() }
    LaunchedEffect(transition.isIdle, transition.currentState, transition.targetState) {
        if (transition.isIdle && !transition.currentState && !transition.targetState) closed()
    }
    AnimatedVisibility(visibleState = transition, enter = EnterTransition.None, exit = ExitTransition.None) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .animateEnterExit(enter = fadeIn(WinZMotion.enter()), exit = fadeOut(WinZMotion.exit()))
                    .background(DialogScrimColor)
                    .clickable(indication = null, interactionSource = null, onClick = requestClose)
                    .clearAndSetSemantics { }
            )
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
                val landscape = maxWidth > maxHeight
                val heightLimit = maxHeight * (if (landscape) .92f else .88f)
                val dragThreshold = with(LocalDensity.current) { 56.dp.toPx() }
                var drag by remember { mutableFloatStateOf(0f) }
                Surface(
                    Modifier.align(Alignment.BottomCenter)
                        .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = heightLimit)
                        .animateEnterExit(
                            enter = slideInVertically(WinZMotion.enter()) { it },
                            exit = slideOutVertically(WinZMotion.exit()) { it }
                        )
                        .offset { IntOffset(0, drag.roundToInt()) }
                        .semantics {
                            paneTitle = title
                            dismiss { requestClose(); true }
                        },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Column {
                        Box(
                            Modifier.fillMaxWidth().height(26.dp).draggable(
                                state = rememberDraggableState { drag = (drag + it).coerceAtLeast(0f) },
                                orientation = Orientation.Vertical,
                                onDragStopped = {
                                    if (drag > dragThreshold) requestClose()
                                    drag = 0f
                                }
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(36.dp, 4.dp).clip(WinZShapes.Small)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .42f)))
                        }
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(bottom = if (landscape) 10.dp else 20.dp)) {
                            content(requestClose)
                        }
                    }
                }
            }
        }
    }
}
