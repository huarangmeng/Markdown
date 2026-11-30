package com.hrm.markdown.renderer.internal.layout.widget

import androidx.compose.ui.unit.dp
import com.hrm.codehigh.renderer.measureCodeBlockSize
import com.hrm.markdown.renderer.MarkdownCodeBlockInfo
import com.hrm.markdown.renderer.block.CodeHighBlockBody
import com.hrm.markdown.renderer.block.toRenderRequest
import com.hrm.markdown.renderer.prepareMathBlock
import com.hrm.markdown.renderer.internal.core.model.BlockWidgetModel
import com.hrm.markdown.renderer.internal.core.model.CodeBlockModel
import com.hrm.markdown.renderer.internal.core.model.CodeBlockWidgetModel
import com.hrm.markdown.renderer.internal.core.model.InternalRenderBlockModel
import com.hrm.markdown.renderer.internal.core.model.DiagramBlockWidgetModel
import com.hrm.markdown.renderer.internal.core.model.MathBlockWidgetModel
import com.hrm.markdown.renderer.internal.layout.engine.LayoutEnvironment
import com.hrm.markdown.renderer.internal.layout.model.BlockWidgetMeasurement
import kotlin.math.max

internal fun measureBlockWidget(
    block: InternalRenderBlockModel,
    widget: BlockWidgetModel,
    viewportWidthPx: Float,
    environment: LayoutEnvironment,
): BlockWidgetMeasurement {
    return when (widget) {
        is CodeBlockWidgetModel -> measureCodeWidget(block as CodeBlockModel, viewportWidthPx, environment)
        is MathBlockWidgetModel -> measureMathWidget(widget, viewportWidthPx, environment)
        is DiagramBlockWidgetModel -> measureDiagramWidget(widget, viewportWidthPx, environment)
    }
}

private fun measureCodeWidget(
    block: CodeBlockModel,
    viewportWidthPx: Float,
    environment: LayoutEnvironment,
): BlockWidgetMeasurement {
    val info = MarkdownCodeBlockInfo(block.code, block.language, block.title)
    val theme = environment.markdownTheme
    val prepared = environment.widgetRenderers.codeBlock?.prepare(
        info.toRenderRequest(
            showLineNumbers = block.showLineNumbers,
            startLine = block.startLine,
            highlightedLines = block.highlightedLines,
            isStreaming = environment.isStreaming,
            theme = theme,
            density = environment.density,
            layoutDirection = environment.layoutDirection,
            maxWidthPx = viewportWidthPx,
        ),
    )?.toPreparedWidget() ?: run {
        val dimensions = measureCodeBlockSize(
            code = block.code,
            language = block.language,
            title = block.title.orEmpty(),
            typography = theme.codeTypography,
            layout = theme.codeLayout,
            density = environment.density,
            textMeasurer = environment.textMeasurer,
        )
        PreparedWidget(viewportWidthPx, dimensions.height) {
            CodeHighBlockBody(info, block.showLineNumbers, block.startLine, block.highlightedLines)
        }
    }
    return BlockWidgetMeasurement(
        widthPx = max(viewportWidthPx, prepared.widthPx),
        heightPx = prepared.heightPx,
        scrollableHorizontally = prepared.widthPx > viewportWidthPx,
        prepared = prepared,
    )
}

private fun measureMathWidget(
    widget: MathBlockWidgetModel,
    viewportWidthPx: Float,
    environment: LayoutEnvironment,
): BlockWidgetMeasurement {
    val padding = with(environment.density) { environment.markdownTheme.layout.blockPadding.toPx() }
    val content = environment.widgetRenderers.prepareMathBlock(
        expression = widget.latex,
        style = environment.markdownTheme.bodyStyle,
        density = environment.density,
        layoutDirection = environment.layoutDirection,
        maxWidthPx = (viewportWidthPx - padding * 2f).coerceAtLeast(0f),
        textMeasurer = environment.textMeasurer,
    )
    val paddedWidth = content.widthPx + padding * 2f
    return BlockWidgetMeasurement(
        widthPx = max(viewportWidthPx, paddedWidth),
        heightPx = content.heightPx + padding * 2f,
        baselinePx = content.baselinePx?.plus(padding),
        scrollableHorizontally = paddedWidth > viewportWidthPx,
        prepared = content,
    )
}

private fun measureDiagramWidget(
    widget: DiagramBlockWidgetModel,
    viewportWidthPx: Float,
    environment: LayoutEnvironment,
): BlockWidgetMeasurement {
    val padding = with(environment.density) { environment.markdownTheme.layout.blockPadding.toPx() }
    val cachedHeight = environment.diagramHostRegistry.cachedHeightPx(widget.hostKey)
    if (cachedHeight != null) {
        return BlockWidgetMeasurement(
            widthPx = viewportWidthPx,
            heightPx = cachedHeight + padding * 2f,
        )
    }
    val lineCount = widget.code.lineSequence().count().coerceAtLeast(3)
    val preferredHeight = with(environment.density) {
        when (widget.diagramType.lowercase()) {
            "mermaid" -> 120.dp.toPx() + lineCount * 10.dp.toPx()
            "plantuml" -> 110.dp.toPx() + lineCount * 9.dp.toPx()
            else -> 100.dp.toPx() + lineCount * 8.dp.toPx()
        }
    }
    return BlockWidgetMeasurement(
        widthPx = viewportWidthPx,
        heightPx = preferredHeight.coerceAtLeast(with(environment.density) { 140.dp.toPx() }) +
            padding * 2f,
    )
}
