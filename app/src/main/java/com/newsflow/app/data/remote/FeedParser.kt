package com.newsflow.app.data.remote

import com.newsflow.app.core.utils.ContentCleaner
import android.util.Xml
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Locale
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

data class FeedItem(val id: String, val title: String, val description: String, val url: String,
    val imageUrl: String?, val publisher: String, val publishedAt: Long, val category: String, val lang: String = "")

object FeedParser {
    fun parse(input: InputStream, publisher: String): List<FeedItem> {
        val p = Xml.newPullParser()
        // Android turns namespaces on, which makes <media:title> look like <title>.
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)
        p.nextTag()
        if (p.name !in listOf("rss", "feed", "rdf:RDF")) throw XmlPullParserException("Not a feed")
        val items = mutableListOf<FeedItem>()
        var fields: MutableMap<String, String>? = null
        var width = -1
        var itemDepth = 0
        var lang = p.getAttributeValue(null, "xml:lang").orEmpty()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            val tag = p.name
            if (p.eventType == XmlPullParser.START_TAG) {
                if (tag == "item" || tag == "entry") { fields = mutableMapOf(); width = -1; itemDepth = p.depth; continue }
                val f = fields
                if (f == null) { if (tag == "language" || tag == "dc:language") lang = text(p); continue }
                fun attr(n: String) = p.getAttributeValue(null, n)
                val type = attr("type").orEmpty()
                // Only the item's own title, never one from a nested image or source block.
                if (tag == "title" && p.depth != itemDepth + 1) continue
                when (tag) {
                    "media:content", "media:thumbnail", "enclosure" -> {
                        val url = attr("url")
                        val isImage = tag == "media:thumbnail" || type.startsWith("image") || attr("medium") == "image" ||
                            url?.substringBefore('?')?.matches(Regex(".*\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE)) == true
                        val w = attr("width")?.toIntOrNull() ?: 0
                        if (url != null && isImage && w > width) { f["image"] = url; width = w }
                    }
                    "link" -> {
                        val href = attr("href")
                        if (href == null) f["link"] = text(p)
                        else if (attr("rel") in listOf(null, "alternate")) f["link"] = href
                    }
                    "category" -> f["category"] = listOfNotNull(f["category"], attr("term") ?: text(p)).joinToString(",")
                    "title", "description", "summary", "pubDate", "published", "updated", "dc:date" -> f[tag] = text(p)
                }
            } else if (p.eventType == XmlPullParser.END_TAG && (tag == "item" || tag == "entry")) {
                fields?.let { toItem(it, publisher) }?.let(items::add)
                fields = null
            }
        }
        if (p.depth > 1) throw XmlPullParserException("Truncated feed")
        return items.distinctBy { it.id }.map { it.copy(lang = lang.take(2).lowercase()) }
    }

    /** All text inside the current element, including nested markup. */
    private fun text(p: XmlPullParser): String {
        val depth = p.depth
        val out = StringBuilder()
        while (true) {
            val e = p.next()
            if (e == XmlPullParser.END_DOCUMENT || (e == XmlPullParser.END_TAG && p.depth == depth)) break
            if (e == XmlPullParser.TEXT) out.append(p.text)
        }
        return out.toString().trim()
    }

    private fun toItem(f: Map<String, String>, publisher: String): FeedItem? {
        val title = ContentCleaner.clean(f["title"].orEmpty())
        val body = f["description"] ?: f["summary"].orEmpty()
        val url = f["link"]?.trim()?.substringBefore('#')?.replace(Regex("[?&]utm_[^&]*"), "").orEmpty()
        if (title.isEmpty() || !url.startsWith("http")) return null
        val id = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val date = f["pubDate"] ?: f["published"] ?: f["dc:date"] ?: f["updated"]
        return FeedItem(id, title, ContentCleaner.clean(body, 500), url,
            ContentCleaner.imageUrl(pickImage(url, listOf(f["image"]))) ?: ContentCleaner.firstImage(body), publisher, date(date), f["category"].orEmpty())
    }

    private fun date(s: String?): Long {
        if (s == null) return 0
        runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        for (pattern in listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz")) {
            runCatching { return SimpleDateFormat(pattern, Locale.US).parse(s)!!.time }
        }
        return 0
    }
}
