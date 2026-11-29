package com.hrm.markdown.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.VerbatimTtsAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.sp
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.internal.compose.bindMarkdownLinks
import com.hrm.markdown.renderer.internal.MarkdownInteractionController
import com.hrm.markdown.renderer.internal.core.compile.DefaultRenderModelCompiler
import com.hrm.markdown.renderer.internal.core.compile.RenderCompileEnvironment
import com.hrm.markdown.renderer.internal.imageOccurrences
import com.hrm.markdown.renderer.inline.encodeInlineElementAnnotation
import com.hrm.markdown.renderer.internal.core.model.SpanMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertIs
import kotlin.test.assertSame

class MarkdownInteractionsTest {
    @Test
    fun should_dispatch_to_latest_handlers_without_replacing_document() {
        val document = compile("Citation [@source].")
        val controller = MarkdownInteractionController()
        val calls = mutableListOf<String>()
        controller.update(document, MarkdownInteractions(onCitationClick = { calls += "old:${it.key}" }))
        controller.citation("source", 42, null)
        controller.update(document, MarkdownInteractions(onCitationClick = { calls += "new:${it.key}" }))
        controller.citation("source", 42, null)
        controller.update(document, MarkdownInteractions.Default)
        controller.citation("source", 42, null)
        assertEquals(listOf("old:source", "new:source"), calls)
        assertEquals(false, controller.citationEnabled)
    }

    @Test
    fun inline_element_dispatcher_tracks_latest_handler_and_disabled_state() {
        val document = compile("Highlight ==marked== run.")
        val controller = MarkdownInteractionController()
        val calls = mutableListOf<String>()
        controller.update(document, MarkdownInteractions(onInlineElementClick = { calls += "old:${it.kind}:${it.text}" }))
        controller.inlineElement("highlight", "marked", emptyMap(), emptyMap(), 7, null)
        controller.update(document, MarkdownInteractions(onInlineElementClick = { calls += "new:${it.kind}:${it.text}" }))
        controller.inlineElement("highlight", "marked", mapOf("k" to "v"), mapOf("a" to "b"), 7, null)
        controller.update(document, MarkdownInteractions.Default)
        controller.inlineElement("highlight", "marked", emptyMap(), emptyMap(), 7, null)
        assertEquals(listOf("old:highlight:marked", "new:highlight:marked"), calls)
        assertEquals(false, controller.inlineElementEnabled)
    }

    @Test
    fun opaque_attributes_reach_the_event_untouched() {
        val document = compile("plain")
        val controller = MarkdownInteractionController()
        var event: MarkdownInlineElementClickEvent? = null
        controller.update(document, MarkdownInteractions(onInlineElementClick = { event = it }))
        controller.inlineElement(
            kind = "highlight",
            text = "marked",
            payload = mapOf("k" to "v"),
            attributes = mapOf("data-any" to "1", "class" to "x", "id" to "n"),
            id = 9,
            bounds = null,
        )
        val click = assertNotNull(event)
        assertEquals(mapOf("k" to "v"), click.payload)
        assertEquals(mapOf("data-any" to "1", "class" to "x", "id" to "n"), click.attributes)
        assertEquals(9L, click.occurrenceId)
    }

    @Test
    fun inline_element_annotation_round_trips_kind_payload_and_attributes() {
        val mark = SpanMark(
            kind = "highlight",
            payload = mapOf("k" to "v"),
            attributes = mapOf("data-any" to "1", "class" to "x"),
        )
        val encoded = encodeInlineElementAnnotation(42L, mark)
        val parts = encoded.split('|')
        assertEquals("42", parts[0])
        assertEquals("highlight", parts[1])
        assertEquals(mapOf("k" to "v"), decodePairsForTest(parts[2]))
        assertEquals(mapOf("data-any" to "1", "class" to "x"), decodePairsForTest(parts[3]))
    }

    private fun decodePairsForTest(segment: String): Map<String, String> =
        segment.split(0x1f.toChar()).mapNotNull { entry ->
            val eq = entry.indexOf('=')
            if (eq <= 0) null else entry.take(eq) to entry.substring(eq + 1)
        }.toMap()

    @Test
    fun should_keep_duplicate_urls_and_nested_images_in_document_order() {
        val document = compile("""
            prefix ![first](same.png) suffix

            > ![second](same.png)

            | image |
            | --- |
            | ![third](last.png) |
        """.trimIndent())
        val images = document.blocks.imageOccurrences()
        assertEquals(listOf("same.png", "same.png", "last.png"), images.map { it.image.url })
        assertNotEquals(images[0].occurrenceId, images[1].occurrenceId)
        assertEquals(3, images.map { it.occurrenceId }.toSet().size)
    }

