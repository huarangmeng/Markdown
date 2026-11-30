package com.hrm.markdown.renderer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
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
        val formula = "\\frac{a+b}{x^2}"
        val fonts = systemLatexFontFamilies().copy(main = FontFamily.Monospace)
        val initialConfig = LatexConfig(
            fontSize = 24.sp,
            theme = LatexTheme.dark(),
            fontFamilies = fonts,
            accessibilityEnabled = true,
            enableLayoutCache = true,
            onHyperlinkClick = {},
        )
        var updateConfig: (() -> Unit)? = null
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
            val document = remember { MarkdownParser().parse("\$$formula\$\n\n\$\$\n$formula\n\$\$") }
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
            val inline = (layout.blocks[0] as LayoutInlineBlockModel).inlinePayloads.values.single()
            val block = layout.blocks[1] as LayoutWidgetBlockModel
            val padding = with(density) { theme.layout.blockPadding.toPx() }
            assertEquals(dimensions.widthPx, inline.placeholder.widthPx, 0.01f)
            assertEquals(dimensions.heightPx, inline.placeholder.heightPx, 0.01f)
            assertEquals(dimensions.heightPx + 2 * padding, block.measurement.heightPx, 0.01f)
            SideEffect {
                inlineHeight = inline.placeholder.heightPx
                blockHeight = block.measurement.heightPx
                updateConfig = { requestedConfig = requestedConfig.copy(fontSize = 36.sp) }
            }
        }

        waitForIdle()
        val previousInlineHeight = inlineHeight
        val previousBlockHeight = blockHeight
        runOnIdle { assertNotNull(updateConfig).invoke() }
        waitForIdle()
        assertTrue(inlineHeight > previousInlineHeight)
        assertTrue(blockHeight > previousBlockHeight)
    }
}
