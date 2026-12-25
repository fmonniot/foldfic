package io.github.fmonniot.foldfic.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

/** How the phone is being held, as far as it affects layout. */
sealed interface Posture {
    data object Flat : Posture

    /** Half open with the fold running top to bottom. */
    data object Book : Posture

    /** Half open with the fold running side to side. [top] is the height above the fold. */
    data class Tabletop(val top: Dp) : Posture
}

fun postureOf(fold: FoldingFeature?, density: Density): Posture = when {
    fold == null || fold.state != FoldingFeature.State.HALF_OPENED -> Posture.Flat
    fold.orientation == FoldingFeature.Orientation.VERTICAL -> Posture.Book
    else -> Posture.Tabletop(with(density) { fold.bounds.top.toDp() })
}

@Composable
fun rememberPosture(activity: Activity): Posture {
    val density = LocalDensity.current
    val folds = remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity)
            .map { info -> info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull() }
    }
    val fold by folds.collectAsState(null)
    return postureOf(fold, density)
}
