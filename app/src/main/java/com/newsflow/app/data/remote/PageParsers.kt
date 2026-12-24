package com.newsflow.app.data.remote

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import okhttp3.HttpUrl

/** Drops the fragment and tracking parameters, so one story has one address. */
fun cleanUrl(url: String): String {
    val full = url.trim().substringBefore('#')
    if ('?' !in full) return full
    val query = full.substringAfter('?').split('&').filterNot { it.startsWith("utm_") || it.isEmpty() }
    return full.substringBefore('?') + if (query.isEmpty()) "" else query.joinToString("&", "?")
}
fun articleId(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

private val isoNoColon = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss[.SSS]xx")
private val textDates = listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "dd MMM yyyy HH:mm:ss Z")

/** Zero means the date is missing or unreadable. A time without a zone is read as the device's zone. */
fun parseDate(s: String?): Long {
    val v = s?.trim().orEmpty()
    if (v.isEmpty()) return 0
    val iso = v.replaceFirst(' ', 'T')
    runCatching { return OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
    runCatching { return OffsetDateTime.parse(iso, isoNoColon).toInstant().toEpochMilli() }
    runCatching { return LocalDateTime.parse(iso).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    runCatching { return LocalDate.parse(v).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    for (pattern in textDates) runCatching { return SimpleDateFormat(pattern, Locale.US).parse(v)!!.time }
    return 0
}

/**
 * The time a story is sorted by. A later fetch never erases a known date, and a date in the
 * future (usually a wrong time zone) is replaced by the time the story was first seen.
 */
fun publicationTime(found: Long, stored: Long?, now: Long): Long = when {
    found <= 0 -> stored ?: 0
    found > now + 10 * 60_000 -> stored?.takeIf { it in 1..now + 10 * 60_000 } ?: now
    else -> found
}

/** Rules for the "*" and NewsFlow groups. The longest match wins, and Allow wins a tie. */
fun robotsAllows(robots: String, path: String): Boolean {
    var applies = false
    var inAgents = false
    var best = -1
    var allowed = true
    for (line in robots.lineSequence()) {
        val key = line.substringBefore(':').trim().lowercase()
        val value = line.substringAfter(':', "").substringBefore('#').trim()
        if (key == "user-agent") {
            if (!inAgents) applies = false
            inAgents = true
            if (value == "*" || value.equals("NewsFlow", true)) applies = true
        } else if (key == "allow" || key == "disallow") {
            inAgents = false
            if (!applies || value.isEmpty()) continue
            val pattern = value.removeSuffix("$").split("*").joinToString(".*") { Regex.escape(it) }
            val regex = Regex("^" + pattern + if (value.endsWith("$")) "$" else "")
            val allow = key == "allow"
            if (regex.containsMatchIn(path) && (value.length > best || (value.length == best && allow))) {
                best = value.length
                allowed = allow
            }
        }
    }
    return allowed
}

data class SitemapEntry(val url: String, val title: String?, val date: Long, val lang: String, val image: String?)

private fun tag(block: String, name: String): String? =
    Regex("<$name[^>]*>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
        ?.trim()?.removePrefix("<![CDATA[")?.removeSuffix("]]>")?.replace("&amp;", "&")

/** Reads both <url> and <sitemap> blocks. Newest first. */
fun parseSitemap(xml: String): List<SitemapEntry> =
    Regex("<(url|sitemap)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(xml).mapNotNull { m ->
        val block = m.groupValues[2]
        val url = tag(block, "loc") ?: return@mapNotNull null
        SitemapEntry(url, tag(block, "news:title"), parseDate(tag(block, "news:publication_date") ?: tag(block, "lastmod")),
            tag(block, "news:language").orEmpty(), tag(block, "image:loc"))
    }.sortedByDescending { it.date }.toList()

private val anchor = Regex("<a\\b[^>]*?\\shref\\s*=\\s*[\"']([^\"'#]+)", RegexOption.IGNORE_CASE)

/** Same-site links whose address looks like a story rather than a section. */
fun articleLinks(html: String, base: HttpUrl): List<String> = anchor.findAll(html).mapNotNull { m ->
    val url = base.resolve(m.groupValues[1].replace("&amp;", "&")) ?: return@mapNotNull null
    val last = url.pathSegments.lastOrNull { it.isNotEmpty() }.orEmpty()
    val story = last.count { it == '-' } >= 3 || Regex("\\d{4,}").containsMatchIn(url.encodedPath)
    if (url.host == base.host && url.isHttps && story) cleanUrl(url.toString()) else null
}.distinct().toList().let { all ->
    val prefix = base.encodedPath.trimEnd('/') + "/"
    all.filter { prefix != "/" && "://${base.host}$prefix" in it }.ifEmpty { all }
}

private val metaTag = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
private val attr = Regex("([a-zA-Z-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")

fun metaTags(html: String): Map<String, String> = metaTag.findAll(html).mapNotNull { m ->
    val a = attr.findAll(m.value).associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }
    val key = a["property"] ?: a["name"] ?: a["itemprop"]
    val value = a["content"]
    if (key == null || value == null) null else key.lowercase() to value
}.toMap()

private val boilerplate = Regex("<(script|style|nav|header|footer|aside|form|figure|noscript)\\b[^>]*>.*?</\\1\\s*>",
    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val paragraph = Regex("<p\\b[^>]*>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

/** Paragraph markup from the <article> element, or from the whole page without menus and footers. */
fun articleParagraphs(html: String): List<String> {
    val page = html.replace(boilerplate, " ")
    val start = page.indexOf("<article", ignoreCase = true)
    val end = page.lastIndexOf("</article>", ignoreCase = true)
    val body = if (start >= 0 && end > start) page.substring(start, end) else page
    return paragraph.findAll(body).map { it.groupValues[1] }.toList()
}

fun declaresPaywall(html: String) =
    Regex("\"isAccessibleForFree\"\\s*:\\s*\"?false", RegexOption.IGNORE_CASE).containsMatchIn(html)

fun siteIcon(html: String, base: HttpUrl): String {
    val links = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { m ->
        attr.findAll(m.value).associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }
    }.toList()
    val icon = links.firstOrNull { "apple-touch-icon" in it["rel"].orEmpty() }
        ?: links.firstOrNull { "icon" in it["rel"].orEmpty() && it["href"].orEmpty().substringBefore('?').endsWith(".png") }
    val url = icon?.get("href")?.let { base.resolve(it) } ?: return ""
    return if (url.isHttps) url.toString() else ""
}

fun firstH1(html: String): String? =
    Regex("<h1\\b[^>]*>(.*?)</h1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)?.groupValues?.get(1)

/** First image inside the <article> element only, so page furniture is not picked up. */
fun articleImage(html: String): String? {
    val start = html.indexOf("<article", ignoreCase = true)
    val end = html.lastIndexOf("</article>", ignoreCase = true)
    if (start < 0 || end <= start) return null
    return Regex("<img\\b[^>]*?\\s(?:data-src|src)\\s*=\\s*[\"']([^\"']+)", RegexOption.IGNORE_CASE)
        .findAll(html.substring(start, end)).map { it.groupValues[1] }
        .firstOrNull { url -> listOf("data:", "logo", "avatar", "/ads/", "pixel").none { it in url.lowercase() } }
}

/** The first usable candidate, with relative addresses resolved against the page. */
fun pickImage(page: String, candidates: List<String?>): String? {
    val base = normalizeUrl(page) ?: return null
    return candidates.filterNot { it.isNullOrBlank() }.firstNotNullOfOrNull { base.resolve(it!!.replace("&amp;", "&"))?.toString() }
}

/** The first machine-readable time inside the <article> element. */
fun articleTime(html: String): String? {
    val start = html.indexOf("<article", ignoreCase = true)
    if (start < 0) return null
    return Regex("<time\\b[^>]*?\\sdatetime\\s*=\\s*[\"']([^\"']+)", RegexOption.IGNORE_CASE).find(html, start)?.groupValues?.get(1)
}
