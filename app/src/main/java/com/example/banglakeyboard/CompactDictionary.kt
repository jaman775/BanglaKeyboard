package com.example.banglakeyboard

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs

/**
 * কম্প্যাক্ট, মেমোরি-বান্ধব ডিকশনারি (লক্ষ লক্ষ শব্দের জন্য)।
 *
 * - সব শব্দ একটি বড় UTF-8 বাইট অ্যারেতে, সঙ্গে offsets ও ফ্রিকোয়েন্সি অ্যারে
 *   (প্রতি শব্দের জন্য আলাদা String অবজেক্ট নেই)।
 * - শব্দ UTF-8 বাইট ক্রমে সাজানো, তাই প্রিফিক্স খোঁজা binary search + রেঞ্জ স্ক্যান।
 * - ফাইল front-coding করা (tools/build_dictionary.py দিয়ে বানানো), লোডের সময় খুলে ফেলা হয়।
 */
class CompactDictionary private constructor(
    private val bytes: ByteArray,
    private val offsets: IntArray,
    private val freqs: ByteArray
) {
    val size: Int get() = freqs.size

    private fun freq(i: Int): Int = freqs[i].toInt() and 0xFF
    private fun length(i: Int): Int = offsets[i + 1] - offsets[i]
    private fun wordAt(i: Int): String = String(bytes, offsets[i], length(i), Charsets.UTF_8)

    /** word[i] এবং key-এর বাইট তুলনা (unsigned, lexicographic) */
    private fun compare(i: Int, key: ByteArray): Int {
        val off = offsets[i]
        val len = length(i)
        val n = minOf(len, key.size)
        for (k in 0 until n) {
            val a = bytes[off + k].toInt() and 0xFF
            val b = key[k].toInt() and 0xFF
            if (a != b) return a - b
        }
        return len - key.size
    }

    private fun startsWith(i: Int, key: ByteArray): Boolean {
        if (length(i) < key.size) return false
        val off = offsets[i]
        for (k in key.indices) if (bytes[off + k] != key[k]) return false
        return true
    }

    /** key-এর চেয়ে ছোট নয় এমন প্রথম শব্দের সূচক */
    private fun lowerBound(key: ByteArray): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (compare(mid, key) < 0) lo = mid + 1 else hi = mid
        }
        return lo
    }

    fun contains(word: String): Boolean {
        val key = word.toByteArray(Charsets.UTF_8)
        val i = lowerBound(key)
        return i < size && compare(i, key) == 0
    }

    /** প্রিফিক্স দিয়ে শুরু হওয়া সবচেয়ে জনপ্রিয় শব্দ (প্রিফিক্স নিজে বাদ) */
    fun topWithPrefix(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val key = prefix.toByteArray(Charsets.UTF_8)
        var i = lowerBound(key)

        val best = IntArray(limit) { -1 }   // সূচক, ফ্রিকোয়েন্সি অনুযায়ী বড় থেকে ছোট
        var scanned = 0
        while (i < size && startsWith(i, key) && scanned < 20000) {
            if (length(i) != key.size) insertBest(best, i)
            i++
            scanned++
        }
        return best.filter { it >= 0 }.map { wordAt(it) }
    }

    private fun insertBest(best: IntArray, idx: Int) {
        val f = freq(idx)
        var pos = best.size
        while (pos > 0 && (best[pos - 1] < 0 || freq(best[pos - 1]) < f)) pos--
        if (pos >= best.size) return
        for (k in best.size - 1 downTo pos + 1) best[k] = best[k - 1]
        best[pos] = idx
    }

    /**
     * এক অক্ষর ভুল (বদল/বাদ/বাড়তি) সহ্য করে পুরো-শব্দ মিল।
     * শুধু প্রথম দুই অক্ষর ঠিক আছে ধরে নিয়ে খোঁজে (গতির জন্য)।
     */
    fun fuzzy(word: String, limit: Int): List<String> {
        if (word.length < 3 || limit <= 0) return emptyList()
        val key = word.substring(0, 2).toByteArray(Charsets.UTF_8)
        val wlen = word.toByteArray(Charsets.UTF_8).size
        var i = lowerBound(key)

        val found = ArrayList<Int>()
        var scanned = 0
        while (i < size && startsWith(i, key) && scanned < 30000) {
            if (abs(length(i) - wlen) <= 3) {
                val cand = wordAt(i)
                if (cand != word && editDistanceAtMostOne(word, cand)) found.add(i)
            }
            i++
            scanned++
        }
        return found.sortedByDescending { freq(it) }.take(limit).map { wordAt(it) }
    }

    companion object {
        fun load(input: InputStream): CompactDictionary {
            val din = DataInputStream(BufferedInputStream(input, 1 shl 16))
            val magic = ByteArray(4)
            din.readFully(magic)
            require(String(magic, Charsets.US_ASCII) == "BNDI") { "bad magic" }
            require(din.readUnsignedByte() == 1) { "unsupported version" }
            val count = din.readInt()
            val total = din.readInt()

            val bytes = ByteArray(total)
            val offsets = IntArray(count + 1)
            val freqs = ByteArray(count)

            var pos = 0
            var prevOff = 0
            for (i in 0 until count) {
                val shared = readVarint(din)
                val suffix = readVarint(din)
                offsets[i] = pos
                if (shared > 0) System.arraycopy(bytes, prevOff, bytes, pos, shared)
                din.readFully(bytes, pos + shared, suffix)
                freqs[i] = din.readByte()
                prevOff = pos
                pos += shared + suffix
            }
            offsets[count] = pos
            return CompactDictionary(bytes, offsets, freqs)
        }

        private fun readVarint(d: DataInputStream): Int {
            var result = 0
            var shift = 0
            while (true) {
                val b = d.readUnsignedByte()
                result = result or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
        }
    }
}

/** দুটি স্ট্রিংয়ের এডিট-দূরত্ব ১ বা তার কম কি না */
fun editDistanceAtMostOne(a: String, b: String): Boolean {
    if (a == b) return true
    if (abs(a.length - b.length) > 1) return false
    var i = 0
    while (i < a.length && i < b.length && a[i] == b[i]) i++
    return when {
        a.length == b.length -> a.substring(i + 1) == b.substring(i + 1)
        a.length < b.length -> a.substring(i) == b.substring(i + 1)
        else -> a.substring(i + 1) == b.substring(i)
    }
}
