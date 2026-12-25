package io.github.fmonniot.foldfic.reader

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

fun WindowInsets.onlyTopAndSides() = only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
fun WindowInsets.onlyBottomAndSides() = only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

/** Hides the system bars while reading and puts them back on the way out. */
@Composable
fun SystemBars(visible: Boolean, darkPaper: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    LaunchedEffect(visible) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(darkPaper) {
        val before = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = !darkPaper
        controller.isAppearanceLightNavigationBars = !darkPaper
        onDispose {
            controller.isAppearanceLightStatusBars = before
            controller.isAppearanceLightNavigationBars = before
        }
    }
    DisposableEffect(Unit) { onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) } }
}
