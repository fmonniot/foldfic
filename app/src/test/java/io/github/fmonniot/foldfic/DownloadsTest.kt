package io.github.fmonniot.foldfic

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.fmonniot.foldfic.data.AppDatabase
import io.github.fmonniot.foldfic.data.ChapterFiles
import io.github.fmonniot.foldfic.data.SaveState
import io.github.fmonniot.foldfic.download.Downloads
import io.github.fmonniot.foldfic.download.LoadedPage
import io.github.fmonniot.foldfic.download.PageLoader
import io.github.fmonniot.foldfic.site.Site
import io.github.fmonniot.foldfic.site.StoryRef
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DownloadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val dao = db.stories()
    private val files by lazy { ChapterFiles(folder.root) }
    private val requested = mutableListOf<String>()
    private var respond: suspend (String) -> LoadedPage = { LoadedPage.Offline }
    private val downloads by lazy {
        Downloads(dao, files, object : PageLoader {
            override suspend fun load(url: String, settled: (String) -> Boolean): LoadedPage {
                requested += url
                return respond(url)
            }
        }, pauseMs = 0)
    }
    private val ffn = StoryRef(Site.FFN, "77")

    @After
    fun close() = db.close()

    private fun serve(titles: List<String>) {
        respond = { url ->
            val chapter = Regex("""/s/\d+/(\d+)/""").find(url)!!.groupValues[1].toInt()
            LoadedPage.Html(ffnPage(chapter, titles))
        }
    }

    @Test
    fun `saves every chapter of a FanFiction net story`() = runBlocking {
        serve(listOf("Dawn", "Noon", "Dusk"))
        val id = downloads.save(ffn)
        downloads.runQueue()
        val story = dao.get(id)!!
        assertEquals(SaveState.SAVED, story.state)
        assertEquals("Harbour Lights", story.title)
        assertEquals(3, story.savedChapters)
        assertEquals(0, story.newChapters)
        assertTrue("chapter 3" in files.read(id, 3)!!)
        assertEquals(listOf("Dawn", "Noon", "Dusk"), dao.chapters(id).first().map { it.title })
        assertEquals(3, requested.size)
    }

    @Test
    fun `an update only fetches what is missing and keeps the reading position`() = runBlocking {
        serve(listOf("Dawn", "Noon"))
        val id = downloads.save(ffn)
        downloads.runQueue()
        dao.moveTo(id, 1, 0, 0, 1f, 1L)
        dao.moveTo(id, 2, 5, 40, 0.5f, 1L)
        requested.clear()

        serve(listOf("Dawn", "Noon", "Dusk"))
        assertEquals(id, downloads.save(ffn))
        downloads.runQueue()
        val story = dao.get(id)!!
        assertEquals(listOf(ffn.pageUrl(1), ffn.pageUrl(3)), requested)
        assertEquals(1, story.newChapters)
        assertEquals(listOf(true, false, false), dao.chapters(id).first().map { it.read })
        assertEquals(listOf(2, 5, 40), listOf(story.chapter, story.block, story.offset))
    }

    @Test
    fun `an interrupted save keeps its chapters and resumes`() = runBlocking {
        serve(listOf("Dawn", "Noon", "Dusk"))
        val good = respond
        respond = { if ("/3/" in it) LoadedPage.Offline else good(it) }
        val id = downloads.save(ffn)
        downloads.runQueue()
        assertEquals(SaveState.FAILED, dao.get(id)!!.state)
        assertEquals(2, dao.get(id)!!.savedChapters)

        respond = good
        requested.clear()
        downloads.save(ffn)
        downloads.runQueue()
        assertEquals(SaveState.SAVED, dao.get(id)!!.state)
        assertNull(dao.get(id)!!.message)
        assertEquals(2, requested.size)
    }

    @Test
    fun `a human check is handed to the reader and does not block the queue`() = runBlocking {
        respond = { LoadedPage.Html(if ("fanfiction.net" in it) HUMAN_CHECK else ao3Page(listOf("A" to "<p>1</p>", "B" to "<p>2</p>"))) }
        val stuck = downloads.save(ffn)
        val fine = downloads.save(StoryRef(Site.AO3, "123"))
        downloads.runQueue()
        assertEquals(SaveState.NEEDS_CHECK, dao.get(stuck)!!.state)
        assertEquals(SaveState.SAVED, dao.get(fine)!!.state)
        assertEquals(2, requested.size)
    }

    @Test
    fun `a story deleted while saving leaves nothing behind`() = runBlocking {
        serve(listOf("Dawn", "Noon", "Dusk"))
        val good = respond
        val id = downloads.save(ffn)
        respond = { if ("/2/" in it) downloads.delete(id); good(it) }
        downloads.runQueue()
        assertNull(dao.get(id))
        assertFalse(folder.root.resolve("$id").exists())
    }
}
