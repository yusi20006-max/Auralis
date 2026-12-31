package com.auralis.app.playback

/**
 * Normalizes a media-library search query (Android Auto browse search and
 * voice search) so it can be matched against the normalized title /
 * podcastName / description columns in `EpisodeDao.searchForPlayback`.
 *
 * Persian/Arabic variants are folded the same way the DAO folds stored
 * text: ZWNJ becomes a space, Arabic yeh/kaf become Persian yeh/kaf, and
 * heh-with-yeh-above becomes heh. LIKE wildcards in user input are escaped
 * so a query can never widen its own match.
 */
internal object LibrarySearchQuery {

    fun normalize(rawQuery: String): String {
        val folded = rawQuery
            .replace('\u200C', ' ') // ZWNJ
            .replace('\u064A', '\u06CC') // Arabic yeh -> Persian yeh
            .replace('\u0643', '\u06A9') // Arabic kaf -> Persian kaf
            .replace('\u06C0', '\u0647') // heh with yeh above -> heh
        return folded.trim().replace(Regex("\\s+"), " ")
    }

    /** Escapes LIKE wildcards for use with `ESCAPE '\'` in the DAO query. */
    fun escapeForLike(normalizedQuery: String): String =
        normalizedQuery
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    fun forDao(rawQuery: String): String = escapeForLike(normalize(rawQuery))
}
