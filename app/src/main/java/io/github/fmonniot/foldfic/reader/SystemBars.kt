package io.github.fmonniot.foldfic.reader

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

fun WindowInsets.onlyTopAndSides() = only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
fun WindowInsets.onlyBottomAndSides() = only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

/**
 * Decides whether the clock, battery and navigation icons are drawn light or dark.
 *
 * Android asks again on every configuration change, which includes folding the phone. The answer
 * therefore has to come from here each time. Setting the icons directly would last only until the
 * next fold.
 */
class SystemBarIcons(private val activity: ComponentActivity) {
    /** Whether the reader's paper is dark, or null outside the reader, where the system theme decides. */
    var darkPaper: Boolean? = null
        set(value) {
            field = value
            apply()
        }

    fun apply() = activity.enableEdgeToEdge(
        SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, ::onDark),
        SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, ::onDark),
    )

    private fun onDark(resources: Resources): Boolean =
        darkPaper ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
}

val LocalSystemBarIcons = staticCompositionLocalOf<SystemBarIcons?> { null }

/** Hides the system bars while reading and puts them back on the way out. */
@Composable
fun SystemBars(visible: Boolean, darkPaper: Boolean) {
    val icons = LocalSystemBarIcons.current
    DisposableEffect(icons, darkPaper) {
        icons?.darkPaper = darkPaper
        onDispose { icons?.darkPaper = null }
    }
    val window = LocalActivity.current?.window ?: return
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    LaunchedEffect(visible) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) { onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) } }
}
