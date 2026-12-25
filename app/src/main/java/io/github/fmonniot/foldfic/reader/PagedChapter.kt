package io.github.fmonniot.foldfic.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.fmonniot.foldfic.ui.PaperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Turn { NEXT, PREVIOUS }

fun ReaderPrefs.textStyle(block: Block.Text? = null): TextStyle {
    val size = if (block?.heading == true) textSize * 1.2f else textSize.toFloat()
    return TextStyle(
        fontFamily = if (typeface == Typeface.SERIF) FontFamily.Serif else FontFamily.SansSerif,
        fontSize = size.sp,
        lineHeight = (size * if (block?.heading == true) 1.3f else lineSpacing).sp,
        // Whole line heights everywhere, so a paragraph split across pages keeps its rhythm.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        fontWeight = if (block?.heading == true) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = when {
            block?.centered == true -> TextAlign.Center
            justified && block?.heading != true -> TextAlign.Justify
            else -> TextAlign.Start
        },
        lineBreak = LineBreak.Paragraph,
    )
}

private class MeasuredText(val layout: TextLayoutResult, val left: Float, override val heading: Boolean) : MeasuredBlock {
    override val lineCount get() = layout.lineCount
    override fun top(line: Int) = layout.getLineTop(line)
    override fun bottom(line: Int) = layout.getLineBottom(line)
    override fun start(line: Int) = layout.getLineStart(line)
}

private class MeasuredRule(val height: Float) : MeasuredBlock {
    override val lineCount = 1
    override val heading = false
    override fun top(line: Int) = 0f
    override fun bottom(line: Int) = height
    override fun start(line: Int) = 0
}

private class ChapterLayout(val blocks: List<MeasuredBlock>, val pages: List<Page>, val perSpread: Int) {
    val spreads = pages.chunked(perSpread)
}

/** Width of the gap between two pages, and whether two pages are shown at all. */
data class Spread(val twoPages: Boolean, val gutter: Dp)

/**
 * A chapter as pages. The layout is thrown away and rebuilt whenever the space or the text settings
 * change, and [chapter]'s position puts the reader back on the same words.
 */
@Composable
fun PagedChapter(
    chapter: OpenChapter,
    blocks: List<Block>,
    prefs: ReaderPrefs,
    colors: PaperColors,
    spread: Spread,
    hasPrevious: Boolean,
    hasNext: Boolean,
    turns: ReceiveChannel<Turn>,
    jumps: ReceiveChannel<Float>,
    onMoved: (Position, Float) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val gutter = with(density) { spread.gutter.roundToPx() }
        val pageWidth = if (spread.twoPages) (constraints.maxWidth - gutter) / 2 else constraints.maxWidth
        val pageHeight = constraints.maxHeight

        val textKey = listOf(prefs.textSize, prefs.lineSpacing, prefs.typeface, prefs.justified)
        val layout by produceState<ChapterLayout?>(null, blocks, textKey, pageWidth, pageHeight, spread, density) {
            value = null
            value = withContext(Dispatchers.Default) {
                val indent = with(density) { 20.dp.toPx() }
                val measured = blocks.map { measurer.measure(it, prefs, pageWidth, indent) }
                val spacing = with(density) { (prefs.textSize * prefs.lineSpacing * 0.5f).sp.toPx() }
                ChapterLayout(measured, paginate(measured, pageHeight.toFloat(), spacing), if (spread.twoPages) 2 else 1)
            }
        }

        val ready = layout
        if (ready == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.faint)
        } else if (ready.pages.isEmpty()) {
            Text("This chapter has no text.", Modifier.align(Alignment.Center), color = colors.faint)
        } else {
            key(ready) {
                Spreads(
                    ready, chapter, colors, spread, pageWidth, hasPrevious, hasNext, turns, jumps,
                    onMoved, onPreviousChapter, onNextChapter,
                )
            }
        }
    }
}

