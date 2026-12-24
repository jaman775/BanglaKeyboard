package com.newsflow.app.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val editionFolders = mapOf("bn" to "bn", "bangla" to "bn", "bengali" to "bn", "en" to "en", "english" to "en")

private fun HttpUrl.folders() = pathSegments.filter { it.isNotEmpty() }

/** The language named by the first folder of an address, as in /bangla, or null. */
fun editionLang(url: HttpUrl?): String? = url?.folders()?.firstOrNull()?.let { editionFolders[it.lowercase()] }

private fun bengaliLetters(s: String) = s.count { it in '\u0980'..'\u09FF' }
private fun latinLetters(s: String) = s.count { it in 'a'..'z' || it in 'A'..'Z' }

/** "bn" when most headlines are written in Bengali script, otherwise empty. */
fun detectLang(titles: List<String>): String =
    if (titles.isNotEmpty() && titles.count { bengaliLetters(it) > latinLetters(it) } * 2 > titles.size) "bn" else ""

/**
 * Keeps one language edition of a publisher apart from another.
 * [site] is the address the user added; without it only the language of the headline is checked.
 */
class Edition(private val site: HttpUrl? = null, private val lang: String = "") {
    private val prefix = site?.folders().orEmpty()

    private fun under(url: HttpUrl) = url.folders().let { it.size >= prefix.size && it.subList(0, prefix.size) == prefix }

    private fun speaks(title: String) = when (lang) {
        "bn" -> bengaliLetters(title) > 0
        "en" -> bengaliLetters(title) <= latinLetters(title)
        else -> true
    }

    /** A check on the address alone, so pages of another edition are never downloaded. */
    fun allows(link: String): Boolean {
        val other = editionLang(link.toHttpUrlOrNull()) ?: return true
        return lang.isEmpty() || other == lang
    }

    /** Addresses inside the added folder win over everything else on the same page or sitemap. */
    fun links(all: List<String>): List<String> {
        val allowed = all.filter(::allows)
        if (prefix.isEmpty()) return allowed
        return allowed.filter { link -> link.toHttpUrlOrNull()?.let(::under) == true }.ifEmpty { allowed }
    }

    /** [from] is the feed or page the items were read from. */
    fun filter(items: List<FeedItem>, from: HttpUrl): List<FeedItem> {
        val allowed = items.filter { allows(it.url) }
        if (prefix.isNotEmpty()) {
            val inside = allowed.filter { item -> item.url.toHttpUrlOrNull()?.let(::under) == true }
            if (inside.isNotEmpty()) return inside
        }
        val spoken = allowed.filter { speaks(it.title) }
        if (editionLang(site) != null) {
            // Outside the edition's folder, only the Bengali script itself is proof of the language.
            return if (lang == "bn" || under(from)) spoken else emptyList()
        }
        // A site wrongly labelled English must not lose nearly all of its news.
        return if (lang == "en" && spoken.size * 4 < allowed.size) allowed else spoken
    }
}
