package com.hrm.markdown.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hrm.codehigh.ast.CodeToken
import com.hrm.codehigh.ast.TokenType
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.parser.ast.Document
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownExtensionRenderingTest {
    @Test
    fun should_show_complete_nested_code_body_with_header_at_multiple_font_scales() {
        for (fontScale in listOf(1f, 1.8f)) runComposeUiTest {
            val document = MarkdownParser().parse("> ```kotlin {title=sample.kt}\n> val nestedValue = 42\n> ```\n\nafter")
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                    Box(Modifier.width(360.dp)) {
                        Markdown(
                            document,
                            enableScroll = false,
                            components = MarkdownComponents(codeBlockHeader = MarkdownBlockSlot(48.dp) {
                                BasicText("custom toolbar")
                            }),
                        )
                    }
                }
            }
            waitForIdle()
            val code = onNodeWithText("val nestedValue = 42", useUnmergedTree = true)
            code.assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            code.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val bounds = code.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.height >= layouts.single().size.height, "Code body was clipped at fontScale=$fontScale")
            val after = onNodeWithText("after", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(after.top >= bounds.bottom, "Following content overlapped code")
        }
    }

    @Test
    fun should_enable_citation_actions_and_use_latest_callback_with_selection_disabled() = runComposeUiTest {
        var interactions by mutableStateOf(MarkdownInteractions.Default)
        val document = MarkdownParser().parse("Claim [@source].")
        val calls = mutableListOf<String>()
        var event: MarkdownCitationClickEvent? = null
        setContent {
            Markdown(document, enableScroll = false, enableSelection = false, interactions = interactions)
        }
        waitForIdle()
        runOnIdle {
            interactions = MarkdownInteractions(onCitationClick = { event = it; calls += "old" })
        }
        waitForIdle()
        onAllNodes(hasClickAction(), useUnmergedTree = true).onFirst().performClick()
        fun textLayout(): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            onNode(
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasText("source", substring = true),
                useUnmergedTree = true,
            ).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }
        val before = textLayout()
        runOnIdle { interactions = MarkdownInteractions(onCitationClick = { event = it; calls += "new" }) }
        waitForIdle()
        assertSame(before.multiParagraph, textLayout().multiParagraph, "Replacing a handler must reuse shaped text")
        onAllNodes(hasClickAction(), useUnmergedTree = true).onFirst().performClick()
        assertEquals(listOf("old", "new"), calls)
        assertEquals("source", assertNotNull(event).key)
        assertTrue(assertNotNull(event.anchorBoundsInWindow).width > 0)
    }

    @Test
    fun should_forward_code_token_clicks_and_update_handlers_without_reshaping_text() {
        for (selectionEnabled in listOf(false, true)) runComposeUiTest {
            var interactions by mutableStateOf(MarkdownInteractions.Default)
            val source = "```kotlin\nval sample = 42\n```"
            val calls = mutableListOf<String>()
            var token: CodeToken? = null
            var renderedDocument: Document? = null
            setContent {
                Markdown(
                    markdown = source,
                    enableScroll = false,
                    enableSelection = selectionEnabled,
                    interactions = interactions,
                    components = MarkdownComponents(header = {
                        val document = LocalRendererDocument.current
                        SideEffect { renderedDocument = document }
                    }),
                )
            }
            waitUntil(timeoutMillis = 5_000) { renderedDocument != null }
            onNodeWithText("val sample = 42").performTouchInput { click(Offset(1f, center.y)) }
            assertTrue(calls.isEmpty())
            val originalDocument = assertNotNull(renderedDocument)
            runOnIdle {
                interactions = MarkdownInteractions(onCodeTokenClick = { token = it; calls += "old:${it.text}" })
            }
            onNodeWithText("val sample = 42").performTouchInput { click(Offset(1f, center.y)) }
            fun textLayout(): TextLayoutResult {
                val layouts = mutableListOf<TextLayoutResult>()
                onNodeWithText("val sample = 42").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                return layouts.single()
            }
            val before = textLayout()
            runOnIdle {
                interactions = MarkdownInteractions(onCodeTokenClick = { token = it; calls += "new:${it.text}" })
            }
            waitForIdle()
            assertSame(before.multiParagraph, textLayout().multiParagraph, "Replacing a handler must reuse shaped code")
            assertSame(originalDocument, renderedDocument, "Replacing a handler must reuse the parsed document")
            onNodeWithText("val sample = 42").performTouchInput { click(Offset(1f, center.y)) }
            assertEquals(TokenType.KEYWORD, assertNotNull(token).type)
            assertEquals(0..2, assertNotNull(token).range)
            runOnIdle { interactions = MarkdownInteractions.Default }
            onNodeWithText("val sample = 42").performTouchInput { click(Offset(1f, center.y)) }
            assertEquals(listOf("old:val", "new:val"), calls)
        }
    }

    @Test
    fun should_use_platform_uri_handler_when_link_action_is_not_overridden() = runComposeUiTest {
        var opened: String? = null
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) { opened = uri }
        }
        val document = MarkdownParser().parse("[guide](https://example.com/guide)")
        setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                Markdown(document, enableScroll = false, enableSelection = false)
            }
        }
        onAllNodes(hasClickAction(), useUnmergedTree = true).onFirst().performClick()
        assertEquals("https://example.com/guide", opened)
    }

    @Test
    fun should_wrap_plugin_images_and_resolve_gallery_with_selection_disabled() = runComposeUiTest {
        var event: MarkdownImageClickEvent? = null
        val document = MarkdownParser().parse("prefix ![first](same.png) ![second](same.png)")
        val plugin = testImagePlugin { data, modifier -> BasicText(data.altText, modifier) }
        setContent {
            Markdown(
                document,
                enableScroll = false,
                enableSelection = false,
                interactions = MarkdownInteractions(onImageClick = { event = it }),
                directivePlugins = listOf(plugin),
            )
        }
        waitForIdle()
        onAllNodes(hasClickAction(), useUnmergedTree = true)[1].performClick()
        val click = assertNotNull(event)
        assertEquals("second", click.image.altText)
        assertEquals(1, click.gallery.initialIndex)
        assertEquals(2, click.gallery.images.size)
        assertTrue(assertNotNull(click.anchorBoundsInWindow).width > 0)
    }

    @Test
    fun should_expand_and_collapse_html_details_without_reserving_hidden_body_height() {
        for (scroll in listOf(false, true)) runComposeUiTest {
            val document = MarkdownParser().parse("""
            <details><summary>Show details</summary>

            **Disclosure body**

            </details>

            Following content
            """.trimIndent())
            setContent { Markdown(document, enableScroll = scroll) }

            val button = onNode(hasContentDescription("Show details") and hasClickAction())
            val body = onNodeWithText("Disclosure body", useUnmergedTree = true)
            val tail = onNodeWithText("Following content", useUnmergedTree = true)
            body.assertDoesNotExist()
            val collapsedTop = tail.fetchSemanticsNode().boundsInRoot.top
            button.performClick()
            body.assertIsDisplayed()
            assertTrue(tail.fetchSemanticsNode().boundsInRoot.top > collapsedTop)
            button.performClick()
            body.assertDoesNotExist()
            assertEquals(collapsedTop, tail.fetchSemanticsNode().boundsInRoot.top, 1f)
        }
    }

    @Test
    fun should_render_html_table_cells_and_definition_list_in_markdown() = runComposeUiTest {
        val document = MarkdownParser().parse("""
            <table><tr><th colspan="2">Column</th></tr><tr><td><strong>Cell value</strong></td><td>Other value</td></tr></table>

            <dl><dt>Glossary term</dt><dd><p>Definition text</p></dd></dl>
        """.trimIndent())
        setContent { Markdown(document, enableScroll = false) }

        for (text in listOf("Column", "Cell value", "Other value", "Glossary term", "Definition text")) {
            onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun should_pass_markdown_html_and_figure_images_to_the_same_plugin() = runComposeUiTest {
        val document = MarkdownParser().parse("""
            Before ![inline](preview://inline =64x30) and <img src="https://example.com/safe.png" alt="html" width="56" height="24"> after.

            ![figure](preview://figure =120x64)

            <figure><img src="https://example.com/figure.png" alt="HTML figure" title="Image title" width="120" height="40"><figcaption>Visible caption</figcaption></figure>
        """.trimIndent())
        val images = linkedMapOf<String, MarkdownImageData>()
        val plugin = testImagePlugin { data, modifier ->
            SideEffect { images[data.altText] = data }
            BasicText("Plugin ${data.altText}", modifier)
        }

        setContent {
            Markdown(document, enableScroll = false, enableSelection = false, directivePlugins = listOf(plugin))
        }

        val alternatives = listOf("inline", "html", "figure", "HTML figure")
        for (altText in alternatives) {
            onNodeWithText("Plugin $altText", useUnmergedTree = true).assertExists()
        }
        onNodeWithText("Visible caption", useUnmergedTree = true).assertExists()
        runOnIdle {
            assertEquals(alternatives.toSet(), images.keys)
            assertEquals(64, images.getValue("inline").width)
            assertEquals(24, images.getValue("html").height)
            assertEquals(120, images.getValue("figure").width)
            val htmlFigure = images.getValue("HTML figure")
            assertEquals("Image title", htmlFigure.title)
            assertEquals(40, htmlFigure.height)
        }
    }

    @Test
    fun should_restore_coil_when_the_image_plugin_is_removed() = runComposeUiTest {
        val document = MarkdownParser().parse("Before ![sample](preview://sample =64x30) after")
        val plugin = testImagePlugin { _, modifier -> BasicText("Plugin image", modifier) }
        var enabled by mutableStateOf(true)

        setContent {
            Markdown(
                document,
                enableScroll = false,
                enableSelection = false,
                directivePlugins = if (enabled) listOf(plugin) else emptyList(),
            )
        }

        onNodeWithText("Plugin image").assertExists()
        runOnIdle { enabled = false }
        onNodeWithText("Plugin image").assertDoesNotExist()
        onNodeWithContentDescription("sample", useUnmergedTree = true).assertExists()
    }

    @Test
    fun should_measure_chrome_before_body_and_keep_toolbar_outside_table_scroll() = runComposeUiTest {
        val document = MarkdownParser().parse("""
            ```kotlin
            val value = 1
            ```

            | header |
            | --- |
            | body |
        """.trimIndent())
        setContent {
            Markdown(
                document,
                enableScroll = false,
                components = MarkdownComponents(
                    codeBlockHeader = MarkdownBlockSlot(36.dp) {
                        Box(Modifier.size(10.dp).testTag("code-toolbar"))
                    },
                    tableToolbar = MarkdownBlockSlot(28.dp) {
                        BasicText("table toolbar", Modifier.testTag("table-toolbar"))
                    },
                ),
            )
        }
        waitForIdle()
        val toolbar = onNodeWithTag("table-toolbar").fetchSemanticsNode().boundsInRoot
        val body = onNodeWithText("header", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(body.top >= toolbar.bottom)
        onNodeWithTag("code-toolbar").assertExists()
    }
}
