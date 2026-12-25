package io.github.fmonniot.foldfic.download

sealed interface LoadedPage {
    data class Html(val html: String) : LoadedPage
    data object Offline : LoadedPage

    /** The site is overloaded or asked us to slow down. */
    data object Busy : LoadedPage
}

interface PageLoader {
    /**
     * Loads [url] and returns its HTML once [settled] accepts it. A page that never settles is
     * returned as it stands after a short wait, so the caller can say what it was.
     */
    suspend fun load(url: String, settled: (String) -> Boolean): LoadedPage
}
