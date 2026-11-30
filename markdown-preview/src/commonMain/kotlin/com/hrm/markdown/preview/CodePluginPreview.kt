package com.hrm.markdown.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownCodeBlockRenderer
import com.hrm.markdown.renderer.MarkdownInlineCodeRenderer
import com.hrm.markdown.renderer.MarkdownMeasuredContent
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar

private val codePluginMarkdown = """
    调用 `greet(name)` 输出问候语。

    ~~~kotlin {title="Greeting.kt" linenos=true startline=10 hl_lines="2"}
    fun greet(name: String) {
        println("Hello, " + name)
    }
    greet("This long line can be scrolled independently of the Markdown document".trim())
    ~~~
""".trimIndent()

internal val codePluginPreviewItem = PreviewItem(
    id = "code_render_plugin",
    title = "代码渲染替换",
    markdown = codePluginMarkdown,
    content = {
        val textMeasurer = rememberTextMeasurer()
        val plugin = remember(textMeasurer) { PreviewCodePlugin(textMeasurer) }
        var replacementEnabled by remember { mutableStateOf(true) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(if (replacementEnabled) "宿主代码渲染器" else "内置 CodeHigh")
                Switch(checked = replacementEnabled, onCheckedChange = { replacementEnabled = it })
            }
            Markdown(
                markdown = codePluginMarkdown,
                enableScroll = false,
                directivePlugins = if (replacementEnabled) listOf(plugin) else emptyList(),
            )
        }
    },
)

private class PreviewCodePlugin(private val textMeasurer: TextMeasurer) : MarkdownDirectivePlugin {
    override val id = "preview-code"

    override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
        registrar.replace(MarkdownRenderKeys.CodeBlock, MarkdownCodeBlockRenderer { request ->
            val text = buildAnnotatedString {
                request.title?.let {
                    append(it)
                    append('\n')
                }
                request.code.trimEnd('\n').lines().forEachIndexed { index, line ->
                    if (index > 0) append('\n')
                    val background = if (index + 1 in request.highlightedLines) {
                        Color(0x557E57C2)
                    } else Color.Unspecified
                    withStyle(SpanStyle(background = background)) {
                        if (request.showLineNumbers) {
                            append((request.startLine + index).toString())
                            append("  ")
                        }
                        append(line)
                    }
                }
            }
            prepare(text, request.textStyle, request.density, request.layoutDirection, request.backgroundColor, 8.dp)
        })
        registrar.replace(MarkdownRenderKeys.InlineCode, MarkdownInlineCodeRenderer { request ->
            prepare(
                AnnotatedString(request.code),
                request.textStyle,
                request.density,
                request.layoutDirection,
                Color(0x557E57C2),
                4.dp,
            )
        })
    }

    private fun prepare(
        text: AnnotatedString,
        style: TextStyle,
        density: Density,
        direction: LayoutDirection,
        background: Color,
        padding: Dp,
    ): MarkdownMeasuredContent {
        val measured = textMeasurer.measure(
            text,
            style = style,
            softWrap = false,
            density = density,
            layoutDirection = direction,
        )
        val paddingPx = with(density) { padding.roundToPx() }
        return MarkdownMeasuredContent(
            widthPx = (measured.size.width + paddingPx * 2).toFloat(),
            heightPx = (measured.size.height + paddingPx * 2).toFloat(),
            baselinePx = measured.firstBaseline + paddingPx,
        ) { modifier ->
            BasicText(text, modifier.background(background).padding(padding), style = style, softWrap = false)
        }
    }
}
