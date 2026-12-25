package io.github.fmonniot.foldfic.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.fmonniot.foldfic.R
import io.github.fmonniot.foldfic.data.Chapter
import io.github.fmonniot.foldfic.ui.FoldficTheme
import io.github.fmonniot.foldfic.ui.PaperColors
import io.github.fmonniot.foldfic.ui.Posture
import io.github.fmonniot.foldfic.ui.ReadMark
import io.github.fmonniot.foldfic.ui.colors
import kotlinx.coroutines.channels.Channel

/** Pages narrower than this are too cramped to show two at a time. */
private val MinPageWidth = 300.dp

fun spreadFor(width: Dp, height: Dp, posture: Posture, prefs: ReaderPrefs): Spread {
    val gap = (prefs.margin * 2).dp
    // Half open like a book, the fold already makes two pages.
    val book = posture is Posture.Book
    val roomy = width > height && width >= MinPageWidth * 2
    return Spread(prefs.paged && (book || (prefs.twoPages && roomy)), maxOf(gap, 40.dp))
}

@Composable
fun ReaderScreen(model: ReaderViewModel, settings: ReaderSettings, posture: Posture, onBack: () -> Unit) {
    val story by model.story.collectAsState()
    val chapters by model.chapters.collectAsState()
    val open by model.open.collectAsState()
    val prefs by settings.prefs.collectAsState()
    BackHandler(onBack = onBack)
    ReaderContent(
        title = story?.title.orEmpty(),
        chapters = chapters,
        open = open,
        prefs = prefs,
        posture = posture,
        onPrefs = settings::update,
        onOpen = model::open,
        onMoved = model::moved,
        onBack = onBack,
    )
}

