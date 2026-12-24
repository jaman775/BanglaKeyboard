package com.newsflow.app

import com.newsflow.app.data.remote.SiteFetcher
import com.newsflow.app.data.repository.inLanes
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

/** Plain JVM: request scheduling and HTTP revalidation, against a local server only. */
class TransportTest {
    @Test fun slowSourcesDoNotHoldUpTheRest() = runBlocking {
        val finished = ConcurrentLinkedQueue<Int>()
        val started = AtomicInteger()
        val lanes = Semaphore(4)
        val result = inLanes((0 until 100).toList(), lanes, patienceMs = 100) { n ->
            started.incrementAndGet()
            delay(if (n < 4) 3_000 else 5) // the first four fill every lane
            finished.add(n)
            n
        }
        assertEquals(100, result.size)
        assertEquals(100, started.get())
        assertEquals((0 until 4).toSet(), finished.toList().takeLast(4).toSet())
        assertEquals(4, lanes.availablePermits)
    }

    @Test fun unchangedFeedIsRevalidatedWithEtag() {
        val seen = ConcurrentLinkedQueue<String>()
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            repeat(2) {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val head = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.joinToString("\n")
                    seen.add(head)
                    val reply = if ("If-None-Match: \"v1\"" in head) "HTTP/1.1 304 Not Modified\r\nETag: \"v1\"\r\nConnection: close\r\n\r\n"
                        else "HTTP/1.1 200 OK\r\nETag: \"v1\"\r\nCache-Control: max-age=3600\r\nContent-Length: 4\r\nConnection: close\r\n\r\nfeed"
                    socket.getOutputStream().apply { write(reply.toByteArray()); flush() }
                }
            }
        }
        val dir = Files.createTempDirectory("cache").toFile()
        val fetcher = SiteFetcher(OkHttpClient.Builder().cache(Cache(dir, 1_000_000)).build())
        val url = "http://127.0.0.1:${server.localPort}/feed".toHttpUrl()
        assertEquals("feed", fetcher.download(url).text)
        assertEquals("feed", fetcher.download(url).text) // asked again despite max-age, answered by 304
        assertEquals(2, seen.size)
        server.close(); dir.deleteRecursively()
    }
}
