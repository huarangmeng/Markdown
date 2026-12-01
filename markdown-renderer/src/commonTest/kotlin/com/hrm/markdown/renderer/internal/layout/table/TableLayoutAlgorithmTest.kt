package com.hrm.markdown.renderer.internal.layout.table

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class TableLayoutAlgorithmTest {
    @Test
    fun should_useMaxContentWidths_when_widthIsUnbounded() {
        val widths = computeAutoTableColumnWidths(
            minContentWidths = listOf(40f, 80f),
            maxContentWidths = listOf(120f, 240f),
            availableWidth = null,
        )

        assertEquals(listOf(120f, 240f), widths)
    }

    @Test
    fun should_distributeExtraWidth_when_tableFitsViewport() {
        val widths = computeAutoTableColumnWidths(
            minContentWidths = listOf(40f, 80f),
            maxContentWidths = listOf(120f, 240f),
            availableWidth = 420f,
        )

        assertEquals(listOf(150f, 270f), widths)
    }

    @Test
    fun should_shrinkTowardMinContentWidths_when_preferredWidthOverflowsViewport() {
        val widths = computeAutoTableColumnWidths(
            minContentWidths = listOf(50f, 100f),
            maxContentWidths = listOf(150f, 300f),
            availableWidth = 300f,
        )

        assertEquals(listOf(100f, 200f), widths)
    }

    @Test
    fun should_keepMinContentWidths_when_viewportIsTooNarrow() {
        val widths = computeAutoTableColumnWidths(
            minContentWidths = listOf(80f, 120f),
            maxContentWidths = listOf(160f, 240f),
            availableWidth = 120f,
        )

        assertEquals(listOf(80f, 120f), widths)
    }

    @Test
    fun should_satisfy_spanning_cell_widths_after_measuring_single_columns() {
        val constraints = TableColumnWidthConstraints(3)
        constraints.include(column = 0, columnSpan = 2, minWidth = 120f, maxWidth = 160f)
        constraints.include(column = 0, columnSpan = 1, minWidth = 40f, maxWidth = 60f)
        constraints.include(column = 1, columnSpan = 1, minWidth = 20f, maxWidth = 30f)
        constraints.include(column = 2, columnSpan = 1, minWidth = 35f, maxWidth = 50f)

        assertEquals(listOf(70f, 50f, 35f), constraints.resolve(100f))
        assertEquals(160f, constraints.resolve(null).tableCellWidth(0, 2))
    }

    @Test
    fun should_useTallestCellHeight_forEveryTableRow() {
        val rowHeights = computeTableRowHeights(
            cellHeights = intArrayOf(
                48, 48, 48,
                96, 48,
                48, 72, 48,
            ),
            cellRows = intArrayOf(0, 0, 0, 1, 1, 2, 2, 2),
            rowCount = 3,
        )

        assertContentEquals(intArrayOf(48, 96, 72), rowHeights)
    }

    @Test
    fun should_preserveRoundedTotal_when_roundingLayoutDimensions() {
        val dimensions = roundTableDimensionsPx(listOf(10.6f, 10.6f, 10.6f))

        assertContentEquals(intArrayOf(11, 11, 10), dimensions)
        assertEquals(32, dimensions.sum())
    }

    @Test
    fun should_distributeRounding_withoutLosingNegativeDelta() {
        val dimensions = roundTableDimensionsPx(listOf(0.6f, 0.6f, 0.1f))

        assertContentEquals(intArrayOf(1, 0, 0), dimensions)
        assertEquals(1, dimensions.sum())
    }
}
