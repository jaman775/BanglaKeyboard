package com.newsflow.app

import com.newsflow.app.data.remote.*
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs with Android's real XML and HTML classes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HeadlineTest {
    private val title = "নারায়ণগঞ্জে শামীম ওসমানের শ্যালকসহ দুজন গ্রেপ্তার"

    @Test fun captionNeverReplacesHeadline() {
        val xml = "<feed xmlns='http://www.w3.org/2005/Atom' xmlns:media='http://search.yahoo.com/mrss/'><entry>" +
            "<title>$title</title><link href='https://e.com/1'/>" +
            "<media:content url='https://e.com/a.jpg'><media:title>হাতকড়া</media:title></media:content></entry></feed>"
        val item = FeedParser.parse(xml.byteInputStream(), "P").single()
        assertEquals(title, item.title)
        assertEquals("https://e.com/a.jpg", item.imageUrl)
    }
    @Test fun relativeFeedImageIsResolved() {
        val xml = "<rss><channel><item><title>T</title><link>https://e.com/n/1</link>" +
            "<enclosure url='/a.jpg' type='image/jpeg'/></item></channel></rss>"
        assertEquals("https://e.com/a.jpg", FeedParser.parse(xml.byteInputStream(), "P").single().imageUrl)
    }
    @Test fun pageHeadlineAndRelativeImage() {
        val html = "<meta property='og:image' content='/a.jpg'><h1>$title</h1><figcaption>হাতকড়া</figcaption>"
        val fetcher = SiteFetcher(OkHttpClient())
        assertEquals(title, fetcher.headline(html))
        assertEquals("https://e.com/a.jpg", fetcher.mainImage(html, "https://e.com/news/1"))
    }
}
