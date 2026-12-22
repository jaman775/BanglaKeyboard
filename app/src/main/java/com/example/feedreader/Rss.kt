package com.example.feedreader

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

data class Article(val title: String, val link: String, val source: String)

/** RSS ও Atom দুই ধরনের ফিডই পড়ে। Background thread থেকে ডাকতে হবে। */
fun fetchFeed(url: String): List<Article> {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 10_000
    conn.setRequestProperty("User-Agent", "FeedReader/1.0")
    try {
        conn.inputStream.use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, null)
            val items = mutableListOf<Article>()
            var source = URL(url).host
            var title = ""
            var link = ""
            var inItem = false
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "item", "entry" -> { inItem = true; title = ""; link = "" }
                        "title" -> {
                            val text = parser.nextText().trim()
                            if (inItem) title = text
                            else if (items.isEmpty() && source == URL(url).host) source = text
                        }
                        "link" -> if (inItem) {
                            val href = parser.getAttributeValue(null, "href")
                            val rel = parser.getAttributeValue(null, "rel")
                            if (href == null) link = parser.nextText().trim()
                            else if (rel == null || rel == "alternate") link = href
                        }
                    }
                } else if (parser.eventType == XmlPullParser.END_TAG &&
                    (parser.name == "item" || parser.name == "entry")
                ) {
                    inItem = false
                    if (title.isNotEmpty() && link.startsWith("http")) {
                        items.add(Article(title, link, source))
                    }
                }
            }
            return items
        }
    } finally {
        conn.disconnect()
    }
}