private fun TextMeasurer.measure(block: Block, prefs: ReaderPrefs, width: Int, indentStep: Float): MeasuredBlock =
    when (block) {
        Block.Rule -> MeasuredRule(prefs.textSize * 1.5f * indentStep / 20f)
        is Block.Text -> {
            val left = indentStep * block.indent.coerceAtMost(3)
            MeasuredText(
                measure(block.text, prefs.textStyle(block), constraints = Constraints.fixedWidth((width - left.toInt()).coerceAtLeast(1))),
                left, block.heading,
            )
        }
    }

@Composable
private fun Spreads(
    layout: ChapterLayout,
    chapter: OpenChapter,
    colors: PaperColors,
    spread: Spread,
    pageWidth: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    turns: ReceiveChannel<Turn>,
    jumps: ReceiveChannel<Float>,
    onMoved: (Position, Float) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    // An extra page at either end lets a swipe carry on into the neighbouring chapter.
    val lead = if (hasPrevious) 1 else 0
    val count = layout.spreads.size
    val pager = remember {
        PagerState(lead + layout.pages.pageAt(chapter.position.value) / layout.perSpread) {
            lead + count + if (hasNext) 1 else 0
        }
    }
    val scope = rememberCoroutineScope()

    fun report(index: Int, position: Position = layout.spreads[index].first().start) =
        onMoved(position, (index + 1f) / count)

    fun turn(turn: Turn) {
        val target = pager.currentPage + if (turn == Turn.NEXT) 1 else -1
        when {
            target < lead -> if (hasPrevious) onPreviousChapter()
            target >= lead + count -> if (hasNext) onNextChapter()
            else -> scope.launch { pager.animateScrollToPage(target) }
        }
    }

    LaunchedEffect(Unit) {
        // Keep the exact words the reader was on, not the top of the page they landed on. Otherwise
        // folding and unfolding would creep backwards through the chapter.
        val kept = chapter.position.value
        val index = pager.currentPage - lead
        if (kept == Position.End) report(index) else report(index, kept)
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            when {
                page < lead -> onPreviousChapter()
                page >= lead + count -> onNextChapter()
                else -> report(page - lead)
            }
        }
    }
    LaunchedEffect(Unit) { for (turn in turns) turn(turn) }
    LaunchedEffect(Unit) {
        for (fraction in jumps) pager.scrollToPage(lead + (fraction * count).toInt().coerceIn(0, count - 1))
    }

    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        when {
            page < lead -> ChapterEdge("Previous chapter", colors)
            page >= lead + count -> ChapterEdge("Next chapter", colors)
            else -> {
                val width = with(LocalDensity.current) { pageWidth.toDp() }
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(spread.gutter)) {
                    layout.spreads[page - lead].forEach { PageText(layout, it, colors, Modifier.width(width).fillMaxHeight()) }
                }
            }
        }
    }
}

@Composable
private fun ChapterEdge(label: String, colors: PaperColors) {
    Box(Modifier.fillMaxSize(), Alignment.Center) { Text(label, color = colors.faint) }
}

@Composable
private fun PageText(layout: ChapterLayout, page: Page, colors: PaperColors, modifier: Modifier) {
    val spoken = remember(page) {
        page.slices.mapNotNull { slice ->
            (layout.blocks[slice.block] as? MeasuredText)?.layout?.let {
                it.layoutInput.text.text.substring(it.getLineStart(slice.firstLine), it.getLineEnd(slice.endLine - 1))
            }
        }.joinToString("\n")
    }
    Canvas(modifier.semantics { contentDescription = spoken }) {
        page.slices.forEach { slice ->
            when (val block = layout.blocks[slice.block]) {
                is MeasuredRule -> {
                    val y = slice.y + block.height / 2
                    val half = size.width * 0.12f
                    drawLine(colors.faint, Offset(center.x - half, y), Offset(center.x + half, y), 1.dp.toPx())
                }
                is MeasuredText -> {
                    val top = block.top(slice.firstLine)
                    translate(block.left, slice.y - top) {
                        // Sides stay open because italics lean out of their line box.
                        clipRect(-block.left - 8.dp.toPx(), top, size.width + 8.dp.toPx(), block.bottom(slice.endLine - 1)) {
                            drawText(block.layout, color = colors.ink)
                        }
                    }
                }
            }
        }
    }
}
