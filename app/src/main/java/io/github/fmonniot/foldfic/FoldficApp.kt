package io.github.fmonniot.foldfic

import android.app.Application
import androidx.room.Room
import io.github.fmonniot.foldfic.data.AppDatabase
import io.github.fmonniot.foldfic.data.ChapterFiles
import io.github.fmonniot.foldfic.data.StoryDao
import io.github.fmonniot.foldfic.download.DownloadService
import io.github.fmonniot.foldfic.download.Downloads
import io.github.fmonniot.foldfic.download.WebViewPageLoader
import io.github.fmonniot.foldfic.reader.ReaderSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class FoldficApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val dao: StoryDao by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "library.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build().stories()
    }
    val files by lazy { ChapterFiles(File(filesDir, "stories")) }
    val downloads by lazy {
        Downloads(dao, files, WebViewPageLoader(this), onWork = { DownloadService.start(this) })
    }
    val readerSettings by lazy { ReaderSettings(getSharedPreferences("reader", MODE_PRIVATE)) }

    override fun onCreate() {
        super.onCreate()
        downloads.start(scope)
    }
}
