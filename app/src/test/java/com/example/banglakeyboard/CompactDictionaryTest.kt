package com.example.banglakeyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactDictionaryTest {

    private fun load(): CompactDictionary =
        CompactDictionary.load(javaClass.getResourceAsStream("/test_words.dict")!!)

    @Test fun sizeAndContains() {
        val d = load()
        assertEquals(8, d.size)
        assertTrue(d.contains("বাংলা"))
        assertTrue(d.contains("আম"))
        assertFalse(d.contains("আমি আমি"))
        assertFalse(d.contains("কুকুর"))
    }

    @Test fun prefixOrderedByFrequency() {
        val d = load()
        // আমি(1000) > আমার(800) > আমরা(600) > আমাদের(400); "আম" নিজে বাদ
        assertEquals(listOf("আমি", "আমার", "আমরা"), d.topWithPrefix("আম", 3))
        assertEquals(listOf("আমি"), d.topWithPrefix("আম", 1))
        assertEquals(emptyList<String>(), d.topWithPrefix("কখ", 3))
    }

    @Test fun fuzzyMatch() {
        val d = load()
        assertEquals(listOf("বাংলাদেশ"), d.fuzzy("বাংলাদেস", 3))   // শ → স ভুল
        assertTrue(d.fuzzy("বাংলা", 3).isEmpty())                  // হুবহু ও দূরের শব্দ নয়
    }

    @Test fun editDistance() {
        assertTrue(editDistanceAtMostOne("abc", "abd"))
        assertTrue(editDistanceAtMostOne("abc", "abcd"))
        assertTrue(editDistanceAtMostOne("abcd", "abc"))
        assertFalse(editDistanceAtMostOne("abc", "axy"))
    }
}
