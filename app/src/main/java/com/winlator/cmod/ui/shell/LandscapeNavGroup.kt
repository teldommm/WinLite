package com.winlator.cmod.ui.shell

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.winlator.cmod.ui.ShellChrome
import com.winlator.cmod.R
import com.winlator.cmod.ui.theme.WinZMotion
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.hairlineColor
import com.winlator.cmod.ui.theme.TablerIcons
import androidx.compose.ui.graphics.vector.ImageVector

private val LabelEndPadding = 8.dp

private data class LandscapeDestination(val id: Int, val icon: ImageVector, val label: Int)

private val landscapeDestinations = listOf(
    LandscapeDestination(R.id.main_menu_shortcuts, TablerIcons.Home, R.string.ui_library),
    LandscapeDestination(R.id.main_menu_input_controls, TablerIcons.DeviceGamepad2, R.string.ui_input_controls),
    LandscapeDestination(R.id.main_menu_settings, TablerIcons.Settings, R.string.settings)
)

@Composable
internal fun LandscapeNavGroup(selected: Int, onNavigate: (Int) -> Unit, modifier: Modifier = Modifier) {
    val compact = ShellChrome.isCompactLandscape()
    val iconWidth = if (compact) 34.dp else 38.dp
    val gap = 2.dp
    val cellHeight = 42.dp
    val labels = landscapeDestinations.map { stringResource(it.label) }
    val labelStyle = MaterialTheme.typography.labelLarge
    val labelMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val availableLabelWidth = (
        LocalConfiguration.current.screenWidthDp.dp / 2 - ShellChrome.landscapeStatusWidth(compact) / 2 -
            ShellChrome.LandscapeChromeMargin - ShellChrome.LandscapeChromeGap - iconWidth * 3 - 10.dp
        ).coerceAtLeast(0.dp)
    val naturalLabelWidth = with(density) {
        labels.maxOf { labelMeasurer.measure(it, style = labelStyle, maxLines = 1).size.width }.toDp()
    }
    val labelWidth = minOf(availableLabelWidth, naturalLabelWidth + LabelEndPadding + 1.dp)
    val labelConstraints = with(density) {
        Constraints(
            maxWidth = (labelWidth.roundToPx() - LabelEndPadding.roundToPx()).coerceAtLeast(0),
            maxHeight = cellHeight.roundToPx()
        )
    }
    val candidateStyles = listOf(labelStyle) + listOf(13.sp, 11.sp, 9.sp).map { size ->
        labelStyle.copy(fontSize = size, lineHeight = 1.2.em)
    }
    val labelStyles = labels.map { label ->
        candidateStyles.firstOrNull { style ->
            !labelMeasurer.measure(label, style = style, maxLines = 2, constraints = labelConstraints)
                .hasVisualOverflow
        }
    }
    val transition = updateTransition(selected, label = "landscapeNavigation")
    val pillLeft by transition.animateDp(
        transitionSpec = { WinZMotion.standard(WinZMotion.DurationPill) },
        label = "landscapePillPosition"
    ) { destination ->
        (iconWidth + gap) * landscapeDestinations.indexOfFirst { it.id == destination }.coerceAtLeast(0)
    }
    val pillAlpha by transition.animateFloat(
        transitionSpec = { WinZMotion.standard(WinZMotion.DurationPill) },
        label = "landscapePillVisibility"
    ) { destination -> if (landscapeDestinations.any { it.id == destination }) 1f else 0f }
    val primary = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier,
        shape = WinZShapes.Large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        // Use one transition for the pill and cell widths. The draw position is independent
        // of the changing label bounds, so it reaches the destination without a second slide.
        Row(
            modifier = Modifier.padding(3.dp).drawBehind {
                val width = (iconWidth + labelWidth).toPx()
                val left = if (layoutDirection == LayoutDirection.Ltr) pillLeft.toPx()
                    else size.width - pillLeft.toPx() - width
                val height = cellHeight.toPx()
                val radius = 14.dp.toPx()
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    primary.copy(alpha = .12f * pillAlpha),
                    Offset(left, 0f), Size(width, height), CornerRadius(radius)
                )
                drawRoundRect(
                    primary.copy(alpha = .55f * pillAlpha),
                    Offset(left + stroke / 2, stroke / 2),
                    Size(width - stroke, height - stroke),
                    CornerRadius(radius - stroke / 2),
                    style = Stroke(stroke)
                )
            },
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            landscapeDestinations.forEachIndexed { index, destination ->
                val progress by transition.animateFloat(
                    transitionSpec = { WinZMotion.standard(WinZMotion.DurationPill) },
                    label = "landscapeLabelWidth"
                ) { if (it == destination.id) 1f else 0f }
                NavCell(
                    icon = destination.icon,
                    description = labels[index],
                    selected = selected == destination.id,
                    progress = progress,
                    iconWidth = iconWidth,
                    labelWidth = labelWidth,
                    labelStyle = labelStyles[index],
                    cellHeight = cellHeight,
                    onClick = { onNavigate(destination.id) }
                )
            }
        }
    }
}

@Composable
private fun NavCell(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    progress: Float,
    iconWidth: Dp,
    labelWidth: Dp,
    labelStyle: TextStyle?,
    cellHeight: Dp,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onBackground.copy(alpha = .68f),
        animationSpec = tween(WinZMotion.DurationSelectionTint),
        label = "landscapeNavTint"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(100), label = "landscapeNavPress")

    Row(
        modifier = Modifier
            .height(cellHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(WinZShapes.Medium)
            .semantics {
                this.selected = selected
                contentDescription = description
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(iconWidth), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
        }
        Box(Modifier.width(labelWidth * progress).clipToBounds(), contentAlignment = Alignment.CenterStart) {
            if (labelStyle != null) {
                Text(
                    text = description,
                    modifier = Modifier
                        .clearAndSetSemantics { }
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(labelWidth)
                        .padding(end = LabelEndPadding)
                        .graphicsLayer { alpha = progress },
                    maxLines = 2,
                    style = labelStyle,
                    color = tint
                )
            }
        }
    }
}
