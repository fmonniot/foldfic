package io.github.fmonniot.foldfic.download

import io.github.fmonniot.foldfic.data.ChapterFiles
import io.github.fmonniot.foldfic.data.SaveState
import io.github.fmonniot.foldfic.data.Story
import io.github.fmonniot.foldfic.data.StoryDao
import io.github.fmonniot.foldfic.site.PageResult
import io.github.fmonniot.foldfic.site.StoryPage
import io.github.fmonniot.foldfic.site.StoryRef
import io.github.fmonniot.foldfic.site.parsePage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves queued stories one page at a time. The queue is the database, so it survives a restart. */
class Downloads(
    private val dao: StoryDao,
    private val files: ChapterFiles,
    private val loader: PageLoader,
    private val pauseMs: Long = 3_000,
    private val now: () -> Long = System::currentTimeMillis,
    /** Called whenever there is work, so the app can keep running while it is in the background. */
    private val onWork: () -> Unit = {},
) {
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun start(scope: CoroutineScope) {
        scope.launch {
            dao.requeueInterrupted()
            for (signal in wake) runQueue()
        }
    }

    fun resume() {
        wake.trySend(Unit)
    }

    /** Adds the story, or checks it for new chapters when it is already in the library. */
    suspend fun save(ref: StoryRef): Long {
        val existing = dao.find(ref.site, ref.siteId)
        val id = if (existing != null) {
            dao.queue(existing.id, now())
            existing.id
        } else {
            val time = now()
            dao.insert(
                Story(
                    site = ref.site,
                    siteId = ref.siteId,
                    title = "${ref.site.label} story ${ref.siteId}",
                    queuedAt = time,
                    addedAt = time,
                ),
            )
        }
        onWork()
        resume()
        return id
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        withContext(Dispatchers.IO) { files.delete(id) }
    }

    suspend fun runQueue() {
        while (true) {
            val story = dao.nextQueued() ?: return
            dao.setState(story.id, SaveState.SAVING)
            try {
                process(story)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dao.setState(story.id, SaveState.FAILED, "Couldn't save this story: ${e.message ?: e.javaClass.simpleName}")
            }
            delay(pauseMs)
        }
    }

    private suspend fun process(story: Story) {
        val first = fetch(story, 1) ?: return
        val total = first.chapterTitles.size
        store(story.id, first)
        with(first.meta) {
            dao.setMeta(
                story.id, title.ifEmpty { story.title }, author, fandom, summary, tags.joinToString("\n"),
                rating, words, complete, total,
            )
        }
        dao.setChapters(story.id, first.chapterTitles)
        dao.setSaved(story.id, countSaved(story.id, total))

        for (number in 1..total) {
            if (files.has(story.id, number)) continue
            delay(pauseMs)
            if (dao.get(story.id) == null) return
            val page = fetch(story, number) ?: return
            check(number in page.chapters) { "chapter $number was missing from its page" }
            store(story.id, page)
            dao.setSaved(story.id, countSaved(story.id, total))
        }
        if (story.readable && total > story.chapterCount) dao.addNewChapters(story.id, total - story.chapterCount)
        dao.setState(story.id, SaveState.SAVED)
    }

    /** Returns null after recording why the page could not be used. */
    private suspend fun fetch(story: Story, chapter: Int): StoryPage? {
        fun parse(html: String) = parsePage(story.ref, chapter, html)
        val loaded = loader.load(story.ref.pageUrl(chapter)) { parse(it) !is PageResult.HumanCheck }
        val site = story.site.label
        val html = when (loaded) {
            is LoadedPage.Html -> loaded.html
            LoadedPage.Offline -> return stop(story, SaveState.FAILED, "Couldn't reach $site. Try again when you're online.")
            LoadedPage.Busy -> return stop(story, SaveState.FAILED, "$site is busy. Try again in a few minutes.")
        }
        return when (val result = withContext(Dispatchers.Default) { parse(html) }) {
            is PageResult.Story -> result.page
            PageResult.HumanCheck ->
                stop(story, SaveState.NEEDS_CHECK, "$site wants to check that you're a person. Open the page, pass the check, then save again.")
            PageResult.SignInRequired -> stop(story, SaveState.FAILED, "$site only shows this story to signed-in members.")
            PageResult.Missing -> stop(story, SaveState.FAILED, "$site no longer has this story.")
            PageResult.Unrecognised -> stop(story, SaveState.FAILED, "$site sent a page that Foldfic couldn't read.")
        }
    }

    private suspend fun stop(story: Story, state: SaveState, message: String): StoryPage? {
        dao.setState(story.id, state, message)
        return null
    }

    private suspend fun store(id: Long, page: StoryPage) = withContext(Dispatchers.IO) {
        // A story deleted while its page was loading must not leave files behind.
        if (dao.get(id) != null) page.chapters.forEach { (number, html) -> files.write(id, number, html) }
    }

    private suspend fun countSaved(id: Long, total: Int) =
        withContext(Dispatchers.IO) { (1..total).count { files.has(id, it) } }
}
