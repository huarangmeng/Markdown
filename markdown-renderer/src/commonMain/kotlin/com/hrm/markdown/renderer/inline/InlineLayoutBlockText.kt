package com.hrm.markdown.renderer.inline

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hrm.markdown.renderer.LocalMarkdownDirectiveRegistry
import com.hrm.markdown.renderer.LocalMarkdownRenderOptions
import com.hrm.markdown.renderer.LocalMarkdownWidgetRenderers
import com.hrm.markdown.renderer.LocalMarkdownStyle
import com.hrm.markdown.renderer.LocalMarkdownTextSearchState
import com.hrm.markdown.renderer.internal.selection.LocalMarkdownSelectionController
import com.hrm.markdown.renderer.internal.selection.selectableBlock
import com.hrm.markdown.renderer.LocalOnFootnoteClick
import com.hrm.markdown.renderer.LocalOnLinkClick
import com.hrm.markdown.renderer.ResolvedMarkdownStyle
import com.hrm.markdown.renderer.internal.compose.PaintInlineLayoutContent
import com.hrm.markdown.renderer.internal.core.model.InlineModel
import com.hrm.markdown.renderer.internal.layout.inline.InlineLayoutEpoch
import com.hrm.markdown.renderer.internal.layout.inline.InlineLayoutRuntime
import com.hrm.markdown.renderer.internal.layout.inline.buildInlineLayoutBlockFromResult
import com.hrm.markdown.renderer.internal.layout.inline.computeMaxIntrinsicWidthPx
import com.hrm.markdown.renderer.internal.layout.inline.computeMinIntrinsicWidthPx

@Composable
internal fun InlineLayoutBlockText(
    model: InlineModel,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    isHeading: Boolean = false,
    searchable: Boolean = false,
) {
    val theme = LocalMarkdownStyle.current
    val directiveRegistry = LocalMarkdownDirectiveRegistry.current
    val onLinkClick = LocalOnLinkClick.current
    val onFootnoteClick = LocalOnFootnoteClick.current
    val config = LocalMarkdownRenderOptions.current
    val widgetRenderers = LocalMarkdownWidgetRenderers.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val textMeasurer = rememberTextMeasurer()
    val inlineLayoutRuntime = remember { InlineLayoutRuntime() }
    val inlineLayoutEpoch = rememberInlineLayoutEpoch(
        theme = theme,
        directiveRegistry = directiveRegistry,
        config = config,
        onLinkClick = onLinkClick,
        onFootnoteClick = onFootnoteClick,
        widgetRenderers = widgetRenderers,
        density = density,
        textMeasurer = textMeasurer,
    )
    val renderAtWidth = remember(model, style, inlineLayoutEpoch, layoutDirection, inlineLayoutRuntime) {
        { widthPx: Float ->
            inlineLayoutRuntime.renderResult(
                model = model,
                style = style,
                epoch = inlineLayoutEpoch,
                theme = theme,
                directiveRegistry = directiveRegistry,
                onLinkClick = onLinkClick,
                onFootnoteClick = onFootnoteClick,
                widgetRenderers = widgetRenderers,
                density = density,
                textMeasurer = textMeasurer,
                maxWidthPx = widthPx,
                layoutDirection = layoutDirection,
            )
        }
    }
    val measurePolicy = remember(
        model.identity,
        renderAtWidth,
        style,
        density,
        textMeasurer,
        maxLines,
        inlineLayoutRuntime,
        inlineLayoutEpoch,
    ) {
        inlineLayoutBlockMeasurePolicy(
            model = model,
            renderAtWidth = renderAtWidth,
            style = style,
            density = density,
            textMeasurer = textMeasurer,
            maxLines = maxLines,
            inlineLayoutRuntime = inlineLayoutRuntime,
            inlineLayoutEpoch = inlineLayoutEpoch,
        )
    }

    Layout(
        modifier = modifier,
        content = {
            InlineLayoutBlockMeasuredContent(
                model = model,
                style = style,
                theme = theme,
                density = density,
                textMeasurer = textMeasurer,
                maxLines = maxLines,
                renderAtWidth = renderAtWidth,
                inlineLayoutRuntime = inlineLayoutRuntime,
                inlineLayoutEpoch = inlineLayoutEpoch,
                layoutDirection = layoutDirection,
                isHeading = isHeading,
                searchable = searchable,
            )
        },
        measurePolicy = measurePolicy,
    )
}

