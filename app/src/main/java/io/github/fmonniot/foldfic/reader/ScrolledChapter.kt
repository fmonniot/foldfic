package io.github.fmonniot.foldfic.reader

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fmonniot.foldfic.ui.PaperColors
import kotlinx.coroutines.channels.ReceiveChannel

/** A chapter as one long column, kept to a readable width on the inner screen. */
@Composable
fun ScrolledChapter(
    chapter: OpenChapter,
    blocks: List<Block>,
    prefs: ReaderPrefs,
    colors: PaperColors,
    hasNext: Boolean,
    turns: ReceiveChannel<Turn>,
    jumps: ReceiveChannel<Float>,
    onMoved: (Position, Float) -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = remember(chapter) {
        LazyListState(chapter.position.value.block.coerceIn(0, blocks.size))
    }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.canScrollForward }.collect { (first, more) ->
            // Before the first layout there is nothing to scroll, which is not the same as the end.
            if (list.layoutInfo.totalItemsCount == 0) return@collect
            val kept = chapter.position.value
            val position = if (kept.block == first) kept else Position(first, 0)
            onMoved(position, if (more) first.toFloat() / blocks.size.coerceAtLeast(1) else 1f)
        }
    }
    LaunchedEffect(list) {
        for (turn in turns) {
            val step = list.layoutInfo.viewportSize.height * 0.85f
            list.animateScrollBy(if (turn == Turn.NEXT) step else -step)
        }
    }
    LaunchedEffect(list) {
        for (fraction in jumps) list.scrollToItem((fraction * blocks.size).toInt().coerceIn(0, blocks.size))
    }

    Box(modifier, Alignment.TopCenter) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            itemsIndexed(blocks) { _, block ->
                val gap = (prefs.textSize * prefs.lineSpacing * 0.25f).dp
                Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(vertical = gap)) {
                    when (block) {
                        Block.Rule -> HorizontalDivider(
                            Modifier.align(Alignment.Center).fillMaxWidth(0.24f).padding(vertical = 12.dp),
                            color = colors.faint,
                        )
                        is Block.Text -> Text(
                            block.text,
                            Modifier.fillMaxWidth().padding(start = (20 * block.indent.coerceAtMost(3)).dp),
                            color = colors.ink,
                            style = prefs.textStyle(block),
                        )
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), Alignment.Center) {
                    if (hasNext) {
                        OutlinedButton(onNextChapter) { Text("Next chapter") }
                    } else {
                        Text("The end", color = colors.faint)
                    }
                }
            }
        }
    }
}
