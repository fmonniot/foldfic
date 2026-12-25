package io.github.fmonniot.foldfic

import androidx.compose.ui.text.font.FontStyle
import io.github.fmonniot.foldfic.reader.Block
import io.github.fmonniot.foldfic.reader.parseStoryText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryTextTest {
    private fun texts(html: String) = parseStoryText(html).map { if (it is Block.Text) it.text.text else "---" }

    @Test
    fun `collapses whitespace and drops empty paragraphs`() {
        assertEquals(listOf("One two three", "Four"), texts("<p>One\n  two <em> three</em></p>\n<p>&nbsp;</p><p><br></p><p>Four</p>"))
    }

    @Test
    fun `keeps emphasis`() {
        val block = parseStoryText("<p>She <em>knew</em>.</p>").single() as Block.Text
        val span = block.text.spanStyles.single { it.item.fontStyle == FontStyle.Italic }
        assertEquals("knew", block.text.text.substring(span.start, span.end))
    }

    @Test
    fun `line breaks stay and double breaks make paragraphs`() {
        assertEquals(listOf("a\nb", "c"), texts("a<br>b<br><br>c"))
    }

    @Test
    fun `reads rules, centring, headings, quotes and lists`() {
        val blocks = parseStoryText(
            "<h4>Notes</h4><hr><p align='center'>***</p><p style='text-align:center'>x</p><blockquote><p>quoted</p></blockquote><ol><li>a</li><li>b</li></ol>",
        )
        assertTrue((blocks[0] as Block.Text).heading)
        assertEquals(Block.Rule, blocks[1])
        assertTrue((blocks[2] as Block.Text).centered)
        assertTrue((blocks[3] as Block.Text).centered)
        assertEquals(1, (blocks[4] as Block.Text).indent)
        assertEquals(listOf("1. a", "2. b"), blocks.drop(5).map { (it as Block.Text).text.text })
    }
}
