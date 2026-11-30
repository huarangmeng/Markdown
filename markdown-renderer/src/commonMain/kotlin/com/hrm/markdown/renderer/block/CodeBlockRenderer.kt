package com.hrm.markdown.renderer.block

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hrm.codehigh.renderer.CodeBlock
import com.hrm.markdown.renderer.LocalIsStreaming
import com.hrm.markdown.renderer.LocalMarkdownComponents
import com.hrm.markdown.renderer.LocalMarkdownDirectiveRegistry
import com.hrm.markdown.renderer.LocalMarkdownStyle
import com.hrm.markdown.renderer.MarkdownCodeBlockInfo
import com.hrm.markdown.renderer.MarkdownCodeBlockRequest
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.renderer.ResolvedMarkdownStyle
import com.hrm.markdown.renderer.internal.LocalMarkdownInteractions
import com.hrm.markdown.renderer.internal.layout.widget.PreparedWidget
import com.hrm.markdown.renderer.internal.layout.widget.toPreparedWidget

@Composable
internal fun FencedCodeBlockRenderer(
    text: String,
    language: String,
    title: String?,
    showLineNumbers: Boolean,
    startLine: Int,
    highlightedLines: Set<Int>,
    modifier: Modifier = Modifier,
    prepared: PreparedWidget? = null,
    scrollPrepared: Boolean = false,
) {
    val slot = LocalMarkdownComponents.current.codeBlockHeader
    val info = MarkdownCodeBlockInfo(text, language, title)
    val body: @Composable (Modifier) -> Unit = { bodyModifier ->
        if (prepared != null) {
            PaintPreparedCodeBlock(prepared, scrollPrepared, bodyModifier)
        } else {
            val registry = LocalMarkdownDirectiveRegistry.current
            val renderer = registry.findReplacement(MarkdownRenderKeys.CodeBlock)
            if (renderer == null) {
                CodeHighBlockBody(info, showLineNumbers, startLine, highlightedLines, bodyModifier)
            } else {
                val theme = LocalMarkdownStyle.current
                val density = LocalDensity.current
                val direction = LocalLayoutDirection.current
                val isStreaming = LocalIsStreaming.current
                BoxWithConstraints(bodyModifier.fillMaxWidth()) {
                    val viewportWidth = maxWidth
                    val widthPx = with(density) { viewportWidth.toPx() }
                    val widget = remember(registry, info, showLineNumbers, startLine, highlightedLines,
                        isStreaming, theme, density, direction, widthPx) {
                        renderer.prepare(
                            info.toRenderRequest(showLineNumbers, startLine, highlightedLines, isStreaming,
                                theme, density, direction, widthPx),
                        ).toPreparedWidget()
                    }
                    PaintPreparedCodeBlock(widget, widget.widthPx > widthPx, Modifier)
                }
            }
        }
    }
    if (slot == null) {
        body(modifier)
    } else {
        Column(modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(slot.height).clipToBounds()) {
                slot.content(info)
            }
            body(Modifier)
        }
    }
}

@Composable
internal fun IndentedCodeBlockRenderer(text: String, modifier: Modifier = Modifier) {
    FencedCodeBlockRenderer(
        text = text,
        language = "",
        title = null,
        showLineNumbers = true,
        startLine = 1,
        highlightedLines = emptySet(),
        modifier = modifier,
    )
}

@Composable
private fun PaintPreparedCodeBlock(prepared: PreparedWidget, scrollHorizontally: Boolean, modifier: Modifier) {
    val viewportModifier = if (scrollHorizontally) Modifier.horizontalScroll(rememberScrollState()) else Modifier
    Box(modifier.fillMaxWidth().then(viewportModifier)) {
        prepared.content()
    }
}

@Composable
internal fun CodeHighBlockBody(
    info: MarkdownCodeBlockInfo,
    showLineNumbers: Boolean,
    startLine: Int,
    highlightedLines: Set<Int>,
    modifier: Modifier = Modifier,
) {
    val theme = LocalMarkdownStyle.current
    val controller = LocalMarkdownInteractions.current
    val onTokenClick = remember(controller, controller?.codeTokenEnabled) {
        controller?.takeIf { it.codeTokenEnabled }?.let { it::codeToken }
    }
    CodeBlock(
        code = info.code.ifEmpty { " " },
        language = info.language,
        title = info.title.orEmpty(),
        modifier = modifier.fillMaxWidth(),
        isStreaming = LocalIsStreaming.current,
        colors = theme.codeColors,
        typography = theme.codeTypography,
        layout = theme.codeLayout,
        onTokenClick = onTokenClick,
        showLineNumbers = showLineNumbers,
        startLine = startLine,
        highlightedLines = highlightedLines,
    )
}

internal fun MarkdownCodeBlockInfo.toRenderRequest(
    showLineNumbers: Boolean,
    startLine: Int,
    highlightedLines: Set<Int>,
    isStreaming: Boolean,
    theme: ResolvedMarkdownStyle,
    density: Density,
    layoutDirection: LayoutDirection,
    maxWidthPx: Float,
): MarkdownCodeBlockRequest = MarkdownCodeBlockRequest(
    code = code,
    language = language,
    title = title,
    showLineNumbers = showLineNumbers,
    startLine = startLine,
    highlightedLines = highlightedLines,
    isStreaming = isStreaming,
    textStyle = TextStyle(color = theme.codeColors.text).merge(theme.codeTypography.text),
    backgroundColor = theme.codeColors.background,
    density = density,
    layoutDirection = layoutDirection,
    maxWidthPx = maxWidthPx,
)
