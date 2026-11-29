package com.hrm.markdown.renderer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import com.hrm.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownFootnoteNavigationTest {
    @Test
    fun should_preserveFootnoteNavigationAndReturn_when_observingInlineClicksInExternalScroll() = runComposeUiTest {
        lateinit var scroll: ScrollState
        val footnoteClicks = mutableListOf<MarkdownInlineElementClickEvent>()
        val source = "Reference[^note]\n\n" + (1..60).joinToString("\n\n") { "Filler paragraph $it." } + "\n\n[^note]: Footnote destination"
        val document = MarkdownParser().parse(source)
        val style = ResolvedMarkdownStyle()
        setContent {
            scroll = rememberScrollState()
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Markdown(
                    document = document,
                    colors = style.colors,
                    typography = style.typography,
                    layout = style.layout,
                    diagramTheme = style.diagramTheme,
                    enableScroll = false,
                    externalScrollState = scroll,
                    interactions = MarkdownInteractions(onInlineElementClick = { event ->
                        if (event.kind == InlineElementKinds.Footnote) footnoteClicks += event
                    }),
                )
            }
        }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Reference", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Footnote destination").assertIsNotDisplayed()
        val positionBefore = scroll.value
        val reference = onAllNodes(
            hasText("[1]", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        )[0]
        val layouts = mutableListOf<TextLayoutResult>()
        reference.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val text = layouts.single()
        val start = text.layoutInput.text.text.indexOf("[1]")
        val links = text.layoutInput.text.getLinkAnnotations(start, start + 3)
        assertEquals(1, links.size, "The footnote action and observer must share one link")
        assertEquals(start, links.single().start)
        assertEquals(start + 3, links.single().end)
        val glyph = text.getBoundingBox(start + 1)
        reference.performTouchInput { click(glyph.center) }
        waitUntil(timeoutMillis = 5_000) { scroll.value > positionBefore }
        onNodeWithText("Footnote destination").assertIsDisplayed()
        val click = footnoteClicks.single()
        assertEquals("[1]", click.text)
        val bounds = assertNotNull(click.anchorBoundsInWindow)
        assertTrue(bounds.width > 0 && bounds.height > 0)
        onNodeWithText("↩").performClick()
        waitUntil(timeoutMillis = 5_000) { scroll.value == positionBefore }
        onNodeWithText("Reference", substring = true).assertIsDisplayed()
    }
}
