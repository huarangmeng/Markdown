package com.hrm.markdown.renderer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.measure.rememberLatexMeasurer
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import com.hrm.latex.renderer.model.systemLatexFontFamilies
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.internal.MarkdownEngineHost
import com.hrm.markdown.renderer.internal.RendererFacadeState
import com.hrm.markdown.renderer.internal.layout.model.LayoutInlineBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutWidgetRun
import com.hrm.markdown.renderer.internal.selection.buildSelectionIndex
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarkdownLatexConfigTest {
    @Test
    fun should_preserve_explicit_fonts_and_allow_measurement_overrides() = runComposeUiTest {
        val fonts = systemLatexFontFamilies().copy(main = FontFamily.Serif)
        val overrideFonts = fonts.copy(main = FontFamily.Monospace)
        val config = LatexConfig(fontFamilies = fonts)
        val overrideConfig = config.copy(fontFamilies = overrideFonts)
        setContent {
            val measurer = rememberLatexMeasurer(config)
            val overrideMeasurer = rememberLatexMeasurer(overrideConfig)
            val formula = "\\text{WWWWiiii}"
            val size = assertNotNull(measurer.measure(formula))
            val overrideSize = assertNotNull(overrideMeasurer.measure(formula))
            assertEquals(overrideSize, measurer.measure(formula, overrideConfig))
            assertNotEquals(size.widthPx, overrideSize.widthPx)
        }
        waitForIdle()
    }

    @Test
    fun should_align_default_inline_formulas_to_their_measured_baseline() = runComposeUiTest {
        setContent {
            for (fontScale in listOf(1f, 1.5f)) {
                CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) {
                    val config = LatexConfig(fontSize = 18.sp, fontFamilies = systemLatexFontFamilies())
                    val math = rememberMarkdownWidgetRenderers(config)
                    val measurer = rememberLatexMeasurer(config)
                    val density = LocalDensity.current
                    val textMeasurer = rememberTextMeasurer()
                    val theme = ResolvedMarkdownStyle()
                    val facade = RendererFacadeState(theme, MarkdownRenderOptions(latexConfig = config), MarkdownDirectiveRegistry.Empty, false)
                    val host = remember { MarkdownEngineHost() }
                    val diagrams = remember { DiagramHostRegistry() }
                    val cases = listOf(
                        "Ag \$a\$ pq" to listOf("a"),
                        "Ag \$\\frac{1}{x_i}\$ pq" to listOf("\\frac{1}{x_i}"),
                        "Ag \$\\text{Ag中g}\$ pq" to listOf("\\text{Ag中g}"),
                        "前**Ag** \$x_1\$ 后 \$y^2\$ 尾" to listOf("x_1", "y^2"),
                    )
                    for ((source, expressions) in cases) {
                        val compiled = host.compile(MarkdownParser().parse(source), facade)
                        val selectionText = buildSelectionIndex(compiled.blocks).entries.single().text
                        assertEquals(source.replace("**", "").replace("$", ""), selectionText)
                        for (width in listOf(160f, 640f)) {
                            val layout = host.layoutSession(
                                compiled, facade, width, density = density, textMeasurer = textMeasurer,
                                widgetRenderers = math, diagramHostRegistry = diagrams, layoutDirection = LayoutDirection.Ltr,
                            )
                            val block = layout.blockAt(0) as LayoutInlineBlockModel
                            if (width == 160f && expressions.size > 1) {
                                assertTrue(block.lines.size > 1, "Expected the mixed paragraph to wrap at font scale $fontScale")
                            }
                            var index = 0
                            for (line in block.lines) {
                                for (run in line.runs.filterIsInstance<LayoutWidgetRun>()) {
                                    val expression = expressions[index++]
                                    val measured = assertNotNull(measurer.measure(expression))
                                    val payload = block.inlinePayloads.values.single { it.alternateText == expression }
                                    assertEquals(measured.baselinePx, assertNotNull(payload.placeholder.baselinePx), 0.01f)
                                    assertEquals(line.baseline, run.frame.top + measured.baselinePx, 0.01f)
                                    assertTrue(run.frame.top >= line.frame.top - 0.01f)
                                    assertTrue(run.frame.top + run.frame.height <= line.frame.top + line.frame.height + 0.01f)
                                    assertEquals(expression, run.alternateText)
                                    assertEquals(
                                        run.alternateText,
                                        selectionText.substring(assertNotNull(run.sourceStart), assertNotNull(run.sourceEnd)),
                                    )
                                }
                            }
                            assertEquals(expressions.size, index)
                        }
                    }
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun should_share_state_within_document_and_isolate_other_markdown_instances() = runComposeUiTest {
        val firstConfig = MarkdownRenderOptions(
            latexConfig = LatexConfig(fontFamilies = systemLatexFontFamilies()),
        )
        val secondConfig = MarkdownRenderOptions(
            latexConfig = LatexConfig(fontSize = 32.sp, fontFamilies = systemLatexFontFamilies()),
        )
        val document = MarkdownParser().parse("行内 \$x^2\$\n\n\$\$\nx^2\n\$\$")
        var headerState: MarkdownWidgetRenderers? = null
        var footerState: MarkdownWidgetRenderers? = null
        var otherState: MarkdownWidgetRenderers? = null
        var recompose: (() -> Unit)? = null

        setContent {
            var tick by remember { mutableStateOf(0) }
            Column {
                Markdown(
                    document = document,
                    latexConfig = firstConfig.latexConfig,
                    softBreakPolicy = firstConfig.softBreakPolicy,
                    enableHeadingNumbering = firstConfig.enableHeadingNumbering,
                    enableScroll = false,
                    enableSelection = false,
                    components = MarkdownComponents(header = {
                        val state = LocalMarkdownWidgetRenderers.current
                        // 运行时字体解析不应改写对下游公开的原始配置。
                        assertSame(firstConfig.latexConfig, LocalMarkdownRenderOptions.current.latexConfig)
                        SideEffect { headerState = state }
                    }, footer = {
                        val state = LocalMarkdownWidgetRenderers.current
                        SideEffect { footerState = state }
                        BasicText(tick.toString())
                    }),
                )
                Markdown(
                    document = document,
                    latexConfig = secondConfig.latexConfig,
                    softBreakPolicy = secondConfig.softBreakPolicy,
                    enableHeadingNumbering = secondConfig.enableHeadingNumbering,
                    enableScroll = false,
                    enableSelection = false,
                    components = MarkdownComponents(header = {
                        val state = LocalMarkdownWidgetRenderers.current
                        SideEffect { otherState = state }
                    }),
                )
            }
            recompose = { tick++ }
        }

        waitForIdle()
        val initial = assertNotNull(headerState)
        assertSame(initial, footerState)
        assertNotSame(initial, assertNotNull(otherState))
        runOnIdle { assertNotNull(recompose).invoke() }
        waitForIdle()
        assertSame(initial, headerState)
        assertSame(initial, footerState)
    }

    @Test
    fun should_load_katex_fonts_automatically_when_no_fonts_are_configured() = runComposeUiTest {
        var defaultWidth = 0f
        var systemWidth = 0f
        setContent {
            val config = LatexConfig()
            val measurer = rememberLatexMeasurer(config)
            val formula = "\\text{WWWWiiii}"
            val dimensions = assertNotNull(measurer.measure(formula))
            val systemDimensions = assertNotNull(
                measurer.measure(formula, config.copy(fontFamilies = systemLatexFontFamilies())),
            )
            SideEffect {
                defaultWidth = dimensions.widthPx
                systemWidth = systemDimensions.widthPx
            }
        }
        // 字体资源由 LaTeX 异步加载；成功后默认测量器应自动刷新，采用 KaTeX 度量。
        waitUntil(timeoutMillis = 10_000) {
            defaultWidth > 0f && systemWidth > 0f && defaultWidth != systemWidth
        }
    }

    @Test
    fun should_apply_full_config_to_inline_and_block_layout_after_config_changes() = runComposeUiTest {
        val formula = "\\text{WWWWiiii} + \\frac{a+b}{x^2}"
        val fonts = systemLatexFontFamilies().copy(main = FontFamily.Monospace)
        val initialConfig = LatexConfig(
            fontSize = 24.sp,
            theme = LatexTheme.dark(),
            fontFamilies = fonts,
            accessibilityEnabled = true,
            enableLayoutCache = true,
            onHyperlinkClick = {},
        )
        var updateConfig: ((LatexConfig) -> Unit)? = null
        var inlineWidth = 0f
        var inlineHeight = 0f
        var blockHeight = 0f

        setContent {
            var requestedConfig by remember { mutableStateOf(initialConfig) }
            val widgetRenderers = rememberMarkdownWidgetRenderers(requestedConfig)
            val config = MarkdownRenderOptions(latexConfig = requestedConfig)
            val theme = ResolvedMarkdownStyle()
            val density = LocalDensity.current
            val measurer = rememberLatexMeasurer(requestedConfig)
            val textMeasurer = rememberTextMeasurer()
            val host = remember { MarkdownEngineHost() }
            val document = remember { MarkdownParser().parse("Ag \$$formula\$ pq\n\n\$\$\n$formula\n\$\$") }
            val facade = RendererFacadeState(
                theme, config, MarkdownDirectiveRegistry.Empty, false,
            )
            val layout = host.layout(
                renderDocument = host.compile(document, facade),
                facadeState = facade,
                viewportWidth = 400f,
                density = density,
                textMeasurer = textMeasurer,
                widgetRenderers = widgetRenderers,
                diagramHostRegistry = remember { DiagramHostRegistry() },
            )
            val dimensions = assertNotNull(measurer.measure(formula, requestedConfig))
            val inline = layout.blocks[0] as LayoutInlineBlockModel
            val placeholder = inline.inlinePayloads.values.single().placeholder
            val line = inline.lines.single { it.runs.any { run -> run is LayoutWidgetRun } }
            val widget = line.runs.filterIsInstance<LayoutWidgetRun>().single()
            val block = layout.blocks[1] as LayoutWidgetBlockModel
            val padding = with(density) { theme.layout.blockPadding.toPx() }
            assertEquals(dimensions.widthPx, placeholder.widthPx, 0.01f)
            assertEquals(dimensions.heightPx, placeholder.heightPx, 0.01f)
            assertEquals(dimensions.baselinePx, assertNotNull(placeholder.baselinePx), 0.01f)
            assertEquals(line.baseline, widget.frame.top + dimensions.baselinePx, 0.01f)
            assertEquals(dimensions.widthPx, assertNotNull(block.measurement.prepared).widthPx, 0.01f)
            assertEquals(dimensions.heightPx + 2 * padding, block.measurement.heightPx, 0.01f)
            SideEffect {
                inlineWidth = placeholder.widthPx
                inlineHeight = placeholder.heightPx
                blockHeight = block.measurement.heightPx
                updateConfig = { requestedConfig = it }
            }
        }

        waitForIdle()
        val previousInlineHeight = inlineHeight
        val previousBlockHeight = blockHeight
        val largerConfig = initialConfig.copy(fontSize = 36.sp)
        runOnIdle { assertNotNull(updateConfig).invoke(largerConfig) }
        waitForIdle()
        assertTrue(inlineHeight > previousInlineHeight)
        assertTrue(blockHeight > previousBlockHeight)

        val previousInlineWidth = inlineWidth
        val serifConfig = largerConfig.copy(fontFamilies = fonts.copy(main = FontFamily.Serif))
        runOnIdle { assertNotNull(updateConfig).invoke(serifConfig) }
        waitForIdle()
        assertNotEquals(previousInlineWidth, inlineWidth)
    }
}
