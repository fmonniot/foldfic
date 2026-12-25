package io.github.fmonniot.foldfic

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import io.github.fmonniot.foldfic.download.LoadedPage
import io.github.fmonniot.foldfic.download.WebViewPageLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Needs a device, because only a real WebView loads pages. Uses data URLs, so it runs offline. */
class WebViewPageLoaderTest {
    private val loader = WebViewPageLoader(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun page(html: String) = "data:text/html;charset=utf-8," + Uri.encode(html)

    @Test
    fun returnsThePageIncludingQuotesAndNonLatinText() = runBlocking {
        val loaded = loader.load(page("<p id=\"a\">“Привет” \\ <em>ok</em></p>")) { true } as LoadedPage.Html
        assertTrue(loaded.html, "<p id=\"a\">“Привет” \\ <em>ok</em></p>" in loaded.html)
    }

    @Test
    fun waitsForACheckThatPassesByItself() = runBlocking {
        val html = "<body>wait<script>setTimeout(function(){document.body.innerHTML='<b>story</b>'}, 2500)</script></body>"
        val loaded = loader.load(page(html)) { "<b>story</b></body>" in it } as LoadedPage.Html
        assertTrue(loaded.html, "<b>story</b></body>" in loaded.html)
    }

    @Test
    fun reportsAnUnreachableSiteAndRecovers() = runBlocking {
        assertEquals(LoadedPage.Offline, loader.load("https://foldfic.invalid/") { true })
        assertTrue(loader.load(page("<p>back</p>")) { true } is LoadedPage.Html)
    }

    @Test
    fun survivesAPageThatCrashes() = runBlocking {
        assertTrue(runCatching { loader.load("chrome://crash") { true } }.exceptionOrNull() is IllegalStateException)
        assertTrue(loader.load(page("<p>back</p>")) { true } is LoadedPage.Html)
    }
}
