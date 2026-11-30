package com.hrm.markdown.renderer.internal.layout.inline

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import com.hrm.markdown.renderer.inline.InlinePlaceholderId

internal data class InlineFlowInput(
    val segments: List<InlineFlowSegment>,
)

internal data class InlinePlaceholderLayoutSpec(
    val alternateText: String,
    val widthPx: Float,
    val heightPx: Float,
    val baselinePx: Float? = null,
)

internal sealed interface InlineFlowSegment {
    data class TextRun(
        val annotated: AnnotatedString,
        val sourceStart: Int? = null,
        val sourceEnd: Int? = null,
    ) : InlineFlowSegment

    data class InlineRun(
        val id: InlinePlaceholderId,
        val placeholder: InlinePlaceholderLayoutSpec,
        val sourceStart: Int? = null,
        val sourceEnd: Int? = null,
    ) : InlineFlowSegment

    data object Newline : InlineFlowSegment
}

/** Intrinsic and constrained widget measurements are separate render-cache inputs. */
internal data class InlineWidgetConstraints(
    val maxWidthPx: Float,
    val layoutDirection: LayoutDirection,
) {
    companion object {
        val Unconstrained = InlineWidgetConstraints(Float.POSITIVE_INFINITY, LayoutDirection.Ltr)
    }
}
