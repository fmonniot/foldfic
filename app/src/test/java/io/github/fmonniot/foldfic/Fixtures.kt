package io.github.fmonniot.foldfic

/** Shaped like the pages AO3's own templates produce (otwcode/otwarchive). The text is invented. */
fun ao3Page(chapters: List<Pair<String, String>>, planned: String = "?") = """
<html><head><title>The Long Way Home</title></head><body>
<div class="work">
<dl class="work meta group">
  <dt class="rating tags">Rating:</dt><dd class="rating tags"><ul class="commas"><li><a class="tag" href="#">General Audiences</a></li></ul></dd>
  <dt class="warning tags">Archive Warning:</dt><dd class="warning tags"><ul class="commas"><li><a class="tag" href="#">No Archive Warnings Apply</a></li></ul></dd>
  <dt class="fandom tags">Fandoms:</dt><dd class="fandom tags"><ul class="commas"><li><a class="tag" href="#">Star Voyagers</a></li><li><a class="tag" href="#">Tidewatch</a></li></ul></dd>
  <dt class="freeform tags">Additional Tags:</dt><dd class="freeform tags"><ul class="commas"><li><a class="tag" href="#">Slow Burn</a></li></ul></dd>
  <dd class="stats"><dl class="stats"><dt class="words">Words:</dt><dd class="words">12,345</dd><dt class="chapters">Chapters:</dt><dd class="chapters">${chapters.size}/$planned</dd></dl></dd>
</dl>
<div id="workskin">
  <div class="preface group">
    <h2 class="title heading">The Long Way Home</h2>
    <h3 class="byline heading"><a rel="author" href="#">marlowe</a></h3>
    <div class="summary module"><h3 class="heading">Summary:</h3><blockquote class="userstuff"><p>First line.</p><p>Second line.</p></blockquote></div>
    <div class="notes module"><h3 class="heading">Notes:</h3><blockquote class="userstuff"><p>Thanks for reading.</p></blockquote></div>
  </div>
  <div id="chapters" role="article">
  ${
    if (chapters.size == 1 && planned == "1") {
        """<h3 class="landmark heading" id="work">Work Text:</h3><div class="userstuff">${chapters[0].second}</div>"""
    } else {
        chapters.mapIndexed { i, (title, text) ->
            """<div class="chapter" id="chapter-${i + 1}">
            <div class="chapter preface group"><h3 class="title"><a href="#">Chapter ${i + 1}</a>${if (title.isEmpty()) "" else ": $title"}</h3>
              <div id="notes" class="notes module"><h3 class="heading">Notes:</h3><blockquote class="userstuff"><p>Note $i</p></blockquote></div></div>
            <div class="userstuff module" role="article"><h3 class="landmark heading" id="work">Chapter Text</h3>$text</div>
            </div>"""
        }.joinToString("\n")
    }
}
  </div>
</div></div></body></html>"""

/** Shaped after the selectors FanFicFare relies on for fanfiction.net. The text is invented. */
fun ffnPage(chapter: Int, titles: List<String>, text: String = "<p>Text of chapter $chapter.</p>", complete: Boolean = false) = """
<html><head><title>Harbour Lights</title></head><body>
<div id="pre_story_links"><span><a class="xcontrast_txt" href="/book/">Books</a><a class="xcontrast_txt" href="/book/Tidewatch/">Tidewatch</a></span></div>
<div id="content_wrapper_inner"><div id="profile_top">
<b class="xcontrast_txt">Harbour Lights</b> By: <a class="xcontrast_txt" href="/u/42/penny">penny</a>
<div style="margin-top:2px" class="xcontrast_txt">A keeper waits for a ship.</div>
<span class="xgray xcontrast_txt">Rated: <a href="https://www.fictionratings.com/">Fiction T</a> - English - Hurt/Comfort/Adventure - [Ann, Bo] Cy - Chapters: ${titles.size} - Words: 9,876 - Reviews: 3${if (complete) " - Status: Complete" else ""} - id: 77</span>
</div>
${if (titles.size > 1) titles.mapIndexed { i, t -> "<option value=${i + 1}>${i + 1}. $t" }.joinToString("", "<SELECT id=chap_select name=chapter>", "</select>") else ""}
<div id="storytextp"><div id="storytext">$text<div class="google-auto-placed">ad</div></div></div>
</div></body></html>"""

const val HUMAN_CHECK = """<html><head><title>Just a moment...</title></head><body><div id="challenge-stage"></div></body></html>"""
