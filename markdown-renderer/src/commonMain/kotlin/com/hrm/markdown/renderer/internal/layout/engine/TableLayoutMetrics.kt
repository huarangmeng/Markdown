package com.hrm.markdown.renderer.internal.layout.engine

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.hrm.markdown.parser.ast.Table
import com.hrm.markdown.renderer.internal.core.model.TableBlockModel
import com.hrm.markdown.renderer.internal.core.model.TableCellBlockModel
import com.hrm.markdown.renderer.internal.layout.inline.computeMaxIntrinsicWidthPx
import com.hrm.markdown.renderer.internal.layout.inline.computeMinIntrinsicWidthPx
import com.hrm.markdown.renderer.internal.layout.table.TableColumnWidthConstraints
import com.hrm.markdown.renderer.internal.layout.table.computeAutoTableColumnWidths
import com.hrm.markdown.renderer.internal.layout.table.tableTextAlign

internal fun tableColumnCount(block: TableBlockModel): Int =
    block.columnAlignments.size.coerceAtLeast(block.rows.maxOfOrNull { it.cells.size } ?: 1)
        .coerceAtLeast(1)

internal fun LayoutEnvironment.tableCellTextStyle(
    alignment: Table.Alignment,
    isHeader: Boolean,
): TextStyle {
    val textAlign = tableTextAlign(alignment)
    return if (isHeader) {
        markdownTheme.bodyStyle.copy(fontWeight = FontWeight.Bold, textAlign = textAlign)
    } else {
        markdownTheme.bodyStyle.copy(textAlign = textAlign)
    }
}

internal fun LayoutEnvironment.computeTableColumnWidths(
    block: TableBlockModel,
    availableWidthPx: Float?,
): List<Float> {
    val columnCount = tableColumnCount(block)
    val cellPadding = with(density) { markdownTheme.layout.tableCellPadding.toPx() }
    val horizontalPadding = cellPadding * 2f
    if (block.hasColumnSpans) {
        return computeSpanningColumnWidths(block, columnCount, horizontalPadding, availableWidthPx)
    }

    val minWidths = MutableList(columnCount) { horizontalPadding }
    val maxWidths = MutableList(columnCount) { horizontalPadding }
    for (row in block.rows) {
        row.cells.forEachIndexed { column, cell ->
            val alignment = block.columnAlignments.getOrElse(column) { Table.Alignment.NONE }
            withIntrinsicCellWidths(cell, alignment, horizontalPadding) { minWidth, maxWidth ->
                minWidths[column] = maxOf(minWidths[column], minWidth)
                maxWidths[column] = maxOf(maxWidths[column], maxWidth)
            }
        }
    }

    return computeAutoTableColumnWidths(minWidths, maxWidths, availableWidthPx)
}

private fun LayoutEnvironment.computeSpanningColumnWidths(
    block: TableBlockModel,
    columnCount: Int,
    horizontalPadding: Float,
    availableWidthPx: Float?,
): List<Float> {
    val widths = TableColumnWidthConstraints(columnCount, horizontalPadding)
    for (row in block.rows) {
        var column = 0
        for (cell in row.cells) {
            val alignment = block.columnAlignments.getOrElse(column) { Table.Alignment.NONE }
            withIntrinsicCellWidths(cell, alignment, horizontalPadding) { minWidth, maxWidth ->
                widths.include(column, cell.columnSpan, minWidth, maxWidth)
            }
            column += cell.columnSpan
        }
    }
    return widths.resolve(availableWidthPx)
}

private inline fun LayoutEnvironment.withIntrinsicCellWidths(
    cell: TableCellBlockModel,
    alignment: Table.Alignment,
    horizontalPadding: Float,
    include: (minWidth: Float, maxWidth: Float) -> Unit,
) {
    val style = tableCellTextStyle(alignment, cell.isHeader)
    val flowInput = inlineLayoutRuntime.renderResult(
        model = cell.inline,
        style = style,
        epoch = inlineLayoutEpoch,
        theme = markdownTheme,
        directiveRegistry = directiveRegistry,
        onLinkClick = onLinkClick,
        onFootnoteClick = onFootnoteClick,
        widgetRenderers = widgetRenderers,
        layoutDirection = layoutDirection,
        density = density,
        textMeasurer = textMeasurer,
    ).flowInput
    include(
        computeMinIntrinsicWidthPx(flowInput, style, textMeasurer).toFloat() + horizontalPadding,
        computeMaxIntrinsicWidthPx(flowInput, style, textMeasurer).toFloat() + horizontalPadding,
    )
}
