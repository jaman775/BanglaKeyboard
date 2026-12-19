package com.example.banglakeyboard

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val NUMBER_ROW = "number_row"
    const val HAPTICS = "haptics"
    const val SOUND = "sound"
    const val VIBE = "vibe_level"         // 0..3
    const val BANGLA_DIGITS = "bangla_digits"
    const val MODE = "mode"               // "bn" | "bj" | "en"
    const val THEME = "theme"
    const val KEY_HEIGHT = "key_height"   // dp
    const val ONE_HAND = "one_hand"       // "off" | "left" | "right"
    const val INCOGNITO = "incognito"
    const val SHORTCUTS = "shortcuts"     // প্রতি লাইনে trigger=expansion
    const val RECENT_EMOJI = "recent_emoji"
    const val STAT_WORDS = "stat_words"
    const val STAT_CHARS = "stat_chars"

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)

    fun parseShortcuts(raw: String?): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        raw?.lineSequence()?.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) map[k] = v
            }
        }
        return map
    }
}
