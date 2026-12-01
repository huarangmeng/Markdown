package com.hrm.markdown.benchmark

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.renderer.DiagramHostRegistry
import com.hrm.markdown.renderer.MarkdownRenderOptions
import com.hrm.markdown.renderer.MarkdownWidgetRenderers
import com.hrm.markdown.renderer.ResolvedMarkdownStyle
import com.hrm.markdown.renderer.internal.MarkdownEngineHost
import com.hrm.markdown.renderer.internal.RendererFacadeState
import com.hrm.markdown.renderer.internal.layout.model.LayoutRenderBlockModel
import com.hrm.markdown.renderer.internal.layout.model.LayoutTableBlockModel
import com.hrm.markdown.renderer.internal.layout.widget.WidgetPreparation
import com.hrm.markdown.runtime.MarkdownDirectiveRegistry
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

private const val WARMUPS = 12
private const val ITERATIONS = 21
private val viewports = floatArrayOf(480f, 640f, 800f)

fun main(args: Array<String>) {
    val format = args.singleOrNull() ?: "markdown"
    require(args.size <= 1 && format in setOf("markdown", "html")) { "Expected markdown or html" }
    val density = Density(1f)
    val fonts = createFontFamilyResolver()
    val allocationMeter = (ManagementFactory.getThreadMXBean() as? ThreadMXBean)
        ?.takeIf { it.isThreadAllocatedMemorySupported }
    allocationMeter?.isThreadAllocatedMemoryEnabled = true
    val threadId = Thread.currentThread().threadId()
    val facade = RendererFacadeState(
        ResolvedMarkdownStyle(), MarkdownRenderOptions.Default, MarkdownDirectiveRegistry.Empty, isStreaming = false,
    )
    val widgets = MarkdownWidgetRenderers(LatexConfig(), WidgetPreparation { null }, false, null, null)
    val diagrams = DiagramHostRegistry()

    println("# revision=${System.getProperty("markdown.benchmark.revision", "working-tree")}")
    println("# java=${System.getProperty("java.runtime.version")}; os=${System.getProperty("os.name")}; arch=${System.getProperty("os.arch")}")
    println("# warmups=$WARMUPS; samples=$ITERATIONS; widths_px=${viewports.joinToString()}; columns=6")
    println("# Renderer layout with warmed caches. Excludes parsing, render-model compilation and Compose painting.")
    println("format,body_rows,layout_rows,height_at_480_px,median_ms,median_allocated_bytes")
    for (rowCount in listOf(64, 256, 1024)) {
        val host = MarkdownEngineHost()
        val model = host.compile(MarkdownParser().parse(tableSource(format, rowCount)), facade)
        val measurer = TextMeasurer(fonts, density, LayoutDirection.Ltr, cacheSize = 16)
        fun layout(index: Int): LayoutTableBlockModel {
            val root = host.layout(
                renderDocument = model,
                facadeState = facade,
                viewportWidth = viewports[index % viewports.size],
                density = density,
                textMeasurer = measurer,
                widgetRenderers = widgets,
                diagramHostRegistry = diagrams,
            ).blocks.single()
            return when (root) {
                is LayoutTableBlockModel -> root
                is LayoutRenderBlockModel -> root.children.single() as LayoutTableBlockModel
                else -> error("Expected the workload to produce a table")
            }
        }

        val first = layout(0)
        check(first.rows.size == rowCount + 1 && first.columnWidths.size == 6)
        repeat(WARMUPS) { benchmarkSink = layout(it) }
        val times = LongArray(ITERATIONS)
        val allocations = LongArray(ITERATIONS)
        repeat(ITERATIONS) { index ->
            val initialBytes = allocationMeter?.getThreadAllocatedBytes(threadId) ?: 0
            val start = System.nanoTime()
            benchmarkSink = layout(index)
            times[index] = System.nanoTime() - start
            allocations[index] = (allocationMeter?.getThreadAllocatedBytes(threadId) ?: 0) - initialBytes
        }
        val medianTime = times.sortedArray()[ITERATIONS / 2] / 1_000_000.0
        val medianAllocation = allocationMeter?.let { allocations.sortedArray()[ITERATIONS / 2] }
        println("$format,$rowCount,${first.rows.size},${first.frame.height},$medianTime,${medianAllocation ?: ""}")
    }
}

@Volatile
private var benchmarkSink: LayoutTableBlockModel? = null

private fun tableSource(format: String, rowCount: Int): String = buildString {
    if (format == "markdown") {
        appendLine("| Name | Target | State | Revision | Build | Note |")
        appendLine("| --- | --- | --- | --- | --- | --- |")
        repeat(rowCount) { row ->
            appendLine("| Item $row | Desktop | Ready | r$row | 1024 | A short note for the table row |")
        }
    } else {
        appendLine("<table><thead><tr><th colspan=\"6\">Build status</th></tr></thead><tbody>")
        repeat(rowCount) { row ->
            appendLine("<tr><th>Item $row</th><td>Desktop</td><td>Ready</td><td>r$row</td><td colspan=\"2\">A short note for the table row</td></tr>")
        }
        appendLine("</tbody></table>")
    }
}
