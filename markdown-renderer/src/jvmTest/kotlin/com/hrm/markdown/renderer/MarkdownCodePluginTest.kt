package com.hrm.markdown.renderer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.systemLatexFontFamilies
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.internal.MarkdownEngineHost
import com.hrm.markdown.renderer.internal.RendererFacadeState
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetBlockModel
import com.hrm.markdown.renderer.internal.selection.buildSelectionIndex
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry
import com.hrm.markdown.runtime.MarkdownPluginRegistrar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownCodePluginTest {
    @Test
    fun should_paint_both_replacements_and_restore_codehigh_when_plugin_is_removed() {
        val blockRequests = mutableListOf<MarkdownCodeBlockRequest>()
        val inlineRequests = mutableListOf<MarkdownInlineCodeRequest>()
        val plugin = CodePlugin(
            block = MarkdownCodeBlockRenderer { request ->
                blockRequests += request
                rectangle(75f, 38f, Color.Magenta)
            },
            inline = MarkdownInlineCodeRenderer { request ->
                inlineRequests += request
                rectangle(56f, 28f, Color.Green)
            },
        )
        var enabled by mutableStateOf(true)
        val document = MarkdownParser().parse(source)

        ImageComposeScene(400, 240, Density(1f)) {
            Markdown(
                document = document,
                latexConfig = testLatexConfig,
                enableScroll = false,
                enableSelection = false,
                directivePlugins = if (enabled) listOf(plugin) else emptyList(),
            )
        }.use { scene ->
            val replaced = scene.render(0).toComposeImageBitmap().toPixelMap()
            assertTrue((0 until replaced.height).sumOf { y ->
                (0 until replaced.width).count { x -> replaced[x, y] == Color.Magenta }
            } >= 75 * 38)
            assertTrue((0 until replaced.height).sumOf { y ->
                (0 until replaced.width).count { x -> replaced[x, y] == Color.Green }
            } >= 56 * 28)

            val code = blockRequests.single()
            assertEquals("kotlin", code.language)
            assertEquals("Demo.kt", code.title)
            assertEquals(12, code.startLine)
            assertEquals(setOf(2), code.highlightedLines)
            assertTrue(code.showLineNumbers)
            assertTrue(code.maxWidthPx.isFinite())
            assertEquals("greet()", inlineRequests.single().code)

            enabled = false
            val restored = scene.render(16_000_000).toComposeImageBitmap().toPixelMap()
            for (y in 0 until restored.height) for (x in 0 until restored.width) {
                assertTrue(restored[x, y] != Color.Magenta && restored[x, y] != Color.Green)
            }
            assertEquals(1, blockRequests.size)
            assertEquals(1, inlineRequests.size)
        }
    }

    @Test
    fun should_refresh_block_measurement_for_streaming_and_keep_header_and_source() = runComposeUiTest {
        val requests = mutableListOf<MarkdownCodeBlockRequest>()
        val plugin = CodePlugin(
            block = MarkdownCodeBlockRenderer { request ->
                requests += request
                rectangle(request.maxWidthPx + 80f, if (request.isStreaming) 76f else 42f, Color.Blue)
            },
        )
        setContent {
            val registry = remember { MarkdownDirectiveRegistry(listOf(plugin)) }
            val renderers = rememberMarkdownWidgetRenderers(testLatexConfig, registry)
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            remember(renderers, density, textMeasurer) {
                val host = MarkdownEngineHost()
                val facade = RendererFacadeState(
                    ResolvedMarkdownStyle(), MarkdownRenderOptions(latexConfig = testLatexConfig), registry, isStreaming = true,
                )
                val compiled = host.compile(MarkdownParser().parse(source), facade)
                val header = MarkdownComponents(codeBlockHeader = MarkdownBlockSlot(18.dp) {})
                fun layout(streaming: Boolean) = host.layoutSession(
                    compiled,
                    facade.copy(isStreaming = streaming),
                    viewportWidth = 280f,
                    density = density,
                    textMeasurer = textMeasurer,
                    widgetRenderers = renderers,
                    diagramHostRegistry = DiagramHostRegistry(),
                    layoutDirection = LayoutDirection.Rtl,
                    components = header,
                ).blockAt(1) as LayoutWidgetBlockModel

                val requestsBeforeLayout = requests.size
                val streaming = layout(true)
                val finished = layout(false)
                val headerPx = with(density) { 18.dp.roundToPx().toFloat() }
                assertEquals(76f + headerPx, streaming.frame.height, 0.01f)
                assertEquals(42f + headerPx, finished.frame.height, 0.01f)
                assertTrue(finished.measurement.scrollableHorizontally)
                assertEquals(360f, finished.measurement.prepared?.widthPx)
                assertEquals(listOf(true, false), requests.drop(requestsBeforeLayout).map { it.isStreaming })
                assertTrue(requests.all { it.layoutDirection == LayoutDirection.Rtl })
                assertEquals("val n = 1\nprintln(n)\n", buildSelectionIndex(compiled.blocks).entries.last().text)
            }
        }
        waitForIdle()
    }

    private fun rectangle(width: Float, height: Float, color: Color) =
        MarkdownMeasuredContent(width, height) { modifier ->
            Canvas(modifier) { drawRect(color) }
        }

    private class CodePlugin(
        val block: MarkdownCodeBlockRenderer,
        val inline: MarkdownInlineCodeRenderer? = null,
    ) : MarkdownDirectivePlugin {
        override val id = "test-code"
        override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
            registrar.replace(MarkdownRenderKeys.CodeBlock, block)
            inline?.let { registrar.replace(MarkdownRenderKeys.InlineCode, it) }
        }
    }

    private companion object {
        val testLatexConfig = LatexConfig(fontFamilies = systemLatexFontFamilies())

        val source = """
            Before `greet()` after.

            ~~~kotlin {title="Demo.kt" linenos=true startline=12 hl_lines="2"}
            val n = 1
            println(n)
            ~~~
        """.trimIndent()
    }
}
