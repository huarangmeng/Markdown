package com.hrm.markdown.renderer.block

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.rememberTextMeasurer
import com.hrm.markdown.renderer.LocalMarkdownWidgetRenderers
import com.hrm.markdown.renderer.LocalMarkdownStyle
import com.hrm.markdown.renderer.prepareMathBlock
import com.hrm.markdown.renderer.internal.layout.widget.PreparedWidget

/** Paints a display formula inside the Markdown-owned padding and scroll container. */
@Composable
internal fun MathBlockRenderer(
    latex: String,
    modifier: Modifier = Modifier,
    prepared: PreparedWidget? = null,
) {
    val theme = LocalMarkdownStyle.current
    BoxWithConstraints(modifier.fillMaxWidth().padding(theme.layout.blockPadding)) {
        val density = LocalDensity.current
        val viewportWidth = maxWidth
        val content = prepared ?: LocalMarkdownWidgetRenderers.current.prepareMathBlock(
            expression = latex,
            style = theme.bodyStyle,
            density = density,
            layoutDirection = LocalLayoutDirection.current,
            maxWidthPx = with(density) { viewportWidth.toPx() },
            textMeasurer = rememberTextMeasurer(),
        )
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Box(Modifier.widthIn(min = viewportWidth), contentAlignment = Alignment.Center) {
                content.content()
            }
        }
    }
}
