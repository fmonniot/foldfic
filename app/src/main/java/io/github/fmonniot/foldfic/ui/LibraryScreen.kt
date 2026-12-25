package io.github.fmonniot.foldfic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fmonniot.foldfic.R
import io.github.fmonniot.foldfic.data.Chapter
import io.github.fmonniot.foldfic.data.SaveState
import io.github.fmonniot.foldfic.data.Story

enum class Shelf(val label: String) {
    ALL("All"), READING("Reading"), UNREAD("Unread"), FINISHED("Finished"), UPDATED("New chapters");

    fun holds(story: Story) = when (this) {
        ALL -> true
        READING -> story.lastReadAt != null && !story.finished
        UNREAD -> story.lastReadAt == null
        FINISHED -> story.finished
        UPDATED -> story.newChapters > 0
    }
}

enum class SortBy(val label: String, val order: Comparator<Story>) {
    RECENT("Recently read or added", compareByDescending { it.lastReadAt ?: it.addedAt }),
    TITLE("Title", compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }),
    AUTHOR("Author", compareBy(String.CASE_INSENSITIVE_ORDER) { it.author }),
    FANDOM("Fandom", compareBy(String.CASE_INSENSITIVE_ORDER) { it.fandom }),
    LENGTH("Longest", compareByDescending { it.words }),
}

/** Every word typed has to appear somewhere in the story's details. */
fun Story.matches(query: String): Boolean {
    val text = "$title $author $fandom $summary $tags"
    return query.split(" ").filter { it.isNotBlank() }.all { text.contains(it, ignoreCase = true) }
}

class LibraryActions(
    val onRead: (Story, Int?) -> Unit,
    val onUpdate: (Story) -> Unit,
    val onUpdateAll: (List<Story>) -> Unit,
    val onOpenSite: (Story) -> Unit,
    val onDelete: (Story) -> Unit,
    val onBrowse: () -> Unit,
)

