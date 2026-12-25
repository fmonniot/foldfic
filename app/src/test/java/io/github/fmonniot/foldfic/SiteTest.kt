package io.github.fmonniot.foldfic

import io.github.fmonniot.foldfic.site.PageResult
import io.github.fmonniot.foldfic.site.Site
import io.github.fmonniot.foldfic.site.StoryRef
import io.github.fmonniot.foldfic.site.parsePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteTest {
    private val ao3 = StoryRef(Site.AO3, "123")
    private val ffn = StoryRef(Site.FFN, "77")

    private fun story(ref: StoryRef, html: String, chapter: Int = 1) =
        (parsePage(ref, chapter, html) as PageResult.Story).page

    @Test
    fun `recognises story links on both sites`() {
        assertEquals(ao3, StoryRef.fromUrl("https://archiveofourown.org/works/123/chapters/456?view_adult=true"))
        assertEquals(ao3, StoryRef.fromUrl("https://archiveofourown.org/collections/yule/works/123"))
        assertEquals(ffn, StoryRef.fromUrl("https://m.fanfiction.net/s/77/3/Harbour-Lights"))
        assertNull(StoryRef.fromUrl("https://archiveofourown.org/works/search?work_search%5Bquery%5D=x"))
        assertNull(StoryRef.fromUrl("https://notfanfiction.net/s/77/1/"))
        assertNull(StoryRef.fromUrl("https://www.fanfiction.net/u/77/someone"))
    }

    @Test
    fun `finds the link inside shared text`() {
        assertEquals(ao3, StoryRef.fromText("The Long Way Home by marlowe (https://archiveofourown.org/works/123)."))
        assertNull(StoryRef.fromText("nothing here"))
    }

    @Test
    fun `reads an AO3 work with chapters`() {
        val page = story(ao3, ao3Page(listOf("Departure" to "<p>One</p>", "" to "<p>Two</p>")))
        assertEquals("The Long Way Home", page.meta.title)
        assertEquals("marlowe", page.meta.author)
        assertEquals("Star Voyagers, Tidewatch", page.meta.fandom)
        assertEquals("First line.\n\nSecond line.", page.meta.summary)
        assertEquals(listOf("No Archive Warnings Apply", "Slow Burn"), page.meta.tags)
        assertEquals(12345, page.meta.words)
        assertFalse(page.meta.complete)
        assertEquals(listOf("Departure", "Chapter 2"), page.chapterTitles)
        assertTrue("Thanks for reading" in page.chapters.getValue(1))
        assertTrue("Note 0" in page.chapters.getValue(1))
        assertFalse("Thanks for reading" in page.chapters.getValue(2))
        assertFalse("Chapter Text" in page.chapters.getValue(2))
    }

    @Test
    fun `reads an AO3 work with a single chapter`() {
        val page = story(ao3, ao3Page(listOf("" to "<p>Only</p>"), planned = "1"))
        assertEquals(listOf("The Long Way Home"), page.chapterTitles)
        assertTrue(page.meta.complete)
        assertTrue("Only" in page.chapters.getValue(1))
    }

    @Test
    fun `reads a FanFiction net chapter`() {
        val page = story(ffn, ffnPage(2, listOf("Dawn", "Noon", "Dusk"), complete = true), chapter = 2)
        assertEquals("Harbour Lights", page.meta.title)
        assertEquals("penny", page.meta.author)
        assertEquals("Tidewatch", page.meta.fandom)
        assertEquals("A keeper waits for a ship.", page.meta.summary)
        assertEquals("T", page.meta.rating)
        assertEquals(9876, page.meta.words)
        assertTrue(page.meta.complete)
        assertEquals(listOf("Hurt/Comfort", "Adventure", "Ann", "Bo] Cy"), page.meta.tags)
        assertEquals(listOf("Dawn", "Noon", "Dusk"), page.chapterTitles)
        assertEquals(setOf(2), page.chapters.keys)
        assertFalse("ad" in page.chapters.getValue(2).substringAfter("chapter 2"))
    }

    @Test
    fun `names the reason when a page is not a story`() {
        assertEquals(PageResult.HumanCheck, parsePage(ffn, 1, HUMAN_CHECK))
        assertEquals(PageResult.SignInRequired, parsePage(ao3, 1, "<p>This work is only available to registered users of the Archive.</p>"))
        assertEquals(PageResult.Missing, parsePage(ao3, 1, "<h2>Error 404</h2>"))
        assertEquals(PageResult.Unrecognised, parsePage(ao3, 1, "<p>hello</p>"))
    }

    @Test
    fun `a story page that also carries the check script is still a story`() {
        val html = ffnPage(1, listOf("Only")).replace("</body>", "<script src='/cdn-cgi/challenge-platform/x.js'></script></body>")
        assertTrue(parsePage(ffn, 1, html) is PageResult.Story)
    }
}
