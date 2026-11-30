package com.hrm.markdown.renderer.internal.core.compile

import com.hrm.markdown.renderer.internal.core.identity.renderIdentityFromValues
import com.hrm.markdown.renderer.internal.core.model.HtmlBlockModel
import com.hrm.markdown.renderer.internal.core.model.HtmlContainerBlockModel
import com.hrm.markdown.renderer.internal.core.model.InternalRenderBlockModel

/**
 * Persistent root slots. Invisible AST blocks retain a slot while [size] and [get] expose only
 * rendered blocks. Splicing never copies a stable prefix or suffix, and old models remain valid.
 */
internal class RenderBlockSlots private constructor(private val root: SlotTree?) :
    AbstractList<InternalRenderBlockModel>() {
    val slotCount: Int get() = root.slotCount
    override val size: Int get() = root.renderCount
    val hasDisclosures: Boolean get() = hasDisclosurePair || (disclosureKinds and COMPLETE_DISCLOSURE) != 0
    private val disclosureKinds: Int get() = root?.disclosureKinds ?: 0
    private val hasDisclosurePair: Boolean get() = (disclosureKinds and DISCLOSURE_PAIR) == DISCLOSURE_PAIR

    override fun get(index: Int): InternalRenderBlockModel {
        checkElementIndex(index)
        var remaining = index
        var current = root!!
        while (current is SlotBranch) {
            val leftCount = current.left.renderCount
            if (remaining < leftCount) current = current.left
            else {
                remaining -= leftCount
                current = current.right
            }
        }
        return (current as SlotLeaf).model!!
    }

    override fun iterator(): Iterator<InternalRenderBlockModel> = object : Iterator<InternalRenderBlockModel> {
        private val pending = ArrayDeque<SlotTree>()
        private var nextModel: InternalRenderBlockModel? = null

        init {
            root?.let { pending.addLast(it) }
            advance()
        }

        private fun advance() {
            nextModel = null
            while (pending.isNotEmpty()) {
                when (val tree = pending.removeLast()) {
                    is SlotBranch -> {
                        if (tree.right.renderCount > 0) pending.addLast(tree.right)
                        if (tree.left.renderCount > 0) pending.addLast(tree.left)
                    }
                    is SlotLeaf -> if (tree.model != null) {
                        nextModel = tree.model
                        return
                    }
                }
            }
        }

        override fun hasNext(): Boolean = nextModel != null
        override fun next(): InternalRenderBlockModel {
            val result = nextModel ?: throw NoSuchElementException()
            advance()
            return result
        }
    }

    fun splice(start: Int, removedCount: Int, inserted: List<InternalRenderBlockModel?>): RenderBlockSlots {
        require(start >= 0 && removedCount >= 0 && start <= slotCount - removedCount)
        val (prefix, rest) = split(root, start)
        val (_, suffix) = split(rest, removedCount)
        return RenderBlockSlots(join(join(prefix, build(inserted, 0, inserted.size)), suffix))
    }

    fun groupDisclosures(): List<InternalRenderBlockModel> {
        if (!hasDisclosurePair) return this
        val grouped = mutableListOf<InternalRenderBlockModel>()
        val pending = ArrayDeque<PendingDisclosure>()
        for (block in this) {
            val raw = block as? HtmlBlockModel
            val opener = raw?.disclosureStart
            when {
                opener != null -> pending.addLast(PendingDisclosure(raw, opener))
                raw?.disclosureEnd == true && pending.isNotEmpty() -> {
                    val disclosure = pending.removeLast().complete()
                    (pending.lastOrNull()?.children ?: grouped).add(disclosure)
                }
                else -> (pending.lastOrNull()?.children ?: grouped).add(block)
            }
        }
        // An incomplete streamed disclosure keeps its opener and all following blocks visible.
        while (pending.isNotEmpty()) {
            val unfinished = pending.removeLast()
            val output = pending.lastOrNull()?.children ?: grouped
            output.add(unfinished.raw)
            output.addAll(unfinished.children)
        }
        return grouped.renderSnapshotList()
    }

    private fun checkElementIndex(index: Int) {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException("index=$index, size=$size")
    }

    companion object {
        fun from(slots: List<InternalRenderBlockModel?>): RenderBlockSlots =
            RenderBlockSlots(build(slots, 0, slots.size))
    }
}

