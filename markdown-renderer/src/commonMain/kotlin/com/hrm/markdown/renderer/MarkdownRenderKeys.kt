package com.hrm.markdown.renderer

import com.hrm.markdown.runtime.MarkdownPluginKey

/**
 * Compose rendering capabilities for already parsed Markdown content. Register an implementation
 * with `registrar.replace(MarkdownRenderKeys.Math, renderer)` in a directive plugin. Each key
 * can be registered independently and falls back to its built-in renderer when absent.
 */
object MarkdownRenderKeys {
    /** Renders inline and display formulas recognized by the Markdown parser. */
    val Math = MarkdownPluginKey<MarkdownMathRenderer>("markdown.render.math")

    /** Renders fenced and indented code blocks. */
    val CodeBlock = MarkdownPluginKey<MarkdownCodeBlockRenderer>("markdown.render.code-block")

    /** Renders inline code spans. */
    val InlineCode = MarkdownPluginKey<MarkdownInlineCodeRenderer>("markdown.render.inline-code")

    /** Loads and paints images, including safe HTML images and the image in a Figure. */
    val Image = MarkdownPluginKey<MarkdownImageRenderer>("markdown.render.image")
}