@Composable
fun ReaderContent(
    title: String,
    chapters: List<Chapter>,
    open: OpenChapter?,
    prefs: ReaderPrefs,
    posture: Posture,
    onPrefs: (ReaderPrefs) -> Unit,
    onOpen: (Int, Position, Float) -> Unit,
    onMoved: (OpenChapter, Position, Float) -> Unit,
    onBack: () -> Unit,
    startWithControls: Boolean = false,
) {
    val colors = prefs.paper.colors(isSystemInDarkTheme())
    var controls by rememberSaveable { mutableStateOf(startWithControls) }
    var sheet by rememberSaveable { mutableStateOf<ReaderSheet?>(null) }
    val turns = remember { Channel<Turn>(Channel.CONFLATED) }
    val jumps = remember { Channel<Float>(Channel.CONFLATED) }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    SystemBars(visible = controls, darkPaper = colors.dark)

    // The controls follow the paper, so dark pages never flash a bright bar.
    FoldficTheme(dark = colors.dark) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            val tabletop = posture as? Posture.Tabletop
            val area = if (tabletop != null) Modifier.height(tabletop.top) else Modifier.weight(1f)
            ReadingArea(
                title, chapters, open, prefs, posture, turns, jumps, onOpen, onMoved, onBack,
                controls = controls && tabletop == null,
                onToggleControls = { controls = !controls },
                onSheet = { sheet = it },
                modifier = area.fillMaxWidth(),
            )
            if (tabletop != null) {
                // Resting half open on a table: read above the fold, tap below it.
                TabletopControls(open, title, chapters.size, turns, jumps, onOpen, onBack, { sheet = it }, Modifier.weight(1f))
            }
        }
        when (sheet) {
            ReaderSheet.CHAPTERS -> ChapterSheet(chapters, open?.number ?: 1, { sheet = null }) {
                sheet = null
                controls = false
                onOpen(it, Position.Start, 0f)
            }
            ReaderSheet.TEXT -> TextSheet(prefs, onPrefs) { sheet = null }
            null -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadingArea(
    title: String,
    chapters: List<Chapter>,
    open: OpenChapter?,
    prefs: ReaderPrefs,
    posture: Posture,
    turns: Channel<Turn>,
    jumps: Channel<Float>,
    onOpen: (Int, Position, Float) -> Unit,
    onMoved: (OpenChapter, Position, Float) -> Unit,
    onBack: () -> Unit,
    controls: Boolean,
    onToggleControls: () -> Unit,
    onSheet: (ReaderSheet) -> Unit,
    modifier: Modifier,
) {
    val colors = prefs.paper.colors(isSystemInDarkTheme())
    Box(modifier) {
        val insets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
        // Covers the margins too, since that is where a thumb rests.
        val taps = Modifier.pointerInput(prefs.paged) {
            detectTapGestures { tap ->
                when {
                    prefs.paged && tap.x < size.width * 0.28f -> turns.trySend(Turn.PREVIOUS)
                    prefs.paged && tap.x > size.width * 0.72f -> turns.trySend(Turn.NEXT)
                    else -> onToggleControls()
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().then(taps).windowInsetsPadding(insets)) {
            val spread = spreadFor(maxWidth, maxHeight, posture, prefs)
            // A single page on the inner screen would run too wide to read comfortably.
            val readable = if (spread.twoPages) Modifier else Modifier.widthIn(max = 640.dp + (prefs.margin * 2).dp)
            Column(Modifier.align(Alignment.TopCenter).then(readable).fillMaxSize().padding(horizontal = prefs.margin.dp)) {
                if (open != null) PageHeader(title, chapterName(chapters, open.number), colors.faint)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ChapterBody(open, chapters, prefs, spread, turns, jumps, onOpen, onMoved, onBack)
                }
                if (open?.blocks != null) PageFooter(open, chapters.size, colors.faint)
            }
        }
        AnimatedVisibility(controls, Modifier.align(Alignment.TopCenter), fadeIn(), fadeOut()) {
            TopControls(title, colors, onBack, onSheet)
        }
        AnimatedVisibility(controls && open?.blocks != null, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
            if (open != null) BottomControls(open, chapters.size, colors, onOpen, jumps)
        }
    }
}

private enum class ReaderSheet { CHAPTERS, TEXT }

private fun chapterName(chapters: List<Chapter>, number: Int) =
    chapters.find { it.number == number }?.title.orEmpty().ifEmpty { "Chapter $number" }

@Composable
private fun ChapterBody(
    open: OpenChapter?,
    chapters: List<Chapter>,
    prefs: ReaderPrefs,
    spread: Spread,
    turns: Channel<Turn>,
    jumps: Channel<Float>,
    onOpen: (Int, Position, Float) -> Unit,
    onMoved: (OpenChapter, Position, Float) -> Unit,
    onBack: () -> Unit,
) {
    val colors = prefs.paper.colors(isSystemInDarkTheme())
    if (open == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = colors.faint) }
        return
    }
    val blocks = open.blocks
    if (blocks == null) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("This chapter isn't saved yet.", color = colors.ink)
            Text("Go back and save the story again to finish it.", Modifier.padding(8.dp), color = colors.faint)
            Button(onBack) { Text("Back to story") }
        }
        return
    }
    val hasNext = open.number < chapters.size
    val next = { onOpen(open.number + 1, Position.Start, 0f) }
    key(open) {
        if (prefs.paged) {
            PagedChapter(
                open, blocks, prefs, colors, spread,
                hasPrevious = open.number > 1,
                hasNext = hasNext,
                turns = turns,
                jumps = jumps,
                onMoved = { position, fraction -> onMoved(open, position, fraction) },
                onPreviousChapter = { onOpen(open.number - 1, Position.End, 1f) },
                onNextChapter = next,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ScrolledChapter(
                open, blocks, prefs, colors, hasNext, turns, jumps,
                onMoved = { position, fraction -> onMoved(open, position, fraction) },
                onNextChapter = next,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PageHeader(title: String, chapter: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        Text(title, Modifier.weight(1f, fill = false).padding(end = 24.dp), color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (chapter != title) {
            Text(chapter, Modifier.weight(1f, fill = false), color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PageFooter(open: OpenChapter, chapterCount: Int, color: Color) {
    val fraction by open.fraction.collectAsState()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp), Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        Text("Chapter ${open.number} of $chapterCount", color = color, style = style)
        Text("${(fraction * 100).toInt()}% of chapter", color = color, style = style)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopControls(title: String, colors: PaperColors, onBack: () -> Unit, onSheet: (ReaderSheet) -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = colors.background, contentColor = colors.ink, shadowElevation = 6.dp) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout).onlyTopAndSides())
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "Back") }
            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ onSheet(ReaderSheet.CHAPTERS) }) { Icon(painterResource(R.drawable.ic_chapters), "Chapters") }
            IconButton({ onSheet(ReaderSheet.TEXT) }) { Icon(painterResource(R.drawable.ic_type), "Text settings") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomControls(open: OpenChapter, count: Int, colors: PaperColors, onOpen: (Int, Position, Float) -> Unit, jumps: Channel<Float>) {
    Surface(Modifier.fillMaxWidth(), color = colors.background, contentColor = colors.ink, shadowElevation = 6.dp) {
        Box(Modifier.windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.onlyBottomAndSides()), Alignment.Center) {
            ChapterSlider(open, count, onOpen, jumps, Modifier.widthIn(max = 640.dp).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun ChapterSlider(
    open: OpenChapter, count: Int, onOpen: (Int, Position, Float) -> Unit, jumps: Channel<Float>, modifier: Modifier,
) {
    val fraction by open.fraction.collectAsState()
    var dragged by remember(open) { mutableFloatStateOf(-1f) }
    LaunchedEffect(fraction) { dragged = -1f }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onOpen(open.number - 1, Position.Start, 0f) }, enabled = open.number > 1) {
            Icon(painterResource(R.drawable.ic_previous), "Previous chapter")
        }
        Slider(
            value = if (dragged >= 0) dragged else fraction,
            onValueChange = { dragged = it },
            onValueChangeFinished = { if (dragged >= 0) jumps.trySend(dragged) },
            modifier = Modifier.weight(1f),
        )
        IconButton({ onOpen(open.number + 1, Position.Start, 0f) }, enabled = open.number < count) {
            Icon(painterResource(R.drawable.ic_next), "Next chapter")
        }
    }
}

@Composable
private fun TabletopControls(
    open: OpenChapter?, title: String, count: Int, turns: Channel<Turn>, jumps: Channel<Float>,
    onOpen: (Int, Position, Float) -> Unit, onBack: () -> Unit, onSheet: (ReaderSheet) -> Unit, modifier: Modifier,
) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "Back") }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ onSheet(ReaderSheet.CHAPTERS) }) { Icon(painterResource(R.drawable.ic_chapters), "Chapters") }
                IconButton({ onSheet(ReaderSheet.TEXT) }) { Icon(painterResource(R.drawable.ic_type), "Text settings") }
            }
            Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ turns.trySend(Turn.PREVIOUS) }, Modifier.weight(1f).fillMaxSize(), shape = MaterialTheme.shapes.large) {
                    Text("Previous page")
                }
                Button({ turns.trySend(Turn.NEXT) }, Modifier.weight(2f).fillMaxSize(), shape = MaterialTheme.shapes.large) {
                    Text("Next page")
                }
            }
            if (open?.blocks != null) ChapterSlider(open, count, onOpen, jumps, Modifier.widthIn(max = 640.dp).padding(bottom = 16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterSheet(chapters: List<Chapter>, current: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(state = rememberLazyListState((current - 3).coerceAtLeast(0))) {
            items(chapters, key = { it.number }) { chapter ->
                val here = chapter.number == current
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (here) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { onPick(chapter.number) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    Arrangement.spacedBy(16.dp),
                ) {
                    Text("${chapter.number}", Modifier.widthIn(min = 28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(chapter.title, Modifier.weight(1f), fontWeight = if (here) FontWeight.SemiBold else null)
                    if (chapter.read) ReadMark()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextSheet(prefs: ReaderPrefs, onPrefs: (ReaderPrefs) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TextSettings(prefs, onPrefs)
    }
}

@Composable
fun TextSettings(prefs: ReaderPrefs, onPrefs: (ReaderPrefs) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Stepper("Text size", "${prefs.textSize}", { onPrefs(prefs.copy(textSize = (prefs.textSize - 1).coerceAtLeast(12))) }) {
            onPrefs(prefs.copy(textSize = (prefs.textSize + 1).coerceAtMost(36)))
        }
        Stepper("Line spacing", "%.1f".format(prefs.lineSpacing), { onPrefs(prefs.copy(lineSpacing = (prefs.lineSpacing - 0.1f).coerceAtLeast(1.1f))) }) {
            onPrefs(prefs.copy(lineSpacing = (prefs.lineSpacing + 0.1f).coerceAtMost(2.2f)))
        }
        Stepper("Margins", "${prefs.margin}", { onPrefs(prefs.copy(margin = (prefs.margin - 4).coerceAtLeast(8))) }) {
            onPrefs(prefs.copy(margin = (prefs.margin + 4).coerceAtMost(64)))
        }
        Choice("Font", Typeface.entries, prefs.typeface, { it.label }) { onPrefs(prefs.copy(typeface = it)) }
        Choice("Paper", Paper.entries, prefs.paper, { it.label }) { onPrefs(prefs.copy(paper = it)) }
        Choice("Layout", listOf(true, false), prefs.paged, { if (it) "Pages" else "Scroll" }) { onPrefs(prefs.copy(paged = it)) }
        Toggle("Justify text", prefs.justified) { onPrefs(prefs.copy(justified = it)) }
        if (prefs.paged) Toggle("Two pages when unfolded", prefs.twoPages) { onPrefs(prefs.copy(twoPages = it)) }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(on, onCheckedChange = null)
    }
}

@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onLess) { Text("−") }
        Text(value, Modifier.widthIn(min = 48.dp), textAlign = TextAlign.Center)
        OutlinedButton(onMore) { Text("+") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, { onPick(it) }, { Text(name(it)) }) }
        }
    }
}
