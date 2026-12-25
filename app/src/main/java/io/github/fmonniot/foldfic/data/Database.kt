package io.github.fmonniot.foldfic.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import io.github.fmonniot.foldfic.site.Site
import io.github.fmonniot.foldfic.site.StoryRef
import kotlinx.coroutines.flow.Flow

enum class SaveState { QUEUED, SAVING, SAVED, NEEDS_CHECK, FAILED }

@Entity(indices = [Index("site", "siteId", unique = true)])
data class Story(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val site: Site,
    val siteId: String,
    val title: String,
    val author: String = "",
    val fandom: String = "",
    val summary: String = "",
    /** One tag per line. */
    val tags: String = "",
    val rating: String = "",
    val words: Int = 0,
    val complete: Boolean = false,
    /** Chapters the site has. [savedChapters] is how many of them are on the device. */
    val chapterCount: Int = 0,
    val savedChapters: Int = 0,
    val newChapters: Int = 0,
    val state: SaveState = SaveState.QUEUED,
    val message: String? = null,
    val queuedAt: Long,
    val addedAt: Long,
    val lastReadAt: Long? = null,
    val chapter: Int = 1,
    val block: Int = 0,
    val offset: Int = 0,
    /** How far through [chapter] the reader is, 0 to 1. */
    val chapterFraction: Float = 0f,
) {
    val ref get() = StoryRef(site, siteId)
    val tagList get() = tags.split("\n").filter { it.isNotEmpty() }
    val progress: Float
        get() = if (chapterCount == 0) 0f else ((chapter - 1 + chapterFraction) / chapterCount).coerceIn(0f, 1f)
    val finished get() = progress >= 0.999f
    val readable get() = savedChapters > 0
}

@Entity(
    primaryKeys = ["storyId", "number"],
    foreignKeys = [ForeignKey(Story::class, ["id"], ["storyId"], onDelete = ForeignKey.CASCADE)],
)
data class Chapter(val storyId: Long, val number: Int, val title: String)

@Dao
interface StoryDao {
    @Query("SELECT * FROM Story ORDER BY COALESCE(lastReadAt, addedAt) DESC")
    fun all(): Flow<List<Story>>

    @Query("SELECT * FROM Story WHERE id = :id")
    fun watch(id: Long): Flow<Story?>

    @Query("SELECT * FROM Story WHERE id = :id")
    suspend fun get(id: Long): Story?

    @Query("SELECT * FROM Story WHERE site = :site AND siteId = :siteId")
    suspend fun find(site: Site, siteId: String): Story?

    @Query("SELECT * FROM Story WHERE state = 'QUEUED' ORDER BY queuedAt, id LIMIT 1")
    suspend fun nextQueued(): Story?

    @Query("SELECT * FROM Story WHERE state IN ('QUEUED', 'SAVING') ORDER BY state = 'SAVING' DESC, queuedAt, id")
    fun pending(): Flow<List<Story>>

    @Insert
    suspend fun insert(story: Story): Long

    @Query("UPDATE Story SET state = 'QUEUED', message = NULL, queuedAt = :now WHERE id = :id AND state != 'SAVING'")
    suspend fun queue(id: Long, now: Long)

    @Query("UPDATE Story SET state = 'QUEUED' WHERE state = 'SAVING'")
    suspend fun requeueInterrupted()

    @Query("UPDATE Story SET state = :state, message = :message WHERE id = :id")
    suspend fun setState(id: Long, state: SaveState, message: String? = null)

    @Query("UPDATE Story SET savedChapters = :saved WHERE id = :id")
    suspend fun setSaved(id: Long, saved: Int)

    @Query("UPDATE Story SET newChapters = newChapters + :count WHERE id = :id")
    suspend fun addNewChapters(id: Long, count: Int)

    @Query(
        """UPDATE Story SET title = :title, author = :author, fandom = :fandom, summary = :summary, tags = :tags,
           rating = :rating, words = :words, complete = :complete, chapterCount = :chapterCount WHERE id = :id""",
    )
    suspend fun setMeta(
        id: Long, title: String, author: String, fandom: String, summary: String, tags: String,
        rating: String, words: Int, complete: Boolean, chapterCount: Int,
    )

    @Query(
        """UPDATE Story SET chapter = :chapter, block = :block, "offset" = :offset, chapterFraction = :fraction,
           lastReadAt = :now, newChapters = 0 WHERE id = :id""",
    )
    suspend fun setPosition(id: Long, chapter: Int, block: Int, offset: Int, fraction: Float, now: Long)

    @Query("DELETE FROM Story WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM Chapter WHERE storyId = :storyId ORDER BY number")
    fun chapters(storyId: Long): Flow<List<Chapter>>

    @Query("DELETE FROM Chapter WHERE storyId = :storyId")
    suspend fun clearChapters(storyId: Long)

    @Insert
    suspend fun insertChapters(chapters: List<Chapter>)

    @Transaction
    suspend fun setChapters(storyId: Long, titles: List<String>) {
        clearChapters(storyId)
        insertChapters(titles.mapIndexed { i, title -> Chapter(storyId, i + 1, title) })
    }
}

@Database(entities = [Story::class, Chapter::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stories(): StoryDao
}
