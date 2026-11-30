package com.hrm.markdown.renderer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A widget's measured size in physical pixels and the Compose content that draws the result.
 * Apply the supplied [Modifier] to the drawing surface. It carries the measured size.
 * Markdown may reuse the result across layout and painting.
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
