package io.github.fmonniot.foldfic.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.fmonniot.foldfic.data.Chapter
import io.github.fmonniot.foldfic.data.ChapterFiles
import io.github.fmonniot.foldfic.data.StoryDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One open chapter. [blocks] is null when the chapter has not been saved to the device. */
data class OpenChapter(
    val number: Int,
    val blocks: List<Block>?,
    /** Where the reader is. Kept up to date so that a new layout can find the same words. */
    val position: MutableStateFlow<Position>,
    /** How far through the chapter the reader is, 0 to 1. */
    val fraction: MutableStateFlow<Float>,
)

class ReaderViewModel(
    private val storyId: Long,
    /** The chapter picked from the list, or null to carry on where the reader left off. */
    startChapter: Int?,
    private val dao: StoryDao,
    private val files: ChapterFiles,
    /** Outlives the screen, so the last page turn is stored even when the reader leaves at once. */
    private val saveScope: CoroutineScope,
) : ViewModel() {
    val story = dao.watch(storyId).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val chapters: StateFlow<List<Chapter>> =
        dao.chapters(storyId).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val current = MutableStateFlow<OpenChapter?>(null)
    val open: StateFlow<OpenChapter?> = current
    private var opening: Job? = null

    init {
        viewModelScope.launch {
            dao.get(storyId)?.let {
                when {
                    startChapter != null -> open(startChapter)
                    it.finished -> open(1)
                    else -> open(it.chapter, Position(it.block, it.offset), it.chapterFraction)
                }
            }
        }
    }

    fun open(number: Int, position: Position = Position.Start, fraction: Float = 0f) {
        opening?.cancel()
        opening = viewModelScope.launch {
            val blocks = withContext(Dispatchers.IO) { files.read(storyId, number) }
                ?.let { withContext(Dispatchers.Default) { parseStoryText(it) } }
            current.value = OpenChapter(number, blocks, MutableStateFlow(position), MutableStateFlow(fraction))
            if (blocks != null) store(number, position, fraction)
        }
    }

    fun moved(chapter: OpenChapter, position: Position, fraction: Float) {
        // A pager that is on its way out can still report its last page.
        if (current.value !== chapter) return
        chapter.position.value = position
        chapter.fraction.value = fraction
        store(chapter.number, position, fraction)
    }

    private fun store(number: Int, position: Position, fraction: Float) {
        // "End" is resolved to a real place as soon as the chapter has been laid out.
        if (position == Position.End) return
        saveScope.launch {
            dao.setPosition(storyId, number, position.block, position.offset, fraction, System.currentTimeMillis())
        }
    }
}
