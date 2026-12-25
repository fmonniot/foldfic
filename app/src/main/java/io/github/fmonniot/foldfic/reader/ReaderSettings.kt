package io.github.fmonniot.foldfic.reader

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Paper(val label: String) { AUTO("Auto"), LIGHT("Light"), SEPIA("Sepia"), DARK("Dark"), BLACK("Black") }

enum class Typeface(val label: String) { SERIF("Serif"), SANS("Sans") }

data class ReaderPrefs(
    val textSize: Int = 18,
    val lineSpacing: Float = 1.5f,
    val margin: Int = 24,
    val typeface: Typeface = Typeface.SERIF,
    /** Stretch lines so both edges of the text are straight. */
    val justified: Boolean = false,
    val paper: Paper = Paper.AUTO,
    val paged: Boolean = true,
    /** Show two pages side by side when the screen is wide enough. */
    val twoPages: Boolean = true,
)

class ReaderSettings(private val store: SharedPreferences) {
    private val state = MutableStateFlow(load())
    val prefs: StateFlow<ReaderPrefs> = state

    fun update(prefs: ReaderPrefs) {
        state.value = prefs
        store.edit {
            putInt("textSize", prefs.textSize)
            putFloat("lineSpacing", prefs.lineSpacing)
            putInt("margin", prefs.margin)
            putString("typeface", prefs.typeface.name)
            putBoolean("justified", prefs.justified)
            putString("paper", prefs.paper.name)
            putBoolean("paged", prefs.paged)
            putBoolean("twoPages", prefs.twoPages)
        }
    }

    private fun load(): ReaderPrefs {
        val d = ReaderPrefs()
        return ReaderPrefs(
            textSize = store.getInt("textSize", d.textSize),
            lineSpacing = store.getFloat("lineSpacing", d.lineSpacing),
            margin = store.getInt("margin", d.margin),
            typeface = Typeface.entries.find { it.name == store.getString("typeface", null) } ?: d.typeface,
            justified = store.getBoolean("justified", d.justified),
            paper = Paper.entries.find { it.name == store.getString("paper", null) } ?: d.paper,
            paged = store.getBoolean("paged", d.paged),
            twoPages = store.getBoolean("twoPages", d.twoPages),
        )
    }
}
