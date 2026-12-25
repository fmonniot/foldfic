package io.github.fmonniot.foldfic.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.fmonniot.foldfic.R
import io.github.fmonniot.foldfic.data.SaveState
import io.github.fmonniot.foldfic.data.Story
import io.github.fmonniot.foldfic.site.Site
import io.github.fmonniot.foldfic.site.StoryRef

/** Which match is highlighted, counting from 1, out of how many. Both are 0 when nothing matches. */
data class Matches(val current: Int, val count: Int)

/** The page being browsed. It lives as long as the activity, so switching tabs keeps your place. */
class Browser(private val activity: Activity) {
    var url by mutableStateOf<String?>(null)
        private set
    var site by mutableStateOf(Site.AO3)
        private set
    var progress by mutableIntStateOf(100)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    var view: WebView by mutableStateOf(create())
        private set

    fun open(target: String) {
        failed = false
        Site.ofUrl(target)?.let { site = it }
        url = target
        view.loadUrl(target)
    }

    /** What is being looked for in the page, or null when the find bar is closed. */
    var finding by mutableStateOf<String?>(null)
        private set
    var matches by mutableStateOf(Matches(0, 0))
        private set

    fun find(text: String) {
        finding = text
        if (text.isEmpty()) {
            view.clearMatches()
            matches = Matches(0, 0)
        } else {
            view.findAllAsync(text)
        }
    }

    fun findNext(forward: Boolean) = view.findNext(forward)

    fun stopFinding() {
        finding = null
        matches = Matches(0, 0)
        view.clearMatches()
    }

    fun back() = view.goBack()

    fun reload() {
        // After a failure the WebView may be a new one with nothing in it to reload.
        val last = url
        if (failed && last != null) open(last) else view.reload()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(): WebView = WebView(activity).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        setFindListener { active, count, done ->
            if (done && finding != null) matches = Matches(if (count == 0) 0 else active + 1, count)
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                this@Browser.progress = newProgress
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame || Site.ofUrl(request.url.toString()) != null) return false
                // Links that leave the two sites go to the real browser, but only when tapped.
                // Ads that try to move the page by themselves are ignored.
                if (request.hasGesture() && request.url.scheme in setOf("http", "https")) {
                    try {
                        activity.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    } catch (_: ActivityNotFoundException) {
                    }
                }
                return true
            }

            override fun onPageStarted(view: WebView, pageUrl: String, favicon: Bitmap?) {
                failed = false
            }

            override fun onPageFinished(view: WebView, pageUrl: String) {
                // The find bar stays open across pages, so look again on the new one.
                finding?.let(::find)
            }

            override fun doUpdateVisitedHistory(view: WebView, pageUrl: String, isReload: Boolean) {
                this@Browser.url = pageUrl
                Site.ofUrl(pageUrl)?.let { site = it }
                this@Browser.canGoBack = view.canGoBack()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) failed = true
            }

            /** Without this, a page that crashes its renderer takes the whole app down with it. */
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
                this@Browser.view = create()
                this@Browser.progress = 100
                this@Browser.canGoBack = false
                failed = true
                return true
            }
        }
    }
}

@Composable
fun BrowseScreen(browser: Browser, stories: List<Story>, onSave: (StoryRef) -> Unit, onOpenStory: (Story) -> Unit) {
    LaunchedEffect(Unit) { if (browser.url == null) browser.open(browser.site.home) }
    BackHandler(browser.canGoBack) { browser.back() }
    val ref = browser.url?.let(StoryRef::fromUrl)
    val saved = ref?.let { r -> stories.find { it.ref == r } }

    Column(Modifier.fillMaxSize()) {
        val finding = browser.finding
        if (finding != null) {
            BackHandler { browser.stopFinding() }
            FindBar(finding, browser.matches, browser::find, browser::findNext, browser::stopFinding)
        } else {
            BrowseBar(browser.site, browser.canGoBack, browser::back, browser::reload, { browser.find("") }, browser::open)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(browser.view) { AndroidView({ browser.view }, Modifier.fillMaxSize()) }
            if (browser.progress < 100) {
                LinearProgressIndicator({ browser.progress / 100f }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            }
            if (browser.failed) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Text("Couldn't open ${browser.site.label}", style = MaterialTheme.typography.titleLarge)
                        Text("Your saved stories are in the library and work offline.", Modifier.padding(vertical = 12.dp))
                        Button(browser::reload) { Text("Try again") }
                    }
                }
            } else if (ref != null) {
                SaveButton(saved, { onSave(ref) }, onOpenStory, Modifier.align(Alignment.BottomEnd).padding(16.dp))
            }
        }
    }
}

@Composable
fun BrowseBar(site: Site, canGoBack: Boolean, onBack: () -> Unit, onReload: () -> Unit, onFind: () -> Unit, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Column(Modifier.padding(horizontal = 8.dp).padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, enabled = canGoBack) { Icon(painterResource(R.drawable.ic_back), "Previous page") }
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f),
                placeholder = { Text("Search ${site.label}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) {
                        focus.clearFocus()
                        // A pasted link opens directly instead of being searched for.
                        onOpen(query.trim().takeIf { Site.ofUrl(it) != null } ?: site.searchUrl(query.trim()))
                    }
                }),
            )
            IconButton(onFind) { Icon(painterResource(R.drawable.ic_find), "Find in page") }
            IconButton(onReload) { Icon(painterResource(R.drawable.ic_refresh), "Reload") }
        }
        Row(Modifier.padding(start = 48.dp), Arrangement.spacedBy(8.dp)) {
            Site.entries.forEach { FilterChip(it == site, { onOpen(it.home) }, { Text(it.label) }) }
        }
    }
}

@Composable
fun FindBar(text: String, matches: Matches, onText: (String) -> Unit, onStep: (Boolean) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            text, onText, Modifier.weight(1f).focusRequester(focus),
            placeholder = { Text("Find in page", maxLines = 1) },
            trailingIcon = if (text.isEmpty()) null else {
                { Text("${matches.current}/${matches.count}", Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (matches.count > 0) onStep(true) }),
        )
        IconButton({ onStep(false) }, enabled = matches.count > 0) { Icon(painterResource(R.drawable.ic_up), "Previous match") }
        IconButton({ onStep(true) }, enabled = matches.count > 0) { Icon(painterResource(R.drawable.ic_down), "Next match") }
        IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Close find") }
    }
}

@Composable
private fun SaveButton(saved: Story?, onSave: () -> Unit, onOpen: (Story) -> Unit, modifier: Modifier) {
    val label = when {
        saved == null -> "Save"
        saved.message != null -> "Save again"
        saved.state == SaveState.SAVED -> "Open saved copy"
        else -> saved.statusLine()
    }
    val needsSave = saved == null || saved.message != null
    ExtendedFloatingActionButton(
        text = { Text(label) },
        icon = { Icon(painterResource(if (needsSave) R.drawable.ic_save else R.drawable.ic_library), null) },
        onClick = { if (needsSave) onSave() else onOpen(saved) },
        modifier = modifier,
    )
}
