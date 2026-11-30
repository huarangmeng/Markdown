package com.hrm.markdown.renderer

import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar

internal fun testImagePlugin(renderer: MarkdownImageRenderer): MarkdownDirectivePlugin = object : MarkdownDirectivePlugin {
    override val id = "test-image"
    override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
        registrar.replace(MarkdownRenderKeys.Image, renderer)
    }
}
