package com.hrm.markdown.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Synchronously measures a fenced or indented code block and prepares its Compose body.
 * The result covers the body only. Markdown lays out any external code-block header separately.
 */
fun interface MarkdownCodeBlockRenderer {
    fun prepare(request: MarkdownCodeBlockRequest): MarkdownMeasuredContent
}

/** Synchronously measures a code span and prepares the Compose content that draws it. */
fun interface MarkdownInlineCodeRenderer {
    fun prepare(request: MarkdownInlineCodeRequest): MarkdownMeasuredContent
}

/** Code-block source, formatting attributes, and the current Compose layout inputs. */
class MarkdownCodeBlockRequest internal constructor(
    val code: String,
    val language: String,
    val title: String?,
    val showLineNumbers: Boolean,
    /** The displayed number of the first source line. */
    val startLine: Int,
    /** One-based source line indices within the block, independent of [startLine]. */
    val highlightedLines: Set<Int>,
    val isStreaming: Boolean,
    val textStyle: TextStyle,
    val backgroundColor: Color,
    val density: Density,
    val layoutDirection: LayoutDirection,
    /** Available body width in pixels, or positive infinity when unbounded. */
    val maxWidthPx: Float,
)

/** Code-span text without Markdown delimiters, plus the current Compose layout inputs. */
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
