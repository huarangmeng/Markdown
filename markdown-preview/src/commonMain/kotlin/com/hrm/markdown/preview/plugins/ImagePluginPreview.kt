package com.hrm.markdown.preview.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.hrm.markdown.preview.PreviewItem
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownImageRenderer
import com.hrm.markdown.renderer.MarkdownInteractions
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar

private const val previewImageUrl = "https://images.unsplash.com/photo-1472214103451-9374bd1c798e?w=400&h=250&fit=crop"

private val imagePluginMarkdown = """
    行内 ![Markdown 图片]($previewImageUrl =104x44) 和 <img src="$previewImageUrl" alt="HTML 图片" width="96" height="44"> 都可点击。

    ![独立图片图注]($previewImageUrl =180x84)
""".trimIndent()

private val imagePlugin = previewImagePlugin { data, modifier ->
    Box(
        modifier = modifier
            .size((data.width ?: 104).dp, (data.height ?: 44).dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(data.altText, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

internal val imagePluginPreviewItem = PreviewItem(
    id = "image_render_plugin",
    title = "图片渲染替换",
    markdown = imagePluginMarkdown,
    content = {
        var replacementEnabled by remember { mutableStateOf(true) }
        var clickedImage by remember { mutableStateOf<String?>(null) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PluginPreviewSwitch(
                label = if (replacementEnabled) "宿主图片渲染器" else "内置 Coil",
                checked = replacementEnabled,
                onCheckedChange = { replacementEnabled = it },
            )
            Markdown(
                markdown = imagePluginMarkdown,
                enableScroll = false,
                directivePlugins = if (replacementEnabled) listOf(imagePlugin) else emptyList(),
                interactions = MarkdownInteractions(onImageClick = { clickedImage = it.image.altText }),
            )
            clickedImage?.let { Text("已点击 $it") }
        }
    },
)

internal fun previewImagePlugin(renderer: MarkdownImageRenderer): MarkdownDirectivePlugin = object : MarkdownDirectivePlugin {
    override val id = "preview-image"
    override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
        registrar.replace(MarkdownRenderKeys.Image, renderer)
    }
}
