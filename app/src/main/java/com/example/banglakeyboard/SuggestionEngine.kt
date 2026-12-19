package com.example.banglakeyboard

import android.content.Context
import java.io.File
import java.text.Normalizer

/**
 * সাজেশন ইঞ্জিন:
 *  - প্রিফিক্স মিল (ইউজারের শেখা শব্দ আগে, তারপর বিল্ট-ইন তালিকা)
 *  - fuzzy মিল (এক অক্ষর ভুল সহ্য করে)
 *  - বাইগ্রাম ভিত্তিক next-word prediction (ইউজারের নিজের লেখা থেকে শেখে)
 *  - Banglish ওভাররাইড (bhalo → ভালো), ইমোজি কীওয়ার্ড
 * সব ডাটা শুধু ডিভাইসে থাকে।
 */
class SuggestionEngine(context: Context) {

    companion object {
        const val WORDS_FILE = "user_words.txt"
        const val BIGRAMS_FILE = "bigrams.txt"
    }

    private val appContext = context.applicationContext
    private val wordsFile = File(appContext.filesDir, WORDS_FILE)
    private val bigramsFile = File(appContext.filesDir, BIGRAMS_FILE)

    private val user = HashMap<String, Int>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private var lastLoaded = 0L
    private var pending = 0

    private fun readAsset(name: String): List<String> = try {
        appContext.assets.open(name).bufferedReader().useLines { seq ->
            seq.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    } catch (e: Exception) {
        emptyList()
    }

    /** বিল্ট-ইন ডিকশনারি: ব্যাকগ্রাউন্ড থ্রেডে লোড হয়, লোড শেষ না হওয়া পর্যন্ত null */
    @Volatile
    private var dict: CompactDictionary? = null

    private val overrides: Map<String, String> by lazy { tabMap("roman_overrides.txt") }
    private val emojiKeywords: Map<String, String> by lazy { tabMap("emoji_keywords.txt") }

    private fun tabMap(asset: String): Map<String, String> {
        val m = HashMap<String, String>()
        for (line in readAsset(asset)) {
            val p = line.split('\t')
            if (p.size == 2) m[p[0].trim()] = p[1].trim()
        }
        return m
    }

    init {
        reloadIfChanged()
        Thread {
            try {
                appContext.assets.open("words_bn.dict").use { dict = CompactDictionary.load(it) }
            } catch (e: Exception) {
                // ডিকশনারি না পেলে শুধু ইউজারের শব্দ দিয়ে চলবে
            }
        }.start()
    }

    // ------------------------------------------------------------ রূপান্তর

    /** পুরো ছোট হাতের রোমান শব্দ ওভাররাইড টেবিলে থাকলে সেটা, নইলে ফোনেটিক ইঞ্জিন */
    fun convert(roman: String): String = overrides[roman] ?: PhoneticEngine.convert(roman)

    /** সাজেশন বারের জন্য: শব্দের প্রথম ইমোজি */
    fun emojiFor(word: String): String? =
        emojiKeywords[word]?.split(' ')?.firstOrNull { it.isNotEmpty() }

    /** ইমোজি সার্চ: কীওয়ার্ডে প্রশ্ন-অংশ থাকলে (বাংলা বা ইংরেজি) */
    fun searchEmoji(query: String, limit: Int = 48): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        for ((k, v) in emojiKeywords) {
            if (k.lowercase().contains(q)) {
                v.split(' ').filter { it.isNotEmpty() }.forEach { out.add(it) }
            }
            if (out.size >= limit) break
        }
        return out.take(limit)
    }

    // ------------------------------------------------------------ সাজেশন

    fun suggest(rawPrefix: String, limit: Int): List<String> {
        if (rawPrefix.isEmpty() || limit <= 0) return emptyList()
        val prefix = Normalizer.normalize(rawPrefix, Normalizer.Form.NFC)
        val result = LinkedHashSet<String>()

        user.entries
            .filter { it.key.startsWith(prefix) && it.key != prefix }
            .sortedByDescending { it.value }
            .forEach { result.add(it.key) }

        val d = dict
        if (d != null) {
            for (w in d.topWithPrefix(prefix, limit)) {
                if (result.size >= limit) break
                result.add(w)
            }
            // fuzzy: এক অক্ষর ভুল
            if (result.size < limit) {
                for (w in d.fuzzy(prefix, limit)) {
                    if (result.size >= limit) break
                    result.add(w)
                }
            }
        }
        if (result.size < limit && prefix.length >= 3) {
            for (w in user.keys) {
                if (result.size >= limit) break
                if (w != prefix && !result.contains(w) && editDistanceAtMostOne(prefix, w)) result.add(w)
            }
        }
        return result.take(limit)
    }

    fun predictNext(prev: String, limit: Int): List<String> {
        val m = bigrams[prev] ?: return emptyList()
        return m.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    // ------------------------------------------------------------ শেখা

    fun learn(word: String) {
        if (word.length < 2 || word.none { it in '\u0980'..'\u09FF' }) return
        user[word] = (user[word] ?: 0) + 1
        markDirty()
    }

    fun learnPair(prev: String, word: String) {
        if (prev.isEmpty() || word.length < 2) return
        if (word.none { it in '\u0980'..'\u09FF' }) return
        if (bigrams.size > 5000) {
            bigrams.keys.take(1000).forEach { bigrams.remove(it) }
        }
        val m = bigrams.getOrPut(prev) { HashMap() }
        m[word] = (m[word] ?: 0) + 1
        markDirty()
    }

    private fun markDirty() {
        pending++
        if (pending >= 8) flush()
    }

    fun flush() {
        if (pending == 0) return
        pending = 0
        try {
            wordsFile.writeText(user.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            bigramsFile.writeText(
                bigrams.entries.flatMap { e ->
                    e.value.entries.map { "${e.key}\t${it.key}\t${it.value}" }
                }.joinToString("\n")
            )
            lastLoaded = stamp()
        } catch (e: Exception) {
            // সংরক্ষণ ব্যর্থ হলে চুপচাপ এড়িয়ে যাওয়া
        }
    }

    private fun stamp(): Long =
        maxOf(
            if (wordsFile.exists()) wordsFile.lastModified() else 0L,
            if (bigramsFile.exists()) bigramsFile.lastModified() else 0L
        )

    fun reloadIfChanged() {
        val s = stamp()
        if (s == lastLoaded) return
        user.clear()
        bigrams.clear()
        try {
            if (wordsFile.exists()) wordsFile.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 2) p[1].toIntOrNull()?.let { user[p[0]] = it }
            }
            if (bigramsFile.exists()) bigramsFile.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 3) p[2].toIntOrNull()?.let {
                    bigrams.getOrPut(p[0]) { HashMap() }[p[1]] = it
                }
            }
        } catch (e: Exception) {
            // নষ্ট ফাইল উপেক্ষা
        }
        lastLoaded = s
    }

    fun clearAll() {
        user.clear()
        bigrams.clear()
        pending = 0
        wordsFile.delete()
        bigramsFile.delete()
        lastLoaded = 0L
    }
}
