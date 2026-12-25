package io.github.fmonniot.foldfic.site

import java.net.URI
import java.net.URLEncoder

enum class Site(val label: String, val home: String, private val hosts: Set<String>) {
    AO3(
        label = "AO3",
        home = "https://archiveofourown.org/",
        hosts = setOf("archiveofourown.org", "ao3.org", "archiveofourown.com", "archiveofourown.net"),
    ),
    FFN(
        label = "FanFiction.net",
        home = "https://www.fanfiction.net/",
        hosts = setOf("fanfiction.net"),
    );

    fun searchUrl(query: String): String {
        val q = URLEncoder.encode(query, "UTF-8")
        return when (this) {
            AO3 -> "https://archiveofourown.org/works/search?work_search%5Bquery%5D=$q"
            FFN -> "https://www.fanfiction.net/search/?ready=1&type=story&keywords=$q"
        }
    }

    private fun owns(host: String) = hosts.any { host == it || host.endsWith(".$it") }

    companion object {
        fun ofUrl(url: String): Site? {
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            if (uri.scheme != "https" && uri.scheme != "http") return null
            val host = uri.host?.lowercase() ?: return null
            return entries.firstOrNull { it.owns(host) }
        }
    }
}

/** A story on one of the supported sites, independent of which chapter a link pointed at. */
data class StoryRef(val site: Site, val siteId: String) {

    /** The page to load for [chapter]. AO3 serves the entire work at once, so it ignores the chapter. */
    fun pageUrl(chapter: Int = 1): String = when (site) {
        Site.AO3 -> "https://archiveofourown.org/works/$siteId?view_adult=true&view_full_work=true"
        Site.FFN -> "https://www.fanfiction.net/s/$siteId/$chapter/"
    }

    companion object {
        private val ao3Path = Regex("""^(?:/collections/[^/]+)?/works/(\d+)(?:/.*)?$""")
        private val ffnPath = Regex("""^/s/(\d+)(?:/.*)?$""")
        private val link = Regex("""https?://\S+""")

        fun fromUrl(url: String): StoryRef? {
            val site = Site.ofUrl(url) ?: return null
            val path = runCatching { URI(url).path }.getOrNull() ?: return null
            val pattern = if (site == Site.AO3) ao3Path else ffnPath
            return pattern.find(path)?.let { StoryRef(site, it.groupValues[1]) }
        }

        /** Finds the first story link in shared text, which often has a title or other words around it. */
        fun fromText(text: String): StoryRef? =
            link.findAll(text).firstNotNullOfOrNull { fromUrl(it.value.trimEnd('.', ',', ')', '>')) }
    }
}
