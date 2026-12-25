package io.github.fmonniot.foldfic

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.fmonniot.foldfic.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** Builds a library exactly as version 1 of the app would have, from its exported schema. */
    private fun createVersion1(fill: (SQLiteDatabase) -> Unit) {
        val schema = JSONObject(File("schemas/${AppDatabase::class.java.name}/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("library.db").also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                run(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) run(indices.getJSONObject(j).getString("createSql"))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fill(db)
            db.version = 1
        }
    }

    @Test
    fun `an existing library keeps its stories and gains read chapters`() = runBlocking {
        createVersion1 { db ->
            fun story(id: Int, chapter: Int, fraction: Double, lastRead: String) = db.execSQL(
                """INSERT INTO Story (id, site, siteId, title, author, fandom, summary, tags, rating, words, complete, chapterCount,
                   savedChapters, newChapters, state, queuedAt, addedAt, lastReadAt, chapter, block, "offset", chapterFraction)
                   VALUES ($id, 'FFN', '$id', 'Story $id', '', '', '', '', '', 0, 0, 3, 3, 0, 'SAVED', 0, 0, $lastRead, $chapter, 4, 20, $fraction)""",
            )
            story(1, chapter = 3, fraction = 0.5, lastRead = "9")
            story(2, chapter = 2, fraction = 1.0, lastRead = "9")
            story(3, chapter = 1, fraction = 0.0, lastRead = "NULL")
            for (id in 1..3) for (n in 1..3) db.execSQL("INSERT INTO Chapter (storyId, number, title) VALUES ($id, $n, 'c')")
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, "library.db")
            .addMigrations(AppDatabase.MIGRATION_1_2).build()
        val dao = db.stories()
        suspend fun read(id: Long) = dao.chapters(id).first().map { it.read }
        assertEquals(listOf(true, true, false), read(1))
        assertEquals(listOf(true, true, false), read(2))
        assertEquals(listOf(false, false, false), read(3))
        assertEquals(listOf(3, 4, 20), dao.get(1)!!.let { listOf(it.chapter, it.block, it.offset) })
        db.close()
    }
}
