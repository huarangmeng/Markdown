package com.hrm.markdown.renderer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.systemLatexFontFamilies
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.internal.MarkdownEngineHost
import com.hrm.markdown.renderer.internal.RendererFacadeState
import com.hrm.markdown.renderer.internal.layout.model.LayoutInlineBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetRun
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownMathRendererTest {
    private val config = LatexConfig(fontFamilies = systemLatexFontFamilies())

    @Test
    fun preparedGeometryControlsInlineBaselineBlockSizeAndCacheIdentity() = runComposeUiTest {
        val requests = mutableListOf<MarkdownMathRequest>()
        val first = renderer(70f, Color.Red, requests)
        val second = renderer(110f, Color.Blue, requests)
        setContent {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val state = rememberMarkdownLatexState(config)
            val facade = RendererFacadeState(ResolvedMarkdownStyle(), MarkdownRenderOptions(latexConfig = config), MarkdownDirectiveRegistry.Empty, false)
            val host = remember { MarkdownEngineHost() }
            val source = "before \$a\$ after\n\n\$\$\na\n\$\$"
            val document = remember { host.compile(MarkdownParser().parse(source), facade) }
            remember(state.measurer, density, textMeasurer) {
                val custom = MarkdownMathState(first, config)
                fun layout(math: MarkdownMathState) = host.layoutSession(
                    document, facade, 320f, density = density, textMeasurer = textMeasurer,
                    latexMeasurer = state.measurer, mathState = math, diagramHostRegistry = DiagramHostRegistry(),
                )
                val initial = layout(custom)
                val inline = initial.blockAt(0) as LayoutInlineBlockModel
                val mathRun = inline.lines.single().runs.filterIsInstance<LayoutWidgetRun>().single()
                assertEquals(70f, mathRun.naturalWidthPx)
                assertEquals(32f, mathRun.frame.height)
                assertEquals(inline.lines.single().baseline, mathRun.frame.top + 24f, 0.001f)
                val block = initial.blockAt(1) as LayoutWidgetBlockModel
                val padding = with(density) { facade.theme.layout.blockPadding.toPx() }
                assertEquals(52f + padding * 2, block.measurement.heightPx)
                assertEquals(70f, assertNotNull(block.measurement.mathContent).widthPx)
                val calls = requests.size
                val again = layout(custom)
                assertSame(inline, again.blockAt(0))
                assertSame(block, again.blockAt(1))
                assertEquals(calls, requests.size)
                val changed = layout(MarkdownMathState(second, config))
                assertNotSame(inline, changed.blockAt(0))
                assertEquals(110f, (changed.blockAt(0) as LayoutInlineBlockModel).inlinePayloads.values.single().placeholder.widthPx)
                assertEquals(setOf(false, true), requests.map { it.displayMode }.toSet())
                assertTrue(requests.all { it.expression.trim() == "a" && it.config === config })
                assertTrue(requests.all { it.maxWidthPx > 0 && it.maxWidthPx.isFinite() })
                assertEquals("a", mathRun.alternateText)
                assertTrue(mathRun.sourceEnd!! > mathRun.sourceStart!!)
            }
        }
        waitForIdle()
    }

    @Test
    fun actualPaintingReusesPreparedResultAndUpdatesSameFormulaSlot() {
        val requests = mutableListOf<MarkdownMathRequest>()
        var provider by mutableStateOf(renderer(70f, Color.Red, requests))
        val source = "before \$a\$ after\n\n\$\$\na\n\$\$"
        val document = MarkdownParser().parse(source)
        ImageComposeScene(400, 260, Density(1f)) {
            Markdown(document = document, latexConfig = config, enableScroll = false, enableSelection = false,
                components = MarkdownComponents(math = provider))
        }.use { scene ->
            fun count(color: Color, frame: Long): Int {
                val pixels = scene.render(frame).toComposeImageBitmap().toPixelMap()
                return (0 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels[x,y] == color } }
            }
            assertTrue(count(Color.Red, 0) >= 70 * (32 + 52))
            val calls = requests.size
            assertTrue(count(Color.Red, 16_000_000) > 0)
            assertEquals(calls, requests.size, "painting must reuse synchronous preparation")
            provider = renderer(110f, Color.Blue, requests)
            assertTrue(count(Color.Blue, 32_000_000) >= 110 * (32 + 52))
            assertEquals(0, count(Color.Red, 48_000_000))
            assertTrue(requests.size > calls)
        }
    }

    @Test
    fun tableIntrinsicAndFiniteWidthPreparationsKeepTheirOwnFlowGeometry() = runComposeUiTest {
        setContent {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val latex = rememberMarkdownLatexState(config).measurer
            val facade = RendererFacadeState(ResolvedMarkdownStyle(), MarkdownRenderOptions(latexConfig = config), MarkdownDirectiveRegistry.Empty, false)
            remember(latex, density, textMeasurer) {
                val host = MarkdownEngineHost()
                val document = host.compile(MarkdownParser().parse("| Formula |\n| --- |\n| \$a\$ |"), facade)
                val table = document.blocks.single() as com.hrm.markdown.renderer.internal.core.model.TableBlockModel
                val model = table.rows.last().cells.single().inline
                val custom = MarkdownMathState(MarkdownMathRenderer { request ->
                    MarkdownMathContent(70f, if (request.maxWidthPx.isFinite()) 80f else 32f, 24f) {}
                }, config)
                val runtime = com.hrm.markdown.renderer.internal.layout.inline.InlineLayoutRuntime()
                val epoch = com.hrm.markdown.renderer.internal.layout.inline.inlineLayoutEpoch(
                    facade.theme, MarkdownDirectiveRegistry.Empty, facade.config, null, null,
                    density, textMeasurer, latex, custom,
                )
                fun result(width: Float) = runtime.renderResult(
                    model, facade.theme.bodyStyle, epoch, facade.theme, MarkdownDirectiveRegistry.Empty,
                    null, null, latex, density, textMeasurer, custom, LayoutDirection.Ltr, width,
                )
                fun flow(input: com.hrm.markdown.renderer.inline.InlineRenderResult) = runtime.flowLayout(
                    model.identity, input, facade.theme.bodyStyle, epoch, density, textMeasurer, 160f, Int.MAX_VALUE,
                )
                val intrinsic = result(Float.POSITIVE_INFINITY)
                val finite = result(160f)
                assertEquals(32f, intrinsic.paintPayloads.values.single().placeholder.heightPx)
                assertEquals(80f, finite.paintPayloads.values.single().placeholder.heightPx)
                val first = flow(intrinsic)
                val second = flow(finite)
                assertTrue(second.heightPx > first.heightPx)
                assertSame(first, flow(intrinsic))
                assertSame(second, flow(finite))
            }
        }
        waitForIdle()
    }

    @Test
    fun validatesGeometryAndRepreparesChangedPhysicalInputs() {
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, -1f)) {
            assertFailsWith<IllegalArgumentException> { MarkdownMathContent(value, 20f) {} }
            assertFailsWith<IllegalArgumentException> { MarkdownMathContent(20f, value) {} }
            assertFailsWith<IllegalArgumentException> { MarkdownMathContent(20f, 20f, value) {} }
        }
        assertFailsWith<IllegalArgumentException> { MarkdownMathContent(20f, 20f, 21f) {} }
        val requests = mutableListOf<MarkdownMathRequest>()
        val state = MarkdownMathState(renderer(70f, Color.Red, requests), config)
        val textMeasurer = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
        val style = TextStyle(color = Color.Green, fontSize = 18.sp)
        fun prepare(density: Density, width: Float = 300f) = state.prepare("a", false, style, density, LayoutDirection.Rtl, width, textMeasurer)
        val initial = prepare(Density(1f))
        assertSame(initial, prepare(Density(1f)))
        prepare(Density(2f)); prepare(Density(1f, 1.4f)); prepare(Density(1f), 200f)
        assertEquals(4, requests.size)
        assertEquals(Color.Green, requests.first().color)
        assertEquals(Color.Transparent, requests.first().backgroundColor)
        assertEquals(LayoutDirection.Rtl, requests.first().layoutDirection)
        val refused = MarkdownMathState(MarkdownMathRenderer { null }, config)
        val text = refused.prepare("unsupported", true, style, Density(1f), LayoutDirection.Ltr, 300f, textMeasurer)
        assertTrue(text.widthPx > 0 && text.heightPx > 0)
        assertNotNull(text.baselinePx)
    }

    private fun renderer(width: Float, color: Color, requests: MutableList<MarkdownMathRequest>) = MarkdownMathRenderer { request ->
        requests += request
        MarkdownMathContent(width, if (request.displayMode) 52f else 32f, 24f) { modifier ->
            Canvas(modifier) { drawRect(color) }
        }
    }
}
