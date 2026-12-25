package io.github.fmonniot.foldfic.site

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

data class StoryMeta(
    val title: String,
    val author: String,
    val fandom: String,
    val summary: String,
    val tags: List<String>,
    val rating: String,
    val words: Int,
    val complete: Boolean,
)

/** What one loaded page told us: always the full chapter list, and the text of some of the chapters. */
data class StoryPage(
    val meta: StoryMeta,
    val chapterTitles: List<String>,
    /** Chapter number (from 1) to its HTML. */
    val chapters: Map<Int, String>,
)

sealed interface PageResult {
    data class Story(val page: StoryPage) : PageResult

    /** The site is asking the visitor to prove they are a person. Only the reader can answer that. */
    data object HumanCheck : PageResult
    data object SignInRequired : PageResult
    data object Missing : PageResult
    data object Unrecognised : PageResult
}

fun parsePage(ref: StoryRef, chapter: Int, html: String): PageResult {
    val doc = Jsoup.parse(html, ref.pageUrl(chapter))
    val page = when (ref.site) {
        Site.AO3 -> parseAo3(doc)
        Site.FFN -> parseFfn(doc, chapter)
    }
    if (page != null) return PageResult.Story(page)
    val text = doc.text()
    return when {
        // Checked after the story itself, because normal pages can also embed the check's script.
        isHumanCheck(doc) -> PageResult.HumanCheck
        signInMarkers.any { it in text } -> PageResult.SignInRequired
        missingMarkers.any { it in text } -> PageResult.Missing
        else -> PageResult.Unrecognised
    }
}

private val signInMarkers = listOf(
    "This work is only available to registered users of the Archive",
    "please log in",
)

private val missingMarkers = listOf(
    "Error 404",
    "couldn't find the work you were looking for",
    "Story Not Found",
    "Unable to locate story",
    "Chapter not found",
)

private fun isHumanCheck(doc: Document): Boolean =
    doc.title().startsWith("Just a moment") ||
        doc.title().startsWith("Attention Required") ||
        doc.selectFirst("#challenge-form, #challenge-running, #challenge-stage, script[src*=/cdn-cgi/challenge-platform/]") != null

private fun parseAo3(doc: Document): StoryPage? {
    val work = doc.selectFirst("#workskin") ?: return null
    val meta = doc.selectFirst("dl.work.meta") ?: return null
    val preface = work.selectFirst("> .preface")

    fun tags(type: String) = meta.select("dd.$type.tags a.tag").map { it.text() }
    val (posted, planned) = meta.selectFirst("dl.stats dd.chapters")?.text().orEmpty()
        .split("/").map { it.replace(",", "").trim() }
        .let { it.getOrElse(0) { "1" } to it.getOrElse(1) { "?" } }

    val title = preface?.selectFirst("h2.title")?.text().orEmpty()
    val sections = work.select("#chapters > .chapter")
    val titles: List<String>
    val texts: List<String>
    if (sections.isEmpty()) {
        val body = work.selectFirst("#chapters > .userstuff") ?: return null
        titles = listOf(title)
        texts = listOf(chapterHtml(body))
    } else {
        // "Chapter 3: Name" reads better as just "Name"; unnamed chapters keep "Chapter 3".
        titles = sections.map { s ->
            val heading = s.selectFirst("> .preface h3.title")?.text().orEmpty()
            heading.substringAfter(": ", heading).trim()
        }
        texts = sections.map { s ->
            val body = s.selectFirst("> .userstuff") ?: return null
            withNotes(
                before = s.selectFirst("> .preface > .notes > blockquote.userstuff"),
                body = body,
                after = s.selectFirst("> .preface > .end.notes > blockquote.userstuff"),
            )
        }
    }
    val workNotes = preface?.selectFirst("> .notes > blockquote.userstuff")
    val endNotes = work.selectFirst("#work_endnotes blockquote.userstuff")
    val chapters = texts.mapIndexed { i, text ->
        i + 1 to buildString {
            if (i == 0 && workNotes != null) append(noteHtml("Author's notes", workNotes)).append("<hr>")
            append(text)
            if (i == texts.lastIndex && endNotes != null) append("<hr>").append(noteHtml("End notes", endNotes))
        }
    }.toMap()

    return StoryPage(
        meta = StoryMeta(
            title = title,
            author = preface?.selectFirst("h3.byline")?.text().orEmpty(),
            fandom = tags("fandom").joinToString(", "),
            summary = preface?.selectFirst(".summary blockquote.userstuff")?.paragraphs().orEmpty(),
            tags = tags("warning") + tags("relationship") + tags("character") + tags("freeform"),
            rating = tags("rating").joinToString(", "),
            words = meta.selectFirst("dl.stats dd.words")?.text().toCount(),
            complete = posted == planned,
        ),
        chapterTitles = titles,
        chapters = chapters,
    )
}

