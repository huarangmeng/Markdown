package com.hrm.markdown.renderer

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hrm.latex.renderer.model.LatexConfig

/**
 * Prepares both geometry and painting synchronously, before Markdown lays out the formula.
 * Return null to present the original expression as text; this never selects a different engine.
 * Replace this renderer instance when its font resources change. Do not mutate cached resources.
 */
fun interface MarkdownMathRenderer {
    fun prepare(request: MarkdownMathRequest): MarkdownMathContent?
}

/** Original expression and current physical layout inputs; no Markdown delimiters are included. */
data class MarkdownMathRequest(
    val expression: String,
    val displayMode: Boolean,
    val config: LatexConfig,
    val density: Density,
    val hostTextStyle: TextStyle,
    val layoutDirection: LayoutDirection,
    /** Available width in pixels, or positive infinity during intrinsic measurement. */
    val maxWidthPx: Float,
    /** Resolved Markdown text colors; an unspecified text background becomes transparent.
     * [config] retains the separate LaTeX theme. The host still owns the page background. */
    val color: Color,
    val backgroundColor: Color,
)

/**
 * A prepared formula in physical pixels. The content must draw this exact geometry and apply the
 * supplied modifier. Markdown owns block padding, centering, overflow scrolling and selection.
 * An inline baseline is measured from the content's top; null retains vertical centering.
 * This slot affects Compose rendering only, not HTML export or the original copied expression.
 */
class MarkdownMathContent(
    val widthPx: Float,
    val heightPx: Float,
    val baselinePx: Float? = null,
    val content: @Composable (Modifier) -> Unit,
) {
    init {
        require(widthPx.isFinite() && widthPx >= 0f) { "Math width must be finite and non-negative" }
        require(heightPx.isFinite() && heightPx >= 0f) { "Math height must be finite and non-negative" }
        require(baselinePx == null || baselinePx.isFinite() && baselinePx in 0f..heightPx) {
            "Math baseline must be finite and inside the content"
        }
    }
}

/** Owned by one Markdown composition; rendering and layout share each immutable prepared result. */
internal class MarkdownMathState(
    private val renderer: MarkdownMathRenderer,
    private val config: LatexConfig,
) {
    private val prepared = linkedMapOf<MarkdownMathRequest, MarkdownMathContent>()

    fun prepare(
        expression: String,
        displayMode: Boolean,
        hostTextStyle: TextStyle,
        density: Density,
        layoutDirection: LayoutDirection,
        maxWidthPx: Float,
        textMeasurer: TextMeasurer,
    ): MarkdownMathContent {
        val request = MarkdownMathRequest(
            expression, displayMode, config, density, hostTextStyle, layoutDirection,
            maxWidthPx.coerceAtLeast(0f),
            hostTextStyle.color.takeIf { it.isSpecified } ?: Color.Black,
            hostTextStyle.background.takeIf { it.isSpecified } ?: Color.Transparent,
        )
        prepared[request]?.let { return it }
        val result = renderer.prepare(request) ?: run {
            val style = hostTextStyle.copy(fontSize = config.fontSize)
            val text = textMeasurer.measure(expression, style = style, softWrap = false)
            MarkdownMathContent(text.size.width.toFloat(), text.size.height.toFloat(), text.firstBaseline) { modifier ->
                BasicText(expression, modifier = modifier, style = style, softWrap = false)
            }
        }
        if (prepared.size >= 128) prepared.remove(prepared.keys.first())
        prepared[request] = result
        return result
    }
}
