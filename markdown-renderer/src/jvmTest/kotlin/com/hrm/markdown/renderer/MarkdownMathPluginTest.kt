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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.internal.MarkdownEngineHost
import com.hrm.markdown.renderer.internal.RendererFacadeState
import com.hrm.markdown.renderer.internal.layout.model.LayoutInlineBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutTableBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetRun
import com.hrm.markdown.renderer.internal.selection.buildSelectionIndex
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry
import com.hrm.markdown.runtime.MarkdownPluginRegistrar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownMathPluginTest {
    @Test
    fun should_reuse_prepared_geometry_for_painting_and_refresh_when_plugin_instance_changes() {
        val requests = mutableListOf<MarkdownMathRequest>()
        var width = 70f
        var color = Color.Red
        val renderer = MarkdownMathRenderer { request ->
            requests += request
            rectangle(width, request, color)
        }
        var currentPlugin by mutableStateOf(plugin(renderer))
        val document = MarkdownParser().parse(source)

        ImageComposeScene(400, 260, Density(1f)) {
            Markdown(
                document = document,
                enableScroll = false,
                enableSelection = false,
                directivePlugins = listOf(currentPlugin),
            )
        }.use { scene ->
            fun count(color: Color, frame: Long): Int {
                val pixels = scene.render(frame).toComposeImageBitmap().toPixelMap()
                return (0 until pixels.height).sumOf { y ->
                    (0 until pixels.width).count { x -> pixels[x, y] == color }
                }
            }
            assertTrue(count(Color.Red, 0) >= 70 * (32 + 52))
            val firstRequests = requests.toList()
            assertEquals(setOf(false, true), firstRequests.map { it.displayMode }.toSet())
            assertTrue(count(Color.Red, 16_000_000) > 0)
            assertEquals(firstRequests, requests)

            width = 110f
            color = Color.Blue
            currentPlugin = plugin(renderer)
            assertTrue(count(Color.Blue, 32_000_000) >= 110 * (32 + 52))
            assertEquals(0, count(Color.Red, 48_000_000))
        }
    }

    @Test
    fun should_use_formula_baseline_and_bound_table_formula_after_intrinsic_measurement() = runComposeUiTest {
        val requests = mutableListOf<MarkdownMathRequest>()
        val renderer = MarkdownMathRenderer { request ->
            requests += request
            val height = if (request.maxWidthPx.isFinite()) 64f else 32f
            MarkdownMeasuredContent(70f, height, baselinePx = 27f) {}
        }
        setContent {
            val config = MarkdownRenderOptions.Default
            val registry = remember { MarkdownDirectiveRegistry(listOf(plugin(renderer))) }
            val theme = remember { ResolvedMarkdownStyle() }
            val facade = RendererFacadeState(theme, config, registry, false)
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val math = rememberMarkdownWidgetRenderers(config.latexConfig, registry)
            remember(density, textMeasurer, math) {
                val host = MarkdownEngineHost()
                val document = MarkdownParser().parse(source + "\n\n| Formula |\n| --- |\n| \$a+b\$ |")
                val compiled = host.compile(document, facade)
                val copyText = buildSelectionIndex(compiled.blocks).entries.map { it.text }
                assertEquals(listOf("before a after", "a", "Formula\na+b"), copyText)
                fun session() = host.layoutSession(
                    compiled, facade, 320f, density = density, textMeasurer = textMeasurer, widgetRenderers = math,
                    diagramHostRegistry = DiagramHostRegistry(), layoutDirection = LayoutDirection.Rtl,
                )
                val layout = session()
                val inline = layout.blockAt(0) as LayoutInlineBlockModel
                val line = inline.lines.single()
                val run = line.runs.filterIsInstance<LayoutWidgetRun>().single()
                assertEquals(line.baseline, run.frame.top + 27f, 0.01f)
                assertEquals("a", run.alternateText)
                assertTrue(assertNotNull(run.sourceEnd) > assertNotNull(run.sourceStart))
                val block = layout.blockAt(1) as LayoutWidgetBlockModel
                val padding = with(density) { theme.layout.blockPadding.toPx() }
                assertEquals(64f + padding * 2, block.measurement.heightPx)
                assertEquals(320f - padding * 2, requests.single { it.displayMode }.maxWidthPx)

                val table = layout.blockAt(2) as LayoutTableBlockModel
                val bodyCell = table.rows.last().cells.single()
                assertTrue(bodyCell.contentFrame.height >= 64f)
                val tableRequests = requests.filter { it.expression == "a+b" }
                assertTrue(tableRequests.any { !it.maxWidthPx.isFinite() })
                assertTrue(tableRequests.any { it.maxWidthPx.isFinite() && it.maxWidthPx < 320f })
                assertTrue(requests.all { it.layoutDirection == LayoutDirection.Rtl })
                val calls = requests.size
                val again = session()
                assertSame(inline, again.blockAt(0))
                assertEquals(calls, requests.size)
            }
        }
        waitForIdle()
    }

    @Test
    fun should_reprepare_when_density_font_scale_or_width_changes() = runComposeUiTest {
        val requests = mutableListOf<MarkdownMathRequest>()
        val renderer = MarkdownMathRenderer { request ->
            requests += request
            rectangle(70f, request, Color.Red)
        }
        setContent {
            val registry = remember { MarkdownDirectiveRegistry(listOf(plugin(renderer))) }
            val math = rememberMarkdownWidgetRenderers(directiveRegistry = registry)
            remember(math) {
                fun prepare(density: Density, width: Float) = math.prepareMath(
                    "a", false, TextStyle(color = Color.Green), density, LayoutDirection.Ltr, width,
                )
                val initial = prepare(Density(1f), 200f)
                assertSame(initial, prepare(Density(1f), 200f))
                prepare(Density(2f), 200f)
                prepare(Density(1f, 1.5f), 200f)
                prepare(Density(1f), 150f)
                assertEquals(4, requests.size)
                assertTrue(requests.all { it.color == Color.Green })
            }
        }
        waitForIdle()
    }

    @Test
    fun should_leave_html_export_with_the_original_expression() {
        val registryPlugin = plugin(MarkdownMathRenderer { error("Compose formula renderer invoked by HTML export") })

        assertEquals(MarkdownHtml.render(source), MarkdownHtml.render(source, directivePlugins = listOf(registryPlugin)))
    }

    @Test
    fun should_reject_invalid_geometry() {
        for (invalid in listOf(Float.NaN, Float.POSITIVE_INFINITY, -1f)) {
            assertFailsWith<IllegalArgumentException> { MarkdownMeasuredContent(invalid, 30f) {} }
            assertFailsWith<IllegalArgumentException> { MarkdownMeasuredContent(30f, invalid) {} }
            assertFailsWith<IllegalArgumentException> { MarkdownMeasuredContent(30f, 30f, invalid) {} }
        }
        assertFailsWith<IllegalArgumentException> { MarkdownMeasuredContent(30f, 30f, 31f) {} }
    }

    private fun rectangle(width: Float, request: MarkdownMathRequest, color: Color) =
        MarkdownMeasuredContent(width, if (request.displayMode) 52f else 32f, baselinePx = 24f) { modifier ->
            Canvas(modifier) { drawRect(color) }
        }

    private fun plugin(renderer: MarkdownMathRenderer): MarkdownDirectivePlugin = object : MarkdownDirectivePlugin {
        override val id = "test-math"
        override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
            registrar.replace(MarkdownRenderKeys.Math, renderer)
        }
    }

    private companion object {
        const val source = "before \$a\$ after\n\n\$\$\na\n\$\$"
    }
}
