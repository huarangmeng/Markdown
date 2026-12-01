package com.hrm.markdown.renderer.internal.compose

import androidx.compose.runtime.compositionLocalOf
import com.hrm.markdown.renderer.internal.core.model.HtmlContainerBlockModel
import com.hrm.markdown.renderer.internal.core.model.InternalRenderBlockModel
import com.hrm.markdown.renderer.internal.core.model.InternalRenderDocumentModel

internal val LocalDisclosureToggle = compositionLocalOf<((Long, Boolean) -> Unit)?> { null }

internal fun InternalRenderDocumentModel.withVisibleDisclosures(
    expansion: Map<Long, Boolean>,
): InternalRenderDocumentModel {
    if (!hasDisclosures) return this
    val visible = blocks.map { it.visibleInDisclosures(expansion) }
    return if (visible == blocks) this else copy(blocks = visible)
}

private fun InternalRenderBlockModel.visibleInDisclosures(expansion: Map<Long, Boolean>): InternalRenderBlockModel {
    if (this !is HtmlContainerBlockModel || disclosureOpen == null) return this
    val open = expansion[identity.stableId] ?: disclosureOpen
    val visible = if (open) children.map { it.visibleInDisclosures(expansion) } else children.take(1)
    return if (open == disclosureOpen && visible == children) this else copy(children = visible, disclosureOpen = open)
}
