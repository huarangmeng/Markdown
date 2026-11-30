package com.hrm.markdown.preview.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hrm.markdown.preview.PreviewGroup
import com.hrm.markdown.preview.PreviewItem
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownMathRenderer
import com.hrm.markdown.renderer.MarkdownMeasuredContent
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar

private const val formulaMarkdown = "行内分式 \$\\frac{1}{2}\$ 与正文对齐。\n\n\$\$\n\\sqrt{x^2+y^2}\n\$\$"

internal val renderPluginPreviewGroup = PreviewGroup(
    id = "render_plugins",
    title = "渲染插件",
    description = "替换公式、代码和图片的渲染",
    items = listOf(
        PreviewItem(
            id = "math_render_plugin",
            title = "宿主公式渲染插件",
            markdown = formulaMarkdown,
            content = {
                val textMeasurer = rememberTextMeasurer()
                val formulaPlugin = remember(textMeasurer) {
                    object : MarkdownDirectivePlugin {
                        override val id = "preview-math"
                        override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
                            // A text renderer makes the replacement visible without requiring a second engine.
                            registrar.replace(MarkdownRenderKeys.Math, MarkdownMathRenderer { request ->
                                val style = request.hostTextStyle.copy(
                                    fontSize = request.fontSize,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF7E57C2),
                                )
                                val measured = textMeasurer.measure(
                                    text = request.expression,
                                    style = style,
                                    softWrap = false,
                                    density = request.density,
                                    layoutDirection = request.layoutDirection,
                                )
                                MarkdownMeasuredContent(
                                    measured.size.width.toFloat(),
                                    measured.size.height.toFloat(),
                                    measured.firstBaseline,
                                ) { modifier ->
                                    BasicText(request.expression, modifier, style = style, softWrap = false)
                                }
                            })
                        }
                    }
                }
                var replacementEnabled by remember { mutableStateOf(true) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PluginPreviewSwitch(
                        label = if (replacementEnabled) "宿主公式渲染器" else "内置 LaTeX",
                        checked = replacementEnabled,
                        onCheckedChange = { replacementEnabled = it },
                    )
                    Markdown(
                        markdown = formulaMarkdown,
                        enableScroll = false,
                        directivePlugins = if (replacementEnabled) listOf(formulaPlugin) else emptyList(),
                    )
                }
            },
        ),
        codePluginPreviewItem,
        imagePluginPreviewItem,
    ),
)