@Composable
private fun InlineLayoutBlockMeasuredContent(
    model: InlineModel,
    style: TextStyle,
    theme: ResolvedMarkdownStyle,
    density: Density,
    textMeasurer: TextMeasurer,
    maxLines: Int,
    renderAtWidth: (Float) -> InlineRenderResult,
    inlineLayoutRuntime: InlineLayoutRuntime,
    inlineLayoutEpoch: InlineLayoutEpoch,
    layoutDirection: LayoutDirection,
    isHeading: Boolean,
    searchable: Boolean,
) {
    BoxWithConstraints {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val inlineResult = renderAtWidth(maxWidthPx)
        val layoutBlock = remember(
            model,
            style,
            theme,
            density,
            textMeasurer,
            maxWidthPx,
            maxLines,
            inlineResult,
            inlineLayoutRuntime,
            inlineLayoutEpoch,
            layoutDirection,
        ) {
            buildInlineLayoutBlockFromResult(
                identity = model.identity,
                model = model,
                style = style,
                left = 0f,
                top = 0f,
                width = maxWidthPx,
                theme = theme,
                inlineResult = inlineResult,
                density = density,
                textMeasurer = textMeasurer,
                inlineLayoutRuntime = inlineLayoutRuntime,
                inlineLayoutEpoch = inlineLayoutEpoch,
                maxLines = maxLines,
                layoutDirection = layoutDirection,
            )
        }

        // Table cells use this exact painted layout; keep table-wide selection/copy unchanged.
        val controller = if (searchable && LocalMarkdownTextSearchState.current != null) {
            LocalMarkdownSelectionController.current
        } else null
        PaintInlineLayoutContent(
            block = layoutBlock.copy(isHeading = isHeading),
            modifier = Modifier.selectableBlock(layoutBlock, controller, selectionHighlight = false),
            onTextItemLayout = if (controller == null) null else { placements, result ->
                controller.registerTextLayout(layoutBlock.identity.stableId, placements, result)
            },
        )
    }
}

private fun inlineLayoutBlockMeasurePolicy(
    model: InlineModel,
    renderAtWidth: (Float) -> InlineRenderResult,
    style: TextStyle,
    density: Density,
    textMeasurer: TextMeasurer,
    maxLines: Int,
    inlineLayoutRuntime: InlineLayoutRuntime,
    inlineLayoutEpoch: InlineLayoutEpoch,
): MeasurePolicy = object : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurables.singleOrNull()?.measure(constraints)
        val width = placeable?.width ?: constraints.minWidth
        val height = placeable?.height ?: constraints.minHeight
        return layout(width, height) {
            placeable?.placeRelative(0, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = computeMinIntrinsicWidthPx(
        input = renderAtWidth(Float.POSITIVE_INFINITY).flowInput,
        style = style,
        textMeasurer = textMeasurer,
    )

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = computeMaxIntrinsicWidthPx(
        input = renderAtWidth(Float.POSITIVE_INFINITY).flowInput,
        style = style,
        textMeasurer = textMeasurer,
    )

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = measureIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = measureIntrinsicHeight(width)

    private fun measureIntrinsicHeight(width: Int): Int = inlineLayoutRuntime.intrinsicHeightPx(
        identity = model.identity,
        inlineResult = renderAtWidth(
            if (width == Constraints.Infinity || width <= 0) Float.POSITIVE_INFINITY else width.toFloat(),
        ),
        style = style,
        epoch = inlineLayoutEpoch,
        density = density,
        textMeasurer = textMeasurer,
        maxLines = maxLines,
        widthPx = width,
    )
}
