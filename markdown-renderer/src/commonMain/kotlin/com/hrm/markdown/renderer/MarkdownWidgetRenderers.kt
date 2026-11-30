package com.hrm.markdown.renderer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.hrm.latex.renderer.measure.rememberLatexMeasurer
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.markdown.renderer.internal.layout.widget.WidgetPreparation
import com.hrm.markdown.renderer.internal.layout.widget.toPreparedWidget
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry

internal val LocalMarkdownWidgetRenderers = compositionLocalOf<MarkdownWidgetRenderers> {
    error("MarkdownWidgetRenderers must be provided by MarkdownDocumentRenderer")
}

/** The renderer choices resolved once for a document, before computing its layout. */
internal class MarkdownWidgetRenderers(
    val latexConfig: LatexConfig,
    val math: WidgetPreparation<MarkdownMathRequest>,
    val mathUsesConstraints: Boolean,
    val inlineCode: WidgetPreparation<MarkdownInlineCodeRequest>?,
    val codeBlock: MarkdownCodeBlockRenderer?,
) {
    val usesInlineConstraints: Boolean = mathUsesConstraints || inlineCode != null
}

@Composable
internal fun rememberMarkdownWidgetRenderers(
    config: LatexConfig = LatexConfig(),
    directiveRegistry: MarkdownDirectiveRegistry = MarkdownDirectiveRegistry.Empty,
): MarkdownWidgetRenderers {
    val mathRenderer = directiveRegistry.findReplacement(MarkdownRenderKeys.Math)
    val defaultMeasurer = if (mathRenderer == null) rememberLatexMeasurer(config) else null
    return remember(config, defaultMeasurer, directiveRegistry) {
        val math = if (defaultMeasurer != null) {
            prepareLatex(config, defaultMeasurer)
        } else {
            val renderer = checkNotNull(mathRenderer)
            WidgetPreparation { request -> renderer.prepare(request)?.toPreparedWidget() }
        }
        val inlineCode = directiveRegistry.findReplacement(MarkdownRenderKeys.InlineCode)?.let { renderer ->
            WidgetPreparation<MarkdownInlineCodeRequest> { request -> renderer.prepare(request).toPreparedWidget() }
        }
        MarkdownWidgetRenderers(
            latexConfig = config,
            math = math,
            mathUsesConstraints = mathRenderer != null,
            inlineCode = inlineCode,
            codeBlock = directiveRegistry.findReplacement(MarkdownRenderKeys.CodeBlock),
        )
    }
}