private fun withNotes(before: Element?, body: Element, after: Element?) = buildString {
    if (before != null) append(noteHtml("Chapter notes", before)).append("<hr>")
    append(chapterHtml(body))
    if (after != null) append("<hr>").append(noteHtml("End notes", after))
}

private fun noteHtml(label: String, note: Element) = "<h4>$label</h4>${note.html()}"

private fun chapterHtml(body: Element): String {
    body.select("h3.landmark, script, style, iframe, ins, .google-auto-placed").remove()
    return body.html()
}

private val ffnLanguageFirst = Regex("""^Rated: .+? - """)

private fun parseFfn(doc: Document, chapter: Int): StoryPage? {
    // The desktop page uses #storytext, the mobile page #storycontent.
    val body = doc.selectFirst("#storytext, #storytextp, #storycontent") ?: return null
    val profile = doc.selectFirst("#profile_top")
    val head = profile ?: doc.selectFirst("#content") ?: return null

    val details = head.selectFirst("span.xgray")?.text() ?: head.text()
    val options = doc.selectFirst("select[name=chapter], #chap_select")?.select("option").orEmpty()
    val lastLinked = doc.select("a[href^=/s/]").mapNotNull {
        Regex("""^/s/\d+/(\d+)/""").find(it.attr("href"))?.groupValues?.get(1)?.toInt()
    }.maxOrNull() ?: 1
    val count = options.size.takeIf { it > 0 }
        ?: Regex("""Chapters: ([\d,]+)""").find(details)?.groupValues?.get(1)?.toCount()
        ?: maxOf(lastLinked, chapter)
    // Options read "3. The Third One".
    val titles = options.map { it.text().replace(Regex("""^\d+\.\s*"""), "") }
        .ifEmpty { List(count) { "Chapter ${it + 1}" } }

    val categories = doc.select("#pre_story_links a").map { it.text() }
    val facets = details.replace(ffnLanguageFirst, "").replace("Hurt/Comfort", "Hurt-Comfort").split(" - ").drop(1)
        .takeWhile { ':' !in it }
        .flatMap { it.split("/", ", ") }
        .map { it.trim(' ', '[', ']').replace("Hurt-Comfort", "Hurt/Comfort") }
        .filter { it.isNotEmpty() }

    return StoryPage(
        meta = StoryMeta(
            title = head.selectFirst("b")?.text().orEmpty(),
            author = head.selectFirst("a[href^=/u/]")?.text().orEmpty(),
            fandom = categories.lastOrNull().orEmpty().removeSuffix(" Crossover").replace(" + ", ", "),
            summary = profile?.selectFirst("div.xcontrast_txt")?.text().orEmpty(),
            tags = if (profile != null) facets else emptyList(),
            rating = Regex("""Rated: (?:Fiction )?(\S+)""").find(details)?.groupValues?.get(1).orEmpty(),
            words = Regex("""Words: ([\d,]+)""").find(details)?.groupValues?.get(1).toCount(),
            complete = "Complete" in details,
        ),
        chapterTitles = titles,
        chapters = mapOf(chapter to chapterHtml(body)),
    )
}

private fun Element.paragraphs(): String =
    select("p").map { it.text() }.filter { it.isNotBlank() }.joinToString("\n\n").ifEmpty { text() }

private fun String?.toCount(): Int = this?.replace(",", "")?.trim()?.toIntOrNull() ?: 0
