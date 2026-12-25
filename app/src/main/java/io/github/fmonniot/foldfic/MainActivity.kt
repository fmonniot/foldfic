package io.github.fmonniot.foldfic

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.fmonniot.foldfic.data.Story
import io.github.fmonniot.foldfic.reader.LocalSystemBarIcons
import io.github.fmonniot.foldfic.reader.ReaderScreen
import io.github.fmonniot.foldfic.reader.ReaderViewModel
import io.github.fmonniot.foldfic.reader.SystemBarIcons
import io.github.fmonniot.foldfic.reader.onlyTopAndSides
import io.github.fmonniot.foldfic.site.StoryRef
import io.github.fmonniot.foldfic.ui.BrowseScreen
import io.github.fmonniot.foldfic.ui.Browser
import io.github.fmonniot.foldfic.ui.FoldficTheme
import io.github.fmonniot.foldfic.ui.LibraryActions
import io.github.fmonniot.foldfic.ui.LibraryScreen
import io.github.fmonniot.foldfic.ui.rememberPosture
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: Int) {
    LIBRARY("Library", R.drawable.ic_library),
    BROWSE("Browse", R.drawable.ic_browse),
}

class MainActivity : ComponentActivity() {
    private val app get() = application as FoldficApp
    private val barIcons = SystemBarIcons(this)
    private val browser by lazy { Browser(this) }
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        barIcons.apply()
        app.downloads.resume()
        if (savedInstanceState == null) saveShared(intent)
        setContent {
            CompositionLocalProvider(LocalSystemBarIcons provides barIcons) { FoldficTheme { Root() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        saveShared(intent)
    }

    private fun saveShared(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val ref = StoryRef.fromText(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
        if (ref == null) {
            Toast.makeText(this, "That isn't a link to an AO3 or FanFiction.net story", Toast.LENGTH_LONG).show()
        } else {
            save(ref)
            Toast.makeText(this, "Saving to your library", Toast.LENGTH_SHORT).show()
        }
    }

    private fun save(ref: StoryRef) {
        askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        lifecycleScope.launch { app.downloads.save(ref) }
    }

    @Composable
    private fun Root() {
        var tab by rememberSaveable { mutableStateOf(Tab.LIBRARY) }
        var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
        var readingId by rememberSaveable { mutableStateOf<Long?>(null) }
        var readFrom by rememberSaveable { mutableStateOf<Int?>(null) }
        // A fresh number per visit, so picking a chapter always opens that chapter.
        var visit by rememberSaveable { mutableIntStateOf(0) }
        val stories by remember { app.dao.all() }.collectAsState(null)
        val selected = stories?.find { it.id == selectedId }
        val chapters by remember(selectedId) {
            selectedId?.let(app.dao::chapters) ?: flowOf(emptyList())
        }.collectAsState(emptyList())
        val posture = rememberPosture(this)

        val reading = readingId
        if (reading != null) {
            val model = viewModel<ReaderViewModel>(
                key = "reader-$visit",
                factory = viewModelFactory { initializer { ReaderViewModel(reading, readFrom, app.dao, app.files, app.scope) } },
            )
            ReaderScreen(model, app.readerSettings, posture) { readingId = null }
            return
        }

        val actions = LibraryActions(
            onRead = { story, chapter ->
                readFrom = chapter
                visit++
                readingId = story.id
            },
            onUpdate = { save(it.ref) },
            onUpdateAll = { list -> list.forEach { save(it.ref) } },
            onOpenSite = { story: Story ->
                browser.open(story.ref.pageUrl(story.chapter))
                tab = Tab.BROWSE
            },
            onDelete = { story ->
                selectedId = null
                app.scope.launch { app.downloads.delete(story.id) }
            },
            onBrowse = { tab = Tab.BROWSE },
        )
        AppFrame(tab, { tab = it }) {
            when (tab) {
                Tab.LIBRARY -> LibraryScreen(stories, selected, chapters, { selectedId = it?.id }, actions)
                Tab.BROWSE -> BrowseScreen(browser, stories.orEmpty(), ::save) {
                    selectedId = it.id
                    tab = Tab.LIBRARY
                }
            }
        }
    }
}

/** Navigation sits at the side of the inner screen and along the bottom of the cover screen. */
@Composable
fun AppFrame(tab: Tab, onTab: (Tab) -> Unit, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints {
            if (maxWidth >= 600.dp) {
                Row {
                    NavigationRail {
                        Tab.entries.forEach {
                            NavigationRailItem(it == tab, { onTab(it) }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label) })
                        }
                    }
                    Box(
                        Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing)
                            .consumeWindowInsets(WindowInsets.safeDrawing),
                    ) { content() }
                }
            } else {
                Column {
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.onlyTopAndSides()),
                    ) { content() }
                    NavigationBar {
                        Tab.entries.forEach {
                            NavigationBarItem(it == tab, { onTab(it) }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label) })
                        }
                    }
                }
            }
        }
    }
}
