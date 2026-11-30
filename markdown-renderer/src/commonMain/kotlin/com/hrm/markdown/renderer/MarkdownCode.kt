package com.hrm.markdown.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Prepares the size and Compose content of a fenced or indented code block. */
fun interface MarkdownCodeBlockRenderer {
    fun prepare(request: MarkdownCodeBlockRequest): MarkdownMeasuredContent
}

/** Prepares the size and Compose content of a code span. */
fun interface MarkdownInlineCodeRenderer {
    fun prepare(request: MarkdownInlineCodeRequest): MarkdownMeasuredContent
}

class MarkdownCodeBlockRequest internal constructor(
    val code: String,
    val language: String,
    val title: String?,
    val showLineNumbers: Boolean,
    val startLine: Int,
    val highlightedLines: Set<Int>,
    val isStreaming: Boolean,
    val textStyle: TextStyle,
    val backgroundColor: Color,
    val density: Density,
    val layoutDirection: LayoutDirection,
    /** Available width in pixels. Wider measured content can scroll horizontally. */
    val maxWidthPx: Float,
)

@ConsistentCopyVisibility
data class MarkdownInlineCodeRequest internal constructor(
    val code: String,
    val textStyle: TextStyle,
    val backgroundColor: Color,
    val density: Density,
    val layoutDirection: LayoutDirection,
    /** Available width in pixels, or positive infinity for intrinsic measurement. */
    val maxWidthPx: Float,
)
