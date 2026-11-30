package com.hrm.markdown.preview.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.hrm.markdown.preview.PreviewGroup
import com.hrm.markdown.preview.PreviewItem
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownHtml
import com.hrm.markdown.runtime.DirectiveBlockSnapshot
import com.hrm.markdown.runtime.DirectiveInlineSnapshot
import com.hrm.markdown.runtime.HtmlDirectiveFallback
import com.hrm.markdown.runtime.HtmlInlineDirectiveFallback
import com.hrm.markdown.runtime.MarkdownBlockDirectiveRenderer
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownInlineDirectiveRenderer
import com.hrm.markdown.runtime.MarkdownInputTransformer
import com.hrm.markdown.runtime.MarkdownTransformResult

private const val videoMarkdown = "!VIDEO[Compose & Markdown](https://example.com/demo.mp4){poster=https://example.com/demo.jpg}"
private const val badgeMarkdown = "构建状态 {% layout-badge text=通过 %}，可以继续发布。"
private const val exportMarkdown = "$videoMarkdown\n\n$badgeMarkdown"

internal val directivePluginPreviewGroup = PreviewGroup(
    id = "directive_plugins",
    title = "指令插件",
    description = "输入转换、块级和行内渲染、HTML 回退",
    items = listOf(
        PreviewItem(
            id = "plugin_video_basic",
            title = "Video 输入转换与块级渲染",
            markdown = videoMarkdown,
            content = { Markdown(videoMarkdown, enableScroll = false, directivePlugins = listOf(VideoDirectivePlugin)) },
        ),
        PreviewItem(
            id = "plugin_inline_badge",
            title = "行内状态标签",
            markdown = badgeMarkdown,
            content = { Markdown(badgeMarkdown, enableScroll = false, directivePlugins = listOf(BadgeDirectivePlugin)) },
        ),
        PreviewItem(
            id = "plugin_directive_html",
            title = "块级与行内指令的 HTML 导出",
            markdown = exportMarkdown,
            content = {
                val html = remember { renderDirectivePluginHtml() }
                SelectionContainer {
                    Text(html, fontFamily = FontFamily.Monospace)
                }
            },
        ),
    ),
)

internal fun renderDirectivePluginHtml(): String =
    MarkdownHtml.render(exportMarkdown, directivePlugins = listOf(VideoDirectivePlugin, BadgeDirectivePlugin))

private object VideoDirectivePlugin : MarkdownDirectivePlugin {
    override val id = "video"
    override val inputTransformers = listOf(VideoSyntaxTransformer)
    override val blockDirectiveRenderers: Map<String, MarkdownBlockDirectiveRenderer> = mapOf(
        "video" to { scope ->
            VideoCard(
                title = scope.directive.args["title"] ?: "Untitled",
                url = scope.directive.args["url"].orEmpty(),
                poster = scope.directive.args["poster"],
            )
        },
    )

    override val htmlDirectiveFallbacks: Map<String, HtmlDirectiveFallback> = mapOf(
        "video" to object : HtmlDirectiveFallback {
            override fun render(snapshot: DirectiveBlockSnapshot): String {
                val title = (snapshot.args["title"] ?: "Untitled").escapeHtmlText()
                val url = snapshot.args["url"].orEmpty().escapeHtmlText()
                return """<figure class="video"><figcaption>$title</figcaption><p>$url</p></figure>"""
            }
        },
    )
}

internal object BadgeDirectivePlugin : MarkdownDirectivePlugin {
    override val id = "layout-badge"
    override val inlineDirectiveRenderers: Map<String, MarkdownInlineDirectiveRenderer> = mapOf(
        "layout-badge" to { scope -> BasicText(scope.directive.args["text"] ?: "组件") },
    )

    override val htmlInlineDirectiveFallbacks: Map<String, HtmlInlineDirectiveFallback> = mapOf(
        "layout-badge" to object : HtmlInlineDirectiveFallback {
            override fun render(snapshot: DirectiveInlineSnapshot): String {
                val text = (snapshot.args["text"] ?: "组件").escapeHtmlText()
                return """<strong class="layout-badge">$text</strong>"""
            }
        },
    )
}

private object VideoSyntaxTransformer : MarkdownInputTransformer {
    override val id = "video-syntax"

    private val videoSyntax = Regex("""!VIDEO\[(.*?)\]\((.*?)\)\{poster=(.*?)\}""")

    override fun transform(input: String): MarkdownTransformResult =
        MarkdownTransformResult(videoSyntax.replace(input) { match ->
            val (title, url, poster) = match.destructured
            """{% video title="$title" url="$url" poster="$poster" %}""" + "\n{% endvideo %}"
        })
}

private fun String.escapeHtmlText(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

@Composable
private fun VideoCard(title: String, url: String, poster: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF101418), RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Text(title, color = Color(0xFF88C0FF))
        Text(url, color = Color(0xFFE6E6E6))
        if (poster != null) {
            Text(poster, color = Color(0xFFE6E6E6))
        }
    }
}
