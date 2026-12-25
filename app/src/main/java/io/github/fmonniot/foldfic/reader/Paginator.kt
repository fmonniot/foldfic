package io.github.fmonniot.foldfic.reader

/** A place in a chapter that means the same thing at any text size and on either screen. */
data class Position(val block: Int, val offset: Int) : Comparable<Position> {
    override fun compareTo(other: Position) = compareValuesBy(this, other, Position::block, Position::offset)

    companion object {
        val Start = Position(0, 0)
        val End = Position(Int.MAX_VALUE, 0)
    }
}

/** The measured lines of one block. Heights are in pixels from the top of the block. */
interface MeasuredBlock {
    val lineCount: Int
    val heading: Boolean
    fun top(line: Int): Float
    fun bottom(line: Int): Float
    fun start(line: Int): Int
}

/** Lines [firstLine] until [endLine] of a block, drawn [y] pixels down the page. */
data class Slice(val block: Int, val firstLine: Int, val endLine: Int, val y: Float)

data class Page(val slices: List<Slice>, val start: Position)

fun paginate(blocks: List<MeasuredBlock>, height: Float, spacing: Float): List<Page> {
    val pages = mutableListOf<Page>()
    var slices = mutableListOf<Slice>()
    var y = 0f

    fun finishPage() {
        val first = slices.firstOrNull() ?: return
        pages += Page(slices, Position(first.block, blocks[first.block].start(first.firstLine)))
        slices = mutableListOf()
        y = 0f
    }

    blocks.forEachIndexed { index, block ->
        if (slices.isNotEmpty()) y += spacing
        // A heading stays with at least the start of what it introduces.
        if (block.heading && slices.isNotEmpty() && index + 1 < blocks.size) {
            val needed = block.bottom(block.lineCount - 1) + spacing + blocks[index + 1].bottom(0)
            if (y + needed > height) finishPage()
        }
        var line = 0
        while (line < block.lineCount) {
            val top = block.top(line)
            var end = line
            while (end < block.lineCount && y + block.bottom(end) - top <= height) end++

            if (slices.isNotEmpty() && end < block.lineCount) {
                // Never strand the first line of a paragraph at the foot of a page.
                if (end == line || (line == 0 && end == 1)) {
                    finishPage()
                    continue
                }
            }
            // Nor the last line at the head of the next one.
            if (end == block.lineCount - 1 && end - line > 2) end--
            // A line taller than the page still has to go somewhere.
            if (end == line) end = line + 1

            slices += Slice(index, line, end, y)
            y += block.bottom(end - 1) - top
            line = end
            if (line < block.lineCount) finishPage()
        }
    }
    finishPage()
    return pages
}

/** The page that contains [position]. */
fun List<Page>.pageAt(position: Position): Int = indexOfLast { it.start <= position }.coerceAtLeast(0)
