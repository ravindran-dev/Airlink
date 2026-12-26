package com.android.airlink.designsystem.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

/** One line that drops characters from the middle, so the end of a file name stays readable. */
@Composable
fun MiddleEllipsisText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val shown = remember(text, width, style) {
            middleEllipsis(text) { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= width }
        }
        Text(
            shown,
            style = style,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.semantics { contentDescription = text }
        )
    }
}

internal fun middleEllipsis(text: String, fits: (String) -> Boolean): String {
    if (fits(text)) return text
    fun shortened(kept: Int): String {
        var head = kept - kept / 2
        var tail = text.length - kept / 2
        // Don't cut an emoji in half.
        if (head > 0 && text[head - 1].isHighSurrogate()) head--
        if (tail < text.length && text[tail].isLowSurrogate()) tail++
        return text.substring(0, head) + "…" + text.substring(tail)
    }
    var low = 0
    var high = text.length - 1
    while (low < high) {
        val middle = (low + high + 1) / 2
        if (fits(shortened(middle))) low = middle else high = middle - 1
    }
    return shortened(low)
}

/** Text that gets smaller, down to [minScale], until it fits the space it is given. */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 2, minScale: Float = 0.6f) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val bounds = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val fitted = remember(text, style, bounds, maxLines) {
            val longestWord = text.split(' ').maxBy { it.length }
            generateSequence(1f) { it - 0.05f }.takeWhile { it > minScale }.map { scale ->
                style.copy(
                    fontSize = (style.fontSize.value * scale).sp,
                    lineHeight = (style.lineHeight.value * scale).sp
                )
            }.firstOrNull {
                !measurer.measure(text, it, constraints = bounds, maxLines = maxLines).hasVisualOverflow &&
                    // A word wider than the line would be broken instead of overflowing.
                    measurer.measure(longestWord, it, softWrap = false).size.width <= bounds.maxWidth
            } ?: style.copy(
                fontSize = (style.fontSize.value * minScale).sp,
                lineHeight = (style.lineHeight.value * minScale).sp
            )
        }
        Text(text, style = fitted, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}
