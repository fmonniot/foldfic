package io.github.fmonniot.foldfic.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

sealed interface Block {
    data class Text(
        val text: AnnotatedString,
        val heading: Boolean = false,
        val centered: Boolean = false,
        /** How many quotes or lists this sits inside. */
        val indent: Int = 0,
    ) : Block

    data object Rule : Block
}

/** Turns a chapter's HTML into plain blocks of styled text that can be measured and paged. */
fun parseStoryText(html: String): List<Block> = StoryTextParser().parse(Jsoup.parseBodyFragment(html).body())

private class StoryTextParser {
    private data class Context(
        val style: SpanStyle = SpanStyle(),
        val heading: Boolean = false,
        val centered: Boolean = false,
        val indent: Int = 0,
        val preformatted: Boolean = false,
    )

    private val blocks = mutableListOf<Block>()
    private var line = AnnotatedString.Builder()
    private var lineContext = Context()
    private var lastChar = '\n'

    fun parse(body: Element): List<Block> {
        children(body, Context())
        flush()
        return blocks
    }

    private fun children(parent: Node, context: Context) = parent.childNodes().forEach { node(it, context) }

    private fun node(node: Node, context: Context) {
        when (node) {
            is TextNode -> text(node.wholeText, context)
            is Element -> element(node, context)
        }
    }

    private fun element(e: Element, context: Context) {
        when (val tag = e.normalName()) {
            "br" -> if (lastChar == '\n') flush() else append("\n", context)
            "hr" -> {
                flush()
                blocks += Block.Rule
            }
            "img" -> {
                val label = e.attr("alt").trim()
                text(if (label.isEmpty()) "[Image]" else "[Image: $label]", context.styled(SpanStyle(fontStyle = FontStyle.Italic)))
            }
            "script", "style", "rt", "rp" -> Unit
            in blockTags -> {
                flush()
                val centered = when {
                    tag == "center" || e.attr("align").equals("center", true) -> true
                    "text-align" in e.attr("style") -> Regex("""text-align:\s*center""") in e.attr("style")
                    else -> context.centered
                }
                val inner = context.copy(
                    heading = context.heading || tag in headingTags,
                    centered = centered,
                    indent = context.indent + if (tag in indentTags) 1 else 0,
                    preformatted = context.preformatted || tag == "pre",
                )
                if (tag == "li") {
                    val position = e.elementSiblingIndex() + 1
                    append(if (e.parent()?.normalName() == "ol") "$position. " else "• ", inner)
                }
                children(e, inner)
                flush()
            }
            else -> {
                // Table cells sit side by side, so they need a gap once the table is flattened.
                if ((tag == "td" || tag == "th") && lastChar != '\n') text(" ", context)
                children(e, inlineStyles[tag]?.let { context.styled(it) } ?: context)
            }
        }
    }

    private fun Context.styled(extra: SpanStyle) = copy(style = style.merge(extra))

    private fun text(raw: String, context: Context) {
        if (context.preformatted) return append(raw, context)
        val collapsed = raw.replace(collapsible, " ")
        append(if (lastChar == ' ' || lastChar == '\n') collapsed.removePrefix(" ") else collapsed, context)
    }

    private fun append(text: String, context: Context) {
        if (text.isEmpty()) return
        if (line.length == 0) lineContext = context
        line.pushStyle(context.style)
        line.append(text)
        line.pop()
        lastChar = text.last()
    }

    private fun flush() {
        val text = line.toAnnotatedString()
        val end = text.text.indexOfLast { !it.isWhitespace() } + 1
        // Authors space scenes with empty paragraphs. The layout already spaces blocks, so drop them.
        if (end > 0) {
            blocks += Block.Text(
                text.subSequence(0, end), lineContext.heading, lineContext.centered, lineContext.indent,
            )
        }
        line = AnnotatedString.Builder()
        lastChar = '\n'
    }

    private companion object {
        val collapsible = Regex("""[ \t\r\n\u000C]+""")
        val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")
        val indentTags = setOf("blockquote", "ul", "ol", "dd")
        val blockTags = headingTags + indentTags + setOf(
            "p", "div", "center", "li", "pre", "table", "tr", "dl", "dt", "details", "summary",
            "figure", "figcaption", "section", "article", "address", "caption",
        )
        val inlineStyles = buildMap {
            val italic = SpanStyle(fontStyle = FontStyle.Italic)
            val bold = SpanStyle(fontWeight = FontWeight.Bold)
            val struck = SpanStyle(textDecoration = TextDecoration.LineThrough)
            listOf("em", "i", "cite", "dfn", "var").forEach { put(it, italic) }
            listOf("strong", "b", "th").forEach { put(it, bold) }
            listOf("s", "strike", "del").forEach { put(it, struck) }
            listOf("u", "ins").forEach { put(it, SpanStyle(textDecoration = TextDecoration.Underline)) }
            put("sup", SpanStyle(baselineShift = BaselineShift.Superscript))
            put("sub", SpanStyle(baselineShift = BaselineShift.Subscript))
        }
    }
}
