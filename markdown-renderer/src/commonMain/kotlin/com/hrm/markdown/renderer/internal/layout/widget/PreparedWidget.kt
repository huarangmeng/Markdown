package com.hrm.markdown.renderer.internal.layout.widget

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.hrm.markdown.renderer.MarkdownMeasuredContent

/** Geometry and content for one widget, prepared before document layout. */
internal class PreparedWidget(
    val widthPx: Float,
    val heightPx: Float,
    val baselinePx: Float? = null,
    val content: @Composable () -> Unit,
)

internal fun MarkdownMeasuredContent.toPreparedWidget(): PreparedWidget =
    PreparedWidget(widthPx, heightPx, baselinePx) {
        val density = LocalDensity.current
        val modifier = with(density) {
            Modifier.requiredSize(widthPx.toDp(), heightPx.toDp())
        }
        content(modifier)
    }
