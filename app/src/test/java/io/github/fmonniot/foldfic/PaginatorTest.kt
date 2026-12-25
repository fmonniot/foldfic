package io.github.fmonniot.foldfic

import io.github.fmonniot.foldfic.reader.MeasuredBlock
import io.github.fmonniot.foldfic.reader.Page
import io.github.fmonniot.foldfic.reader.Position
import io.github.fmonniot.foldfic.reader.pageAt
import io.github.fmonniot.foldfic.reader.paginate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Ten pixels a line and twenty characters a line. */
private class Lines(override val lineCount: Int, override val heading: Boolean = false, val lineHeight: Float = 10f) : MeasuredBlock {
    override fun top(line: Int) = line * lineHeight
    override fun bottom(line: Int) = (line + 1) * lineHeight
    override fun start(line: Int) = line * 20
}

class PaginatorTest {
    private fun Page.shape() = slices.map { Triple(it.block, it.firstLine, it.endLine) }

    @Test
    fun `splits a long paragraph across pages`() {
        val pages = paginate(listOf(Lines(12)), height = 50f, spacing = 5f)
        assertEquals(listOf(5, 5, 2), pages.map { p -> p.slices.sumOf { it.endLine - it.firstLine } })
        assertEquals(Position(0, 100), pages[1].start)
    }

    @Test
    fun `leaves neither a first nor a last line alone`() {
        // Room for one line of the second block on page one, so it starts on page two.
        assertEquals(
            listOf(listOf(Triple(0, 0, 3)), listOf(Triple(1, 0, 4))),
            paginate(listOf(Lines(3), Lines(4)), 45f, 5f).map { it.shape() },
        )
        // Six lines at five a page would strand the sixth.
        assertEquals(
            listOf(listOf(Triple(0, 0, 4)), listOf(Triple(0, 4, 6))),
            paginate(listOf(Lines(6)), 50f, 5f).map { it.shape() },
        )
    }

    @Test
    fun `keeps a heading with the text after it`() {
        val pages = paginate(listOf(Lines(3), Lines(1, heading = true), Lines(3)), 45f, 5f)
        assertEquals(listOf(0), pages[0].slices.map { it.block })
        assertEquals(listOf(1, 2), pages[1].slices.map { it.block })
    }

    @Test
    fun `every line appears once, in order, and inside its page`() {
        val random = Random(8)
        repeat(300) {
            val blocks = List(random.nextInt(1, 30)) { Lines(random.nextInt(1, 25), heading = random.nextInt(8) == 0) }
            val height = random.nextInt(5, 200).toFloat()
            val pages = paginate(blocks, height, spacing = 6f)
            val seen = pages.flatMap { p -> p.slices.flatMap { s -> (s.firstLine until s.endLine).map { s.block to it } } }
            assertEquals(blocks.flatMapIndexed { b, block -> (0 until block.lineCount).map { b to it } }, seen)
            pages.forEach { page ->
                val used = page.slices.last().let { it.y + (it.endLine - it.firstLine) * 10f }
                assertTrue("used $used of $height", used <= maxOf(height, 10f))
            }
        }
    }

    @Test
    fun `finds the same words again after the page size changes`() {
        val blocks = List(20) { Lines(9) }
        val small = paginate(blocks, 70f, 5f)
        val large = paginate(blocks, 160f, 5f)
        val place = Position(7, 83)
        listOf(small, large).forEach { pages ->
            val index = pages.pageAt(place)
            assertTrue(pages[index].start <= place)
            assertTrue(index == pages.lastIndex || pages[index + 1].start > place)
        }
        assertEquals(small.lastIndex, small.pageAt(Position.End))
        assertEquals(0, small.pageAt(Position.Start))
    }
}
