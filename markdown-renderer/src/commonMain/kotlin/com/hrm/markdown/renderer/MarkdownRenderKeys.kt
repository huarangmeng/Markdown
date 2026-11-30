package com.hrm.markdown.renderer

import com.hrm.markdown.runtime.MarkdownPluginKey

/** Built-in Compose rendering capabilities that a directive plugin can replace. */
object MarkdownRenderKeys {
    /** Renders inline and display formulas recognized by the Markdown parser. */
    val Math = MarkdownPluginKey<MarkdownMathRenderer>("markdown.render.math")

    /** Renders fenced and indented code blocks. */
    val CodeBlock = MarkdownPluginKey<MarkdownCodeBlockRenderer>("markdown.render.code-block")

    /** Renders inline code spans. */
    val InlineCode = MarkdownPluginKey<MarkdownInlineCodeRenderer>("markdown.render.inline-code")
}
