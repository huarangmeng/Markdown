package com.hrm.markdown.preview

import com.hrm.markdown.preview.plugins.renderDirectivePluginHtml
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkdownPreviewTest {
    @Test
    fun should_keepAllPreviewItemsUnique_when_consolidatingNavigation() {
        val groups = previewCategories.flatMap { it.groups }
        val items = groups.flatMap { it.items }

        assertTrue(previewCategories.isNotEmpty())
        assertTrue(previewCategories.all { it.groups.isNotEmpty() })
        assertTrue(groups.all { it.items.isNotEmpty() })
        assertEquals(items.size, items.map { it.id }.toSet().size)
    }

    @Test
    fun should_keep_registered_plugin_examples_in_plugin_category() {
        val pluginGroups = previewCategories.single { it.id == "plugins" }.groups
        val pluginIds = pluginGroups.flatMap { group -> group.items.map { it.id } }.toSet()

        assertTrue(pluginGroups.none { it.id == "directives" })

        assertTrue(pluginIds.containsAll(listOf(
            "plugin_video_basic",
            "plugin_inline_badge",
            "plugin_directive_html",
            "math_render_plugin",
            "code_render_plugin",
            "image_render_plugin",
        )))
    }

    @Test
    fun should_show_builtin_directive_syntax_in_extensions() {
        val syntax = previewCategories.single { it.id == "extensions" }.groups.single { it.id == "directives" }

        assertTrue(syntax.items.any { it.id == "self_closing_directive" })
        assertTrue(syntax.items.any { it.id == "inline_directive_basic" })
    }

    @Test
    fun should_run_both_directive_fallbacks_in_html_preview() {
        val html = renderDirectivePluginHtml()

        assertContains(html, "<figcaption>Compose &amp; Markdown</figcaption>")
        assertContains(html, "<strong class=\"layout-badge\">通过</strong>")
    }
}
