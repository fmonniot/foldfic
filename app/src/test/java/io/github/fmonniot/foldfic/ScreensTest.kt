package io.github.fmonniot.foldfic

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.fmonniot.foldfic.data.Chapter
import io.github.fmonniot.foldfic.data.SaveState
import io.github.fmonniot.foldfic.data.Story
import io.github.fmonniot.foldfic.reader.Block
import io.github.fmonniot.foldfic.reader.OpenChapter
import io.github.fmonniot.foldfic.reader.Paper
import io.github.fmonniot.foldfic.reader.Position
import io.github.fmonniot.foldfic.reader.ReaderContent
import io.github.fmonniot.foldfic.reader.ReaderPrefs
import io.github.fmonniot.foldfic.reader.TextSettings
import io.github.fmonniot.foldfic.reader.parseStoryText
import io.github.fmonniot.foldfic.site.Site
import io.github.fmonniot.foldfic.ui.BrowseBar
import io.github.fmonniot.foldfic.ui.FindBar
import io.github.fmonniot.foldfic.ui.FoldficTheme
import io.github.fmonniot.foldfic.ui.LibraryActions
import io.github.fmonniot.foldfic.ui.LibraryScreen
import io.github.fmonniot.foldfic.ui.Matches
import io.github.fmonniot.foldfic.ui.Posture
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Galaxy Z Fold 8's screens, 1248 x 1972 and 2448 x 1848 pixels, at 420 dpi. */
private const val COVER = "w475dp-h751dp-port-420dpi"
private const val INNER = "w932dp-h704dp-land-420dpi"
private const val INNER_TALL = "w704dp-h932dp-port-420dpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val stories = listOf(
        story(1, "The Long Way Home", "marlowe", "Star Voyagers", 24, 118_204, read = 9),
        story(2, "Harbour Lights", "penny", "Tidewatch", 3, 9_876, site = Site.FFN),
        story(3, "Seventeen Letters Never Sent", "quill_and_ink", "The Glass Court", 12, 64_020, read = 12, new = 2),
        story(4, "What the Lighthouse Keeper's Daughter Knew About the Weather", "saltmarsh", "Tidewatch", 40, 201_553)
            .copy(state = SaveState.SAVING, savedChapters = 17),
        story(5, "Orbit", "marlowe", "Star Voyagers", 1, 2_310, read = 1).copy(chapterFraction = 1f),
        story(6, "FanFiction.net story 1234567", "", "", 0, 0, site = Site.FFN).copy(
            state = SaveState.NEEDS_CHECK, savedChapters = 0,
            message = "FanFiction.net wants to check that you're a person. Open the page, pass the check, then save again.",
        ),
    )
    private val chapters = List(24) { Chapter(1, it + 1, listOf("Departure", "The Quiet Engine", "Salt", "A Map of Small Hours")[it % 4], read = it < 8) }

    private fun story(
        id: Long, title: String, author: String, fandom: String, chapters: Int, words: Int,
        site: Site = Site.AO3, read: Int? = null, new: Int = 0,
    ) = Story(
        id, site, "$id", title, author, fandom,
        summary = "When the relay goes silent, the crew of the Marigold has eleven weeks of air and one very old map.",
        tags = "Slow Burn\nFound Family\nHurt/Comfort\nSpace Is Big\nEpistolary\nCanon Divergence\nTea\nAn Alarming Number of Maps\nHappy Ending\nNo Beta",
        rating = "Teen And Up Audiences", words = words, chapterCount = chapters, savedChapters = chapters, newChapters = new,
        state = SaveState.SAVED, queuedAt = 0, addedAt = 100 - id, lastReadAt = read?.let { 1000 - id }, chapter = read ?: 1, chapterFraction = 0.4f,
    )

    private val text = parseStoryText(
        "<h4>Chapter notes</h4><p>Thank you all for waiting. This one ran long.</p><hr>" +
            List(14) {
                "<p>The relay had been quiet for nine days when Ilse finally admitted that nobody was going to answer. She set the headset down on the console, very gently, as if it were something that might wake.</p>" +
                    "<p>“We could try the <em>old</em> band,” said Tomas from the hatch. “Nobody listens there any more. Which means nobody would be jamming it, either.”</p>" +
                    "<p>She laughed, and was surprised to find that she meant it. Paragraph $it.</p>"
            }.joinToString("") + "<p align=center>* * *</p><blockquote><p>Come home, the letter said. It did not say how.</p></blockquote>",
    )

    private val actions = LibraryActions({ _, _ -> }, {}, {}, {}, {}, {})

    private fun library(selected: Story?) {
        compose.setContent {
            FoldficTheme { AppFrame(Tab.LIBRARY, {}) { LibraryScreen(stories, selected, if (selected == null) emptyList() else chapters, {}, actions) } }
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private var reported = Position.Start
    private var fraction = 0f

    @Composable
    private fun Reader(open: OpenChapter, prefs: ReaderPrefs = ReaderPrefs(), posture: Posture = Posture.Flat, controls: Boolean = false) =
        ReaderContent(
            "The Long Way Home", chapters, open, prefs, posture, {}, { _, _, _ -> },
            onMoved = { chapter, position, f ->
                chapter.position.value = position
                chapter.fraction.value = f
                reported = position
                fraction = f
            },
            onBack = {}, startWithControls = controls,
        )

    private fun chapter(position: Position = Position.Start, blocks: List<Block>? = text) =
        OpenChapter(9, blocks, MutableStateFlow(position), MutableStateFlow(0f))

    /** Pages are laid out on a background thread, which the test clock does not wait for. */
    private fun awaitPages() = compose.waitUntil(20_000) { fraction > 0f }

    @Test @Config(qualifiers = COVER)
    fun libraryOnCover() { library(null); shot("library-cover") }

    @Test @Config(qualifiers = INNER)
    fun libraryOnInner() { library(stories[0]); shot("library-inner") }

    @Test @Config(qualifiers = "w704dp-h932dp-port-night-420dpi")
    fun libraryOnInnerTallDark() { library(stories[5]); shot("library-inner-tall-dark") }

    @Test @Config(qualifiers = COVER)
    fun detailOnCover() { library(stories[0]); shot("detail-cover") }

    @Test @Config(qualifiers = COVER)
    fun emptyLibraryAndBrowseBar() {
        compose.setContent {
            FoldficTheme {
                AppFrame(Tab.BROWSE, {}) {
                    androidx.compose.foundation.layout.Column {
                        BrowseBar(Site.AO3, true, {}, {}, {}, {})
                        FindBar("lighthouse", Matches(3, 12), {}, {}, {})
                        LibraryScreen(emptyList(), null, emptyList(), {}, actions)
                    }
                }
            }
        }
        shot("empty-and-browse-cover")
    }

    @Test @Config(qualifiers = COVER)
    fun readerOnCover() { compose.setContent { Reader(chapter()) }; awaitPages(); shot("reader-cover") }

    @Test @Config(qualifiers = INNER)
    fun readerOnInnerShowsTwoPages() {
        compose.setContent { Reader(chapter()) }
        awaitPages()
        shot("reader-inner")
    }

    @Test @Config(qualifiers = INNER)
    fun readerJustifiedOnInner() {
        compose.setContent { Reader(chapter(), ReaderPrefs(justified = true)) }
        awaitPages()
        shot("reader-inner-justified")
    }

    @Test @Config(qualifiers = COVER)
    fun readerJustifiedOnCover() {
        compose.setContent { Reader(chapter(), ReaderPrefs(justified = true)) }
        awaitPages()
        shot("reader-cover-justified")
    }

    @Test @Config(qualifiers = COVER)
    fun textSettings() {
        compose.setContent { FoldficTheme { Surface { TextSettings(ReaderPrefs(justified = true)) {} } } }
        shot("text-settings")
    }

    @Test @Config(qualifiers = INNER)
    fun readerControls() {
        compose.setContent { Reader(chapter(), ReaderPrefs(paper = Paper.SEPIA), controls = true) }
        awaitPages()
        shot("reader-inner-controls-sepia")
    }

    @Test @Config(qualifiers = INNER_TALL)
    fun readerTabletop() {
        compose.setContent { Reader(chapter(), ReaderPrefs(paper = Paper.DARK), Posture.Tabletop(466.dp)) }
        awaitPages()
        shot("reader-tabletop-dark")
    }

    @Test @Config(qualifiers = INNER)
    fun readerScroll() {
        compose.setContent { Reader(chapter(Position(6, 0)), ReaderPrefs(paged = false)) }
        awaitPages()
        shot("reader-inner-scroll")
    }

    @Test @Config(qualifiers = COVER)
    fun tappingTheEdgeTurnsThePage() {
        compose.setContent { Reader(chapter()) }
        awaitPages()
        compose.onRoot().performTouchInput { click(centerRight.copy(x = right - 40f)) }
        compose.waitUntil(5_000) { reported > Position.Start }
    }

    @Test @Config(qualifiers = COVER)
    fun changingTheLayoutKeepsThePlace() {
        val place = Position(20, 30)
        val open = chapter(place)
        var prefs by mutableStateOf(ReaderPrefs())
        compose.setContent { Reader(open, prefs) }
        awaitPages()
        listOf(30, 12, 22).forEach { size ->
            fraction = 0f
            prefs = prefs.copy(textSize = size)
            awaitPages()
            assertEquals(place, reported)
        }
        fraction = 0f
        prefs = prefs.copy(justified = true)
        awaitPages()
        assertEquals(place, reported)
    }

    @Test @Config(qualifiers = COVER)
    fun openingAtTheEndResolvesToTheLastPage() {
        val open = chapter(Position.End)
        compose.setContent { Reader(open) }
        awaitPages()
        assertTrue(reported.block in 20..text.size)
        assertEquals(1f, fraction)
    }
}