    @Test
    fun should_keep_click_gallery_bound_to_clicked_snapshot_after_stream_update() {
        val oldDocument = compile("prefix ![first](same.png) and ![second](same.png)")
        val controller = MarkdownInteractionController()
        var event: MarkdownImageClickEvent? = null
        val handlers = MarkdownInteractions(onImageClick = { event = it })
        controller.update(oldDocument, handlers)
        val second = oldDocument.blocks.imageOccurrences()[1]
        controller.image(second.image, second.occurrenceId, null)
        controller.update(compile("![replacement](new.png)"), handlers)
        val click = assertNotNull(event)
        assertEquals(1, click.gallery.initialIndex)
        assertEquals(listOf("same.png", "same.png"), click.gallery.images.map { it.image.url })
        assertSame(click.gallery, click.gallery)
    }

    @Test
    fun image_click_falls_back_to_inline_element_dispatch_without_dedicated_handler() {
        val document = compile("![alt](pic.png)")
        val controller = MarkdownInteractionController()
        var dedicated: MarkdownImageClickEvent? = null
        var unified: MarkdownInlineElementClickEvent? = null
        controller.update(document, MarkdownInteractions(onImageClick = { dedicated = it }))
        val occurrence = document.blocks.imageOccurrences().single()
        controller.image(occurrence.image, occurrence.occurrenceId, null)
        controller.update(document, MarkdownInteractions(onInlineElementClick = { unified = it }))
        controller.image(occurrence.image, occurrence.occurrenceId, null)
        controller.update(document, MarkdownInteractions(onImageClick = { dedicated = it }, onInlineElementClick = { unified = it }))
        controller.image(occurrence.image, occurrence.occurrenceId, null)
        assertNotNull(dedicated)
        assertNotNull(unified)
        assertEquals(InlineElementKinds.Image, assertNotNull(unified).kind)
        assertEquals("alt", assertNotNull(unified).text)
        assertEquals("pic.png", assertNotNull(unified).payload["url"])
        assertNotNull(assertNotNull(unified).image)
    }

