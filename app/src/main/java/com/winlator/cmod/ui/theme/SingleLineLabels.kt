package com.winlator.cmod.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

internal class SingleLineLabels(
    val style: TextStyle,
    val widths: List<Dp>,
    val compact: Boolean
) {
    fun cellWeights(rowWidth: Dp, chromeWidth: Dp): List<Float> {
        val minimums = widths.map { it.value + chromeWidth.value }
        val equalWidth = rowWidth.value / minimums.size
        if (minimums.all { it <= equalWidth }) return minimums.map { 1f }
        val extra = ((rowWidth.value - minimums.sum()) / minimums.size).coerceAtLeast(0f)
        return minimums.map { it + extra }
    }
}

@Composable
internal fun fitSingleLineLabels(
    labels: List<String>,
    style: TextStyle,
    regularBudget: Dp,
    compactBudget: Dp,
    maxHeight: Dp,
    widestOnly: Boolean = false
): SingleLineLabels {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val regularWidth = with(density) { regularBudget.toPx() }
    val compactWidth = with(density) { compactBudget.toPx() }
    val height = with(density) { maxHeight.toPx() }

    fun measure(textStyle: TextStyle) = labels.map {
        measurer.measure(it, style = textStyle, softWrap = false, maxLines = 1).size
    }

    fun fits(sizes: List<IntSize>, width: Float): Boolean {
        val textWidth = if (widestOnly) sizes.maxOf { it.width + 2 } else sizes.sumOf { it.width + 2 }
        return textWidth <= width && sizes.all { it.height <= height }
    }

    fun result(textStyle: TextStyle, sizes: List<IntSize>, compact: Boolean) =
        SingleLineLabels(textStyle, with(density) { sizes.map { (it.width + 2).toDp() } }, compact)

    val naturalSizes = measure(style)
    if (fits(naturalSizes, regularWidth)) return result(style, naturalSizes, compact = false)
    if (fits(naturalSizes, compactWidth)) return result(style, naturalSizes, compact = true)

    fun scaledStyle(fontSize: Float): TextStyle = style.copy(
        fontSize = fontSize.sp,
        lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * (fontSize / style.fontSize.value)
            else style.lineHeight
    )

    // Keep one size for the group. Measure again because Android can scale sp nonlinearly.
    var low = 1f
    var high = style.fontSize.value
    repeat(9) {
        val candidate = (low + high) / 2
        if (fits(measure(scaledStyle(candidate)), compactWidth)) low = candidate else high = candidate
    }
    val fitted = scaledStyle(low)
    return result(fitted, measure(fitted), compact = true)
}
