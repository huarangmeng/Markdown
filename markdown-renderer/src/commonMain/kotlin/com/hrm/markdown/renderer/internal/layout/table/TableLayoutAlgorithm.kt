package com.hrm.markdown.renderer.internal.layout.table

import kotlin.math.floor
import kotlin.math.roundToInt

internal class TableColumnWidthConstraints(columnCount: Int, initialWidth: Float = 0f) {
    private val minWidths = MutableList(columnCount) { initialWidth }
    private val maxWidths = MutableList(columnCount) { initialWidth }
    private val spanningCells = mutableListOf<SpanningCell>()

    fun include(column: Int, columnSpan: Int, minWidth: Float, maxWidth: Float) {
        if (columnSpan == 1) {
            minWidths[column] = maxOf(minWidths[column], minWidth)
            maxWidths[column] = maxOf(maxWidths[column], maxWidth)
        } else {
            spanningCells += SpanningCell(column, columnSpan, minWidth, maxWidth)
        }
    }

    fun resolve(availableWidth: Float?): List<Float> {
        // Establish single-column widths first, then distribute any remaining spanning requirements.
        for (cell in spanningCells.sortedBy { it.span }) {
            minWidths.expandColumns(cell.column, cell.span, cell.minWidth)
            for (column in cell.column until cell.column + cell.span) {
                maxWidths[column] = maxOf(maxWidths[column], minWidths[column])
            }
            maxWidths.expandColumns(cell.column, cell.span, cell.maxWidth)
        }
        return computeAutoTableColumnWidths(minWidths, maxWidths, availableWidth)
    }

    private data class SpanningCell(val column: Int, val span: Int, val minWidth: Float, val maxWidth: Float)
}

internal fun List<Float>.tableCellWidth(column: Int, span: Int): Float {
    if (span == 1) return this[column]
    var width = 0f
    for (index in column until column + span) width += this[index]
    return width
}

private fun MutableList<Float>.expandColumns(column: Int, span: Int, targetWidth: Float) {
    val deficit = targetWidth - tableCellWidth(column, span)
    if (deficit <= 0f) return
    val extra = deficit / span
    for (index in column until column + span) this[index] += extra
}

internal fun computeAutoTableColumnWidths(
    minContentWidths: List<Float>,
    maxContentWidths: List<Float>,
    availableWidth: Float?,
): List<Float> {
    val columnCount = maxOf(minContentWidths.size, maxContentWidths.size)
    if (columnCount == 0) return emptyList()

    val minWidths = List(columnCount) { index ->
        minContentWidths.getOrElse(index) { 0f }.coerceAtLeast(0f)
    }
    val maxWidths = List(columnCount) { index ->
        maxContentWidths.getOrElse(index) { minWidths[index] }
            .coerceAtLeast(minWidths[index])
    }
    val minTotal = minWidths.sum()
    val maxTotal = maxWidths.sum()
    val finiteAvailable = availableWidth?.takeIf { it.isFinite() && it > 0f }

    val targetWidth = when {
        finiteAvailable == null -> maxTotal
        finiteAvailable >= maxTotal -> finiteAvailable
        finiteAvailable >= minTotal -> finiteAvailable
        else -> minTotal
    }

    return when {
        targetWidth >= maxTotal -> {
            val extra = targetWidth - maxTotal
            if (extra <= 0f) {
                maxWidths
            } else {
                val extraPerColumn = extra / columnCount.toFloat()
                maxWidths.map { it + extraPerColumn }
            }
        }

        targetWidth <= minTotal -> minWidths

        else -> {
            val shrinkBudget = maxTotal - targetWidth
            val flexWidths = maxWidths.mapIndexed { index, width ->
                (width - minWidths[index]).coerceAtLeast(0f)
            }
            val totalFlex = flexWidths.sum()
            if (totalFlex <= 0f) {
                maxWidths
            } else {
                maxWidths.mapIndexed { index, width ->
                    width - shrinkBudget * (flexWidths[index] / totalFlex)
                }
            }
        }
    }
}

internal fun computeTableRowHeights(
    cellHeights: IntArray,
    columnCount: Int,
): IntArray {
    if (columnCount <= 0 || cellHeights.isEmpty()) return IntArray(0)

    val rowCount = (cellHeights.size + columnCount - 1) / columnCount
    return IntArray(rowCount) { rowIndex ->
        val fromIndex = rowIndex * columnCount
        val toIndex = minOf(fromIndex + columnCount, cellHeights.size)
        var rowHeight = 0
        for (index in fromIndex until toIndex) {
            rowHeight = maxOf(rowHeight, cellHeights[index])
        }
        rowHeight
    }
}

internal fun computeTableRowHeights(
    cellHeights: IntArray,
    cellRows: IntArray,
    rowCount: Int,
): IntArray {
    val heights = IntArray(rowCount)
    for (index in cellHeights.indices) {
        val row = cellRows[index]
        heights[row] = maxOf(heights[row], cellHeights[index])
    }
    return heights
}

/** Rounds precomputed layout dimensions while preserving their rounded total. */
internal fun roundTableDimensionsPx(dimensions: List<Float>): IntArray {
    if (dimensions.isEmpty()) return IntArray(0)
    val normalized = dimensions.map { dimension ->
        dimension.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    }
    val result = IntArray(normalized.size) { index -> floor(normalized[index]).toInt() }
    val target = normalized.sum().roundToInt().coerceAtLeast(0)
    val remainder = target - result.sum()
    if (remainder > 0) {
        val largestFractions = normalized.indices.sortedWith(
            compareByDescending<Int> { index -> normalized[index] - result[index] }
                .thenBy { it }
        )
        repeat(remainder) { offset ->
            result[largestFractions[offset % largestFractions.size]] += 1
        }
    }
    return result
}
