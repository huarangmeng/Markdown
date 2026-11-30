package com.hrm.markdown.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit

/**
 * Provides formula geometry and content synchronously during layout. Return null to display
 * the original expression as text. A result may be cached across layout and painting. Replace
 * the registered plugin instance when the renderer or its external resources change.
 */
fun interface MarkdownMathRenderer {
    fun prepare(request: MarkdownMathRequest): MarkdownMeasuredContent?
}

/** Formula source without its Markdown delimiters, plus the current layout inputs. */
@ConsistentCopyVisibility
data class MarkdownMathRequest internal constructor(
    val expression: String,
    val displayMode: Boolean,
    /** Formula font size configured by the Markdown host. */
    val fontSize: TextUnit,
    val density: Density,
    val hostTextStyle: TextStyle,
    val layoutDirection: LayoutDirection,
    /** Available content width in pixels, or positive infinity for intrinsic measurement. */
    val maxWidthPx: Float,
) {
    /** Resolved surrounding Markdown text color. */
    val color: Color get() = if (hostTextStyle.color.isSpecified) hostTextStyle.color else Color.Black
    val backgroundColor: Color
        get() = if (hostTextStyle.background.isSpecified) hostTextStyle.background else Color.Transparent
}