@Composable
fun LibraryScreen(
    stories: List<Story>?,
    selected: Story?,
    chapters: List<Chapter>,
    onSelect: (Story?) -> Unit,
    actions: LibraryActions,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPanes = maxWidth >= 600.dp
        if (twoPanes) {
            Row {
                StoryList(stories, selected?.id, onSelect, actions, Modifier.width((this@BoxWithConstraints.maxWidth * 0.44f).coerceIn(280.dp, 400.dp)))
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (selected != null) {
                        StoryDetail(selected, chapters, actions, onBack = null)
                    } else if (!stories.isNullOrEmpty()) {
                        Text("Pick a story to see its chapters", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (selected != null) {
            BackHandler { onSelect(null) }
            StoryDetail(selected, chapters, actions, onBack = { onSelect(null) })
        } else {
            StoryList(stories, null, onSelect, actions, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun StoryList(stories: List<Story>?, selectedId: Long?, onSelect: (Story) -> Unit, actions: LibraryActions, modifier: Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var shelf by rememberSaveable { mutableStateOf(Shelf.ALL) }
    var sort by rememberSaveable { mutableStateOf(SortBy.RECENT) }

    Column(modifier) {
        // Null means the library is still loading, which should not look like an empty one.
        if (stories == null) return@Column
        if (stories.isEmpty()) {
            EmptyLibrary(actions.onBrowse)
            return@Column
        }
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f),
                placeholder = { Text("Title, author, fandom, tag", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                trailingIcon = if (query.isEmpty()) null else {
                    { IconButton({ query = "" }) { Icon(painterResource(R.drawable.ic_close), "Clear search") } }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            ListMenu(sort, { sort = it }) { actions.onUpdateAll(stories.filter { !it.complete || it.state != SaveState.SAVED }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            Shelf.entries.forEach { FilterChip(it == shelf, { shelf = it }, { Text(it.label) }) }
        }
        val shown = remember(stories, query, shelf, sort) {
            stories.filter { shelf.holds(it) && it.matches(query) }.sortedWith(sort.order)
        }
        if (shown.isEmpty()) {
            Text("No saved stories match.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(shown, key = { it.id }) { story ->
                StoryRow(story, story.id == selectedId) { onSelect(story) }
            }
        }
    }
}

@Composable
private fun ListMenu(sort: SortBy, onSort: (SortBy) -> Unit, onUpdateAll: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(painterResource(R.drawable.ic_sort), "Sort and update") }
        DropdownMenu(open, { open = false }) {
            SortBy.entries.forEach {
                DropdownMenuItem(
                    { Text(it.label, color = if (it == sort) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                    { onSort(it); open = false },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                { Text("Check unfinished stories for updates") },
                { onUpdateAll(); open = false },
                leadingIcon = { Icon(painterResource(R.drawable.ic_refresh), null) },
            )
        }
    }
}

@Composable
private fun EmptyLibrary(onBrowse: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Nothing saved yet", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Find a story on AO3 or FanFiction.net and tap Save. You can also share a story link to Foldfic from any app.",
            Modifier.widthIn(max = 360.dp).padding(vertical = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onBrowse) { Text("Find a story") }
    }
}

/** Books from the same fandom share a spine colour, so a shelf can be scanned by eye. */
@Composable
private fun spineColor(fandom: String): Color {
    val hue = Math.floorMod(fandom.hashCode(), 24) * 15f
    val dark = MaterialTheme.colorScheme.surface.red < 0.5f
    return Color.hsl(hue, 0.42f, if (dark) 0.58f else 0.42f)
}

@Composable
private fun StoryRow(story: Story, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) scheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(spineColor(story.fandom)))
        Column(Modifier.padding(start = 14.dp).weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(story.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val byline = listOf(story.author, story.fandom).filter { it.isNotEmpty() }.joinToString(" · ")
            if (byline.isNotEmpty()) {
                Text(byline, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                story.statusLine(),
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    story.state == SaveState.FAILED || story.state == SaveState.NEEDS_CHECK -> scheme.error
                    story.newChapters > 0 -> scheme.tertiary
                    else -> scheme.onSurfaceVariant
                },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (story.lastReadAt != null && !story.finished) {
                LinearProgressIndicator({ story.progress }, Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp), trackColor = scheme.outlineVariant, drawStopIndicator = {})
            }
        }
    }
}

fun Story.statusLine(): String = when (state) {
    SaveState.QUEUED -> "Waiting to save"
    SaveState.SAVING -> if (chapterCount == 0) "Saving" else "Saving chapter ${(savedChapters + 1).coerceAtMost(chapterCount)} of $chapterCount"
    SaveState.NEEDS_CHECK -> "Needs you to pass a check"
    SaveState.FAILED -> if (readable && savedChapters < chapterCount) "Saved $savedChapters of $chapterCount chapters" else "Not saved"
    SaveState.SAVED -> when {
        newChapters == 1 -> "1 new chapter"
        newChapters > 1 -> "$newChapters new chapters"
        finished -> "Finished · ${size()}"
        lastReadAt != null -> "Chapter $chapter of $chapterCount · ${(progress * 100).toInt()}%"
        else -> size()
    }
}

private fun Story.size(): String = listOfNotNull(
    if (chapterCount == 1) "1 chapter" else "$chapterCount chapters",
    "%,d words".format(words).takeIf { words > 0 },
).joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryDetail(story: Story, chapters: List<Chapter>, actions: LibraryActions, onBack: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    var confirmDelete by remember(story.id) { mutableStateOf(false) }
    val busy = story.state == SaveState.QUEUED || story.state == SaveState.SAVING

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
                if (onBack != null) {
                    IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "Back to library") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(story.title, style = MaterialTheme.typography.headlineSmall)
                    if (story.author.isNotEmpty()) Text("by ${story.author}")
                    if (story.fandom.isNotEmpty()) Text(story.fandom, color = scheme.onSurfaceVariant)
                    val facts = listOf(
                        story.site.label, story.rating, story.size().takeIf { story.chapterCount > 0 }.orEmpty(),
                        if (story.chapterCount == 0) "" else if (story.complete) "Complete" else "In progress",
                    ).filter { it.isNotEmpty() }
                    Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }

                if (busy) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(story.statusLine(), style = MaterialTheme.typography.labelLarge)
                        if (story.chapterCount == 0 || story.state == SaveState.QUEUED) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator({ story.savedChapters / story.chapterCount.toFloat() }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                        }
                    }
                }
                story.message?.let { Problem(story, it, actions) }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (story.readable) {
                        Button({ actions.onRead(story, null) }) {
                            Text(if (story.lastReadAt == null) "Read" else if (story.finished) "Read again" else "Continue")
                        }
                    }
                    OutlinedButton({ actions.onUpdate(story) }, enabled = !busy) { Text(if (story.message != null) "Save again" else "Update") }
                    IconButton({ actions.onOpenSite(story) }) { Icon(painterResource(R.drawable.ic_open), "Open on ${story.site.label}") }
                    IconButton({ confirmDelete = true }) { Icon(painterResource(R.drawable.ic_delete), "Delete from library") }
                }
                if (story.summary.isNotEmpty()) Text(story.summary)
                if (story.tagList.isNotEmpty()) Tags(story.tagList)
            }
        }
        items(chapters, key = { it.number }) { chapter ->
            val current = story.lastReadAt != null && !story.finished && chapter.number == story.chapter
            Row(
                Modifier.fillMaxWidth().clickable(enabled = story.readable) { actions.onRead(story, chapter.number) }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                Text("${chapter.number}", Modifier.widthIn(min = 28.dp), color = scheme.onSurfaceVariant)
                Text(
                    chapter.title,
                    Modifier.weight(1f),
                    color = when {
                        current -> scheme.primary
                        chapter.read -> scheme.onSurfaceVariant
                        else -> scheme.onSurface
                    },
                )
                if (current) Text("Reading", color = scheme.primary, style = MaterialTheme.typography.labelMedium)
                if (chapter.read) ReadMark()
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this story?") },
            text = { Text("\"${story.title}\" and your place in it will be removed from this phone.") },
            confirmButton = { TextButton({ confirmDelete = false; actions.onDelete(story) }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
        )
    }
}

/** The tick shown on chapters that have been read to the end. */
@Composable
fun ReadMark() {
    Icon(painterResource(R.drawable.ic_check), "Read", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Problem(story: Story, message: String, actions: LibraryActions) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.errorContainer, contentColor = scheme.onErrorContainer, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(message)
            if (story.state == SaveState.NEEDS_CHECK) {
                TextButton({ actions.onOpenSite(story) }) { Text("Open the page", color = scheme.onErrorContainer) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(tags: List<String>) {
    var all by remember(tags) { mutableStateOf(false) }
    val shown = if (all) tags else tags.take(8)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(6.dp)) {
                Text(it, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (tags.size > shown.size) {
            Text(
                "Show ${tags.size - shown.size} more",
                Modifier.clickable { all = true }.padding(horizontal = 8.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
