package com.newsflow.app.core.utils

import android.text.Html

object ContentCleaner {
    private val blocks = Regex("<(script|style|iframe)\\b[^>]*>.*?</\\1\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val leftover = Regex("&(#\\d+|#x[0-9a-fA-F]+|[a-zA-Z]+);|</?(p|br|a|div|img|strong|em)\\b[^>]*>")
    private val junk = Regex("[\\p{Cc}\\uFFFC\\uFFFD]")
    private val spaces = Regex("[\\s\\u00A0]+")
    private val img = Regex("<img\\b[^>]*?\\ssrc\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
    private val pixel = Regex("\\s(width|height)\\s*=\\s*[\"']?1[\"'\\s/>]")

    private fun decode(s: String) = Html.fromHtml(s.replace(blocks, " "), Html.FROM_HTML_MODE_COMPACT).toString()

    fun clean(raw: String, limit: Int = Int.MAX_VALUE): String {
        var text = decode(raw)
        if (leftover.containsMatchIn(text)) text = decode(text) // double-encoded feeds
        text = text.replace(spaces, " ").replace(junk, "").trim()
        if (text.length <= limit) return text
        var cut = text.lastIndexOf(' ', limit).takeIf { it > 0 } ?: limit
        if (Character.isHighSurrogate(text[cut - 1])) cut--
        return text.substring(0, cut) + "…"
    }

    fun imageUrl(url: String?): String? {
        val u = url?.trim()?.replace("&amp;", "&") ?: return null
        return when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://") -> "https://" + u.removePrefix("http://")
            u.startsWith("https://") -> u
            else -> null
        }
    }

    fun firstImage(html: String?): String? = img.findAll(html.orEmpty())
        .filterNot { pixel.containsMatchIn(it.value) }
        .firstNotNullOfOrNull { imageUrl(it.groupValues[1]) }
}