    @Test
    fun should_shareOneLinkAndPreserveAnnotations_when_observingFootnote() {
        val calls = mutableListOf<String>()
        val styles = TextLinkStyles(
            style = SpanStyle(baselineShift = BaselineShift.Superscript),
            focusedStyle = SpanStyle(color = Color.Red),
            hoveredStyle = SpanStyle(color = Color.Green),
            pressedStyle = SpanStyle(color = Color.Blue),
        )
        val original = LinkAnnotation.Clickable("footnote", styles) { calls += "navigate" }
        val observer = LinkAnnotation.Clickable("footnote", linkInteractionListener = { calls += "observe" })
        val text = buildAnnotatedString {
            append("[1]")
            addStyle(SpanStyle(fontSize = 12.sp), 0, 3)
            addStyle(ParagraphStyle(lineHeight = 18.sp), 0, 3)
            addStringAnnotation("markdown:inline-element", "42|footnote|label=note|", 0, 3)
            addTtsAnnotation(VerbatimTtsAnnotation("footnote one"), 0, 3)
            addLink(original, 0, 3)
        }
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) { error("Footnotes must not open URLs") }
        }
        assertSame(text, bindMarkdownLinks(text, emptyList(), uriHandler))
        val result = bindMarkdownLinks(text, listOf(AnnotatedString.Range(observer, 0, 3)), uriHandler)
        val link = assertIs<LinkAnnotation.Clickable>(result.getLinkAnnotations(0, 3).single().item)
        assertEquals("footnote", link.tag)
        assertSame(styles, link.styles)
        assertEquals(
            text.flatMapAnnotations { if (it.item is LinkAnnotation) emptyList() else listOf(it) },
            result.flatMapAnnotations { if (it.item is LinkAnnotation) emptyList() else listOf(it) },
        )
        assertEquals("[1]", splitLinkText(result))
        link.linkInteractionListener!!.onClick(link)
        assertEquals(listOf("observe", "navigate"), calls)
    }

    @Test
    fun should_keepNestedAndSeparateObservers_when_splittingUrl() {
        val calls = mutableListOf<String>()
        val styles = TextLinkStyles(style = SpanStyle(color = Color.Blue))
        val original = LinkAnnotation.Url("https://example.com", styles)
        val text = buildAnnotatedString {
            append("abcdefghij")
            addLink(original, 0, 10)
        }
        fun observer(tag: String, start: Int, end: Int) = AnnotatedString.Range(
            LinkAnnotation.Clickable(tag, linkInteractionListener = { calls += tag }), start, end,
        )
        val result = bindMarkdownLinks(text, listOf(
            observer("second", 6, 9), observer("outer", 1, 5), observer("inner", 2, 4),
        ), object : UriHandler {
            override fun openUri(uri: String) { calls += uri }
        })
        val links = result.getLinkAnnotations(0, result.length)
        assertEquals(listOf(0 to 1, 1 to 2, 2 to 4, 4 to 5, 5 to 6, 6 to 9, 9 to 10),
            links.map { it.start to it.end })
        assertEquals(text.text, splitLinkText(result))
        for (range in links) {
            val link = assertIs<LinkAnnotation.Url>(range.item)
            assertEquals(original.url, link.url)
            assertSame(styles, link.styles)
            if (range.start in listOf(1, 2, 4, 6)) {
                link.linkInteractionListener!!.onClick(link)
            } else {
                assertSame(original, link)
            }
        }
        assertEquals(listOf(
            "outer", original.url,
            "outer", "inner", original.url,
            "outer", original.url,
            "second", original.url,
        ), calls)
    }

    @Test
    fun should_keepOriginalUrlListener_when_observerPartiallyOverlapsLink() {
        var originalClicks = 0
        var observerClicks = 0
        var clicked: LinkAnnotation? = null
        val original = LinkAnnotation.Url("https://example.com", linkInteractionListener = {
            originalClicks++
            clicked = it
        })
        val text = buildAnnotatedString {
            append("abcdef")
            addLink(original, 0, 4)
        }
        val observer = LinkAnnotation.Clickable("highlight", linkInteractionListener = { observerClicks++ })
        val result = bindMarkdownLinks(text, listOf(AnnotatedString.Range(observer, 2, 6)), object : UriHandler {
            override fun openUri(uri: String) { error("A URL listener replaces default navigation") }
        })
        val links = result.getLinkAnnotations(0, 6)
        assertEquals(listOf(0 to 2, 2 to 4, 4 to 6), links.map { it.start to it.end })
        assertEquals(text.text, splitLinkText(result))
        links[1].item.let { it.linkInteractionListener!!.onClick(it) }
        assertEquals(1, originalClicks)
        assertEquals(1, observerClicks)
        assertSame(original, clicked)
        links[2].item.let { it.linkInteractionListener!!.onClick(it) }
        assertEquals(1, originalClicks)
        assertEquals(2, observerClicks)
    }

    @Test
    fun should_sortLinksAndKeepGaps_when_observersAndLinksAreOutOfOrder() {
        val text = buildAnnotatedString {
            append("0123456789")
            addLink(LinkAnnotation.Url("https://example.com/end"), 8, 10)
            addLink(LinkAnnotation.Url("https://example.com/start"), 0, 2)
        }
        val calls = mutableListOf<String>()
        val result = bindMarkdownLinks(text, listOf(
            AnnotatedString.Range(LinkAnnotation.Clickable("second", linkInteractionListener = { calls += "second" }), 6, 7),
            AnnotatedString.Range(LinkAnnotation.Clickable("first", linkInteractionListener = { calls += "first" }), 3, 5),
        ), object : UriHandler {
            override fun openUri(uri: String) { error("Only observers are clicked") }
        })
        val links = result.getLinkAnnotations(0, text.length)
        assertEquals(listOf(0 to 2, 3 to 5, 6 to 7, 8 to 10), links.map { it.start to it.end })
        assertEquals(text.text, splitLinkText(result))
        links[1].item.let { it.linkInteractionListener!!.onClick(it) }
        links[2].item.let { it.linkInteractionListener!!.onClick(it) }
        assertEquals(listOf("first", "second"), calls)
    }

    @Test
    fun should_keepComposeUrlFailureHandling_when_observingUrlWithoutListener() {
        var observed = 0
        var opened = 0
        val text = buildAnnotatedString {
            append("link")
            addLink(LinkAnnotation.Url("invalid"), 0, 4)
        }
        val result = bindMarkdownLinks(text, listOf(AnnotatedString.Range(
            LinkAnnotation.Clickable("highlight", linkInteractionListener = { observed++ }), 0, 4,
        )), object : UriHandler {
            override fun openUri(uri: String) {
                opened++
                throw IllegalArgumentException("Cannot open URI")
            }
        })
        val link = result.getLinkAnnotations(0, 4).single().item
        link.linkInteractionListener!!.onClick(link)
        assertEquals(1, observed)
        assertEquals(1, opened)
    }

    // Mirrors the forward-only slicing used by Compose Web's accessibility text/link split.
    private fun splitLinkText(text: AnnotatedString): String = buildString {
        var lastEnd = 0
        for (link in text.getLinkAnnotations(0, text.length)) {
            append(text.text, lastEnd, link.start)
            append(text.text, link.start, link.end)
            lastEnd = link.end
        }
        append(text.text, lastEnd, text.length)
    }

    private fun compile(markdown: String) = DefaultRenderModelCompiler.compile(
        MarkdownParser().parse(markdown), RenderCompileEnvironment(),
    )
}
