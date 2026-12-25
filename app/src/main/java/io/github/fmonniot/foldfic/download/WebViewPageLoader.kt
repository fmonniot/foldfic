package io.github.fmonniot.foldfic.download

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Loads pages in an off-screen WebView. It shares cookies with the Browse tab, so a site that has
 * already checked the reader there does not have to check them again here.
 */
class WebViewPageLoader(private val context: Context) : PageLoader {
    private var webView: WebView? = null
    private var outcome = CompletableDeferred<LoadedPage?>()

    override suspend fun load(url: String, settled: (String) -> Boolean): LoadedPage =
        withContext(Dispatchers.Main) {
            val view = webView ?: create().also { webView = it }
            outcome = CompletableDeferred()
            view.loadUrl(url)
            val failure = withTimeoutOrNull(LOAD_TIMEOUT_MS) { outcome.await() ?: LoadedPage.Html("") }
                ?: run {
                    view.stopLoading()
                    return@withContext LoadedPage.Offline
                }
            if (failure !is LoadedPage.Html) return@withContext failure

            // A browser check that passes by itself replaces the page after a few seconds.
            var html = view.html()
            var waited = 0L
            while (!withContext(Dispatchers.Default) { settled(html) } && waited < SETTLE_MS) {
                delay(POLL_MS)
                waited += POLL_MS
                html = view.html()
            }
            LoadedPage.Html(html)
        }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create() = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = false
        // Pages expect a real viewport even though nobody sees this one.
        measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        layout(0, 0, 1080, 1920)
        webViewClient = Client()
    }

    private inner class Client : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
            outcome.complete(null)
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            // Browser checks arrive as 403 or 503 pages, so only an explicit "slow down" or a
            // gateway failure counts as busy here. The page content decides the rest.
            if (request.isForMainFrame && response.statusCode in BUSY_CODES) outcome.complete(LoadedPage.Busy)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) outcome.complete(LoadedPage.Offline)
        }

        /** Without this, a page that crashes its renderer takes the whole app down with it. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            webView = null
            view.destroy()
            outcome.completeExceptionally(IllegalStateException("the page crashed"))
            return true
        }
    }

    /** The answer never comes if the page crashes meanwhile, so the wait is limited. */
    private suspend fun WebView.html(): String = withTimeoutOrNull(READ_TIMEOUT_MS) {
        val json = suspendCancellableCoroutine { cont ->
            evaluateJavascript("document.documentElement.outerHTML") { cont.resume(it) }
        }
        withContext(Dispatchers.Default) { JSONTokener(json ?: "null").nextValue() as? String }
    }.orEmpty()

    private companion object {
        const val LOAD_TIMEOUT_MS = 90_000L
        const val READ_TIMEOUT_MS = 30_000L
        const val SETTLE_MS = 12_000L
        const val POLL_MS = 1_000L
        val BUSY_CODES = setOf(429, 502, 504, 520, 521, 522, 523, 524, 525)
    }
}
