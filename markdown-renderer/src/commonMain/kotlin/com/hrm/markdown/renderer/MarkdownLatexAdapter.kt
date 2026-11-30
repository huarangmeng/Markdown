package com.hrm.markdown.renderer

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex
import com.hrm.latex.renderer.measure.LatexMeasurerState
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.markdown.renderer.internal.layout.widget.PreparedWidget
import com.hrm.markdown.renderer.internal.layout.widget.WidgetPreparation

internal fun MarkdownWidgetRenderers.prepareMath(
    expression: String,
    displayMode: Boolean,
    style: TextStyle,
    density: Density,
    layoutDirection: LayoutDirection,
    maxWidthPx: Float,
): PreparedWidget? = math.prepare(
    MarkdownMathRequest(
        expression = expression,
        displayMode = displayMode,
        fontSize = latexConfig.fontSize,
        density = density,
        hostTextStyle = style,
        layoutDirection = if (mathUsesConstraints) layoutDirection else LayoutDirection.Ltr,
        maxWidthPx = if (mathUsesConstraints) maxWidthPx.coerceAtLeast(0f) else Float.POSITIVE_INFINITY,
    ),
)

internal fun MarkdownWidgetRenderers.prepareMathBlock(
    expression: String,
    style: TextStyle,
    density: Density,
    layoutDirection: LayoutDirection,
    maxWidthPx: Float,
    textMeasurer: TextMeasurer,
): PreparedWidget {
    prepareMath(expression, true, style, density, layoutDirection, maxWidthPx)?.let { return it }
    val fallbackStyle = style.copy(fontSize = latexConfig.fontSize)
    val measured = textMeasurer.measure(
        text = expression,
        style = fallbackStyle,
        softWrap = false,
        density = density,
        layoutDirection = layoutDirection,
    )
    return PreparedWidget(measured.size.width.toFloat(), measured.size.height.toFloat()) {
        BasicText(expression, style = fallbackStyle, softWrap = false)
    }
}

internal fun prepareLatex(
    config: LatexConfig,
    measurer: LatexMeasurerState,
): WidgetPreparation<MarkdownMathRequest> = WidgetPreparation { request ->
    val latex = request.expression.trim()
    if (request.displayMode) {
        val dimensions = measurer.measure(latex)
        val height = dimensions?.heightPx ?: with(request.density) {
            (config.fontSize.value * 1.5f).sp.toPx().takeIf { it.isFinite() } ?: 0f
        }
        PreparedWidget(dimensions?.widthPx ?: 0f, height) {
            // Preserve the native LaTeX interactions and accessibility for display formulas.
            val density = LocalDensity.current
            val modifier = if (dimensions == null) Modifier else with(density) {
                Modifier.height(dimensions.heightPx.toDp())
            }
            Latex(latex, modifier = modifier, config = config)
        }
    } else {
        measurer.inlineContent(latex)?.let { inline ->
            val widthPx = with(request.density) { inline.placeholder.width.toPx() }
            val heightPx = with(request.density) { inline.placeholder.height.toPx() }
            PreparedWidget(widthPx, heightPx) { inline.children(request.expression) }
        }
    }
}
