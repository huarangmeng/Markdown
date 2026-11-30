package com.hrm.markdown.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.hrm.markdown.renderer.internal.core.model.FigureBlockModel

/**
 * 图片渲染所需的数据模型。
 *
 * @param url 图片 URL
 * @param altText 替代文本（无障碍）
 * @param title 图片标题（tooltip）
 * @param width 指定宽度（像素），null 表示自适应
 * @param height 指定高度（像素），null 表示自适应
 * @param attributes 额外属性（class, id, loading, align 等）
 */
@Immutable
data class MarkdownImageData(
    val url: String,
    val altText: String,
    val title: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val attributes: Map<String, String> = emptyMap(),
) {
    /** 获取对齐方式 */
    val align: String?
        get() = attributes["align"]

    /** 获取 loading 模式（lazy/eager） */
    val loading: String?
        get() = attributes["loading"]

    /** 获取 CSS class 列表 */
    val cssClasses: List<String>
        get() = attributes["class"]?.split(" ")?.filter { it.isNotEmpty() } ?: emptyList()

    /** 获取 CSS ID */
    val cssId: String?
        get() = attributes["id"]
}

internal fun FigureBlockModel.toImageData() = MarkdownImageData(
    url = imageUrl,
    altText = imageAltText,
    title = imageTitle,
    width = imageWidth,
    height = imageHeight,
    attributes = attributes,
)

/**
 * The Compose callback that loads and paints a Markdown image. Register it with
 * [MarkdownRenderKeys.Image]. Apply the supplied [Modifier] to the rendered content.
 * Markdown lays out the image slot and dispatches [MarkdownInteractions.onImageClick].
 */
typealias MarkdownImageRenderer = @Composable (data: MarkdownImageData, modifier: Modifier) -> Unit

/** A replacement chosen for the current document. Null selects the built-in Coil renderer. */
internal val LocalImageRenderer = compositionLocalOf<MarkdownImageRenderer?> { null }

/** Loads the image with Coil3 and supplies a description for accessibility. */
@Composable
internal fun DefaultMarkdownImage(
    data: MarkdownImageData,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .applyImageSize(data.width, data.height)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = data.url,
            contentDescription = data.altText.ifEmpty { data.title },
            modifier = Modifier
                .applyImageSize(data.width, data.height),
            contentScale = if (data.width != null || data.height != null) {
                ContentScale.Fit
            } else {
                ContentScale.FillWidth
            },
            onState = { /* 可用于调试日志 */ },
            transform = { state ->
                when (state) {
                    is AsyncImagePainter.State.Loading -> state
                    is AsyncImagePainter.State.Error -> state
                    is AsyncImagePainter.State.Success -> state
                    is AsyncImagePainter.State.Empty -> state
                }
            },
        )
    }
}

/**
 * 根据图片数据的宽高约束应用 Modifier。
 */
internal fun Modifier.applyImageSize(width: Int?, height: Int?): Modifier {
    var mod = this
    if (width != null && height != null) {
        mod = mod.size(width.dp, height.dp)
    } else if (width != null) {
        mod = mod.widthIn(max = width.dp)
    } else if (height != null) {
        mod = mod.heightIn(max = height.dp)
    } else {
        mod = mod.fillMaxWidth()
    }
    return mod
}
