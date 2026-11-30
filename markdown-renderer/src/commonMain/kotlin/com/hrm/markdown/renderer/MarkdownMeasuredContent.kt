package com.hrm.markdown.renderer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A widget's measured size and the content that draws it. Apply the supplied [Modifier]
 * to the drawing surface. Markdown uses these dimensions for placement and overflow.
 */
class MarkdownMeasuredContent(
    val widthPx: Float,
    val heightPx: Float,
    /** Distance from the top in pixels. Null uses vertical centering in an inline row. */
    val baselinePx: Float? = null,
    val content: @Composable (Modifier) -> Unit,
) {
    init {
        require(widthPx.isFinite() && widthPx >= 0f) { "Content width must be finite and non-negative" }
        require(heightPx.isFinite() && heightPx >= 0f) { "Content height must be finite and non-negative" }
        require(baselinePx == null || baselinePx.isFinite() && baselinePx in 0f..heightPx) {
            "Content baseline must be within the measured height"
        }
    }
}