private class PendingDisclosure(val raw: HtmlBlockModel, val opener: HtmlContainerBlockModel) {
    val children = mutableListOf<InternalRenderBlockModel>()

    fun complete(): HtmlContainerBlockModel {
        val revision = children.fold(opener.identity.contentRevision) { current, child ->
            renderIdentityFromValues(current, child.identity.stableId, child.identity.contentRevision)
        }
        return opener.copy(
            identity = opener.identity.copy(contentRevision = revision, layoutRevision = revision),
            children = (opener.children + children).renderSnapshotList(),
        )
    }
}

private const val DISCLOSURE_START = 1
private const val DISCLOSURE_END = 2
private const val DISCLOSURE_PAIR = DISCLOSURE_START + DISCLOSURE_END
private const val COMPLETE_DISCLOSURE = 4

private sealed interface SlotTree {
    val height: Int
    val slotCount: Int
    val renderCount: Int
    val disclosureKinds: Int
}

private class SlotLeaf(val model: InternalRenderBlockModel?) : SlotTree {
    override val height: Int get() = 1
    override val slotCount: Int get() = 1
    override val renderCount: Int get() = if (model == null) 0 else 1
    override val disclosureKinds: Int get() = when (model) {
        is HtmlBlockModel -> when {
            model.disclosureStart != null -> DISCLOSURE_START
            model.disclosureEnd -> DISCLOSURE_END
            else -> 0
        }
        is HtmlContainerBlockModel -> if (model.disclosureOpen != null) COMPLETE_DISCLOSURE else 0
        else -> 0
    }
}

private class SlotBranch(val left: SlotTree, val right: SlotTree) : SlotTree {
    override val height: Int = maxOf(left.height, right.height) + 1
    override val slotCount: Int = left.slotCount + right.slotCount
    override val renderCount: Int = left.renderCount + right.renderCount
    override val disclosureKinds: Int = left.disclosureKinds or right.disclosureKinds
}

private val SlotTree?.slotCount: Int get() = this?.slotCount ?: 0
private val SlotTree?.renderCount: Int get() = this?.renderCount ?: 0

private fun build(slots: List<InternalRenderBlockModel?>, start: Int, end: Int): SlotTree? {
    if (start == end) return null
    if (end - start == 1) return SlotLeaf(slots[start])
    val middle = (start + end) ushr 1
    return SlotBranch(build(slots, start, middle)!!, build(slots, middle, end)!!)
}

private fun join(left: SlotTree?, right: SlotTree?): SlotTree? {
    if (left == null) return right
    if (right == null) return left
    return when {
        left.height > right.height + 1 -> {
            left as SlotBranch
            balance(left.left, join(left.right, right)!!)
        }
        right.height > left.height + 1 -> {
            right as SlotBranch
            balance(join(left, right.left)!!, right.right)
        }
        else -> SlotBranch(left, right)
    }
}

private fun balance(left: SlotTree, right: SlotTree): SlotTree = when {
    left.height > right.height + 1 -> {
        left as SlotBranch
        if (left.left.height >= left.right.height) {
            SlotBranch(left.left, SlotBranch(left.right, right))
        } else {
            val pivot = left.right as SlotBranch
            SlotBranch(SlotBranch(left.left, pivot.left), SlotBranch(pivot.right, right))
        }
    }
    right.height > left.height + 1 -> {
        right as SlotBranch
        if (right.right.height >= right.left.height) {
            SlotBranch(SlotBranch(left, right.left), right.right)
        } else {
            val pivot = right.left as SlotBranch
            SlotBranch(SlotBranch(left, pivot.left), SlotBranch(pivot.right, right.right))
        }
    }
    else -> SlotBranch(left, right)
}

private fun split(tree: SlotTree?, index: Int): Pair<SlotTree?, SlotTree?> {
    if (tree == null || index == 0) return null to tree
    if (index == tree.slotCount) return tree to null
    tree as SlotBranch
    return if (index < tree.left.slotCount) {
        val (prefix, rest) = split(tree.left, index)
        prefix to join(rest, tree.right)
    } else {
        val (prefix, rest) = split(tree.right, index - tree.left.slotCount)
        join(tree.left, prefix) to rest
    }
}
