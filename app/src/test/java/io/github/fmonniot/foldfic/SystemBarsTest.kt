package io.github.fmonniot.foldfic

import android.app.Application
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import io.github.fmonniot.foldfic.reader.LocalSystemBarIcons
import io.github.fmonniot.foldfic.reader.Paper
import io.github.fmonniot.foldfic.reader.SystemBarIcons
import io.github.fmonniot.foldfic.reader.SystemBars
import io.github.fmonniot.foldfic.ui.colors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SystemBarsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun expectDarkIcons(expected: Boolean, moment: String) {
        compose.waitForIdle()
        val window = compose.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals("status bar, $moment", expected, bars.isAppearanceLightStatusBars)
        assertEquals("navigation bar, $moment", expected, bars.isAppearanceLightNavigationBars)
    }

    /** Folding, rotating and theme changes all reach the window this way. */
    private fun changeConfiguration() = compose.runOnUiThread {
        val decor = compose.activity.window.decorView
        decor.dispatchConfigurationChanged(Configuration(decor.resources.configuration))
    }

    private fun checkEveryPaper(systemDark: Boolean) {
        val icons = SystemBarIcons(compose.activity)
        var paper by mutableStateOf<Paper?>(null)
        compose.runOnUiThread { icons.apply() }
        compose.setContent {
            CompositionLocalProvider(LocalSystemBarIcons provides icons) {
                paper?.let { SystemBars(visible = true, darkPaper = it.colors(isSystemInDarkTheme()).dark) }
            }
        }
        expectDarkIcons(!systemDark, "library")
        Paper.entries.forEach {
            val dark = it.colors(systemDark).dark
            paper = it
            expectDarkIcons(!dark, "$it")
            changeConfiguration()
            expectDarkIcons(!dark, "$it after folding")
        }
        paper = null
        expectDarkIcons(!systemDark, "back in the library")
        changeConfiguration()
        expectDarkIcons(!systemDark, "library after folding")
    }

    @Test @Config(qualifiers = "notnight")
    fun iconsStandOutWhenThePhoneIsLight() = checkEveryPaper(systemDark = false)

    @Test @Config(qualifiers = "night")
    fun iconsStandOutWhenThePhoneIsDark() = checkEveryPaper(systemDark = true)
}
