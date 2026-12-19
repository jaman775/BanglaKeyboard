package com.example.banglakeyboard

import android.content.Context
import java.io.File

/** শেখা শব্দ, পূর্বাভাস ও শর্টকাট এক টেক্সট ফাইলে এক্সপোর্ট/ইম্পোর্ট। */
object BackupManager {
    private const val HEADER = "#BANGLAKB 1"
    private const val S_SHORT = "#SHORTCUTS"
    private const val S_WORDS = "#WORDS"
    private const val S_BIGRAMS = "#BIGRAMS"

    private fun read(ctx: Context, name: String): String = try {
        val f = File(ctx.filesDir, name)
        if (f.exists()) f.readText() else ""
    } catch (e: Exception) {
        ""
    }

    fun export(ctx: Context): String {
        val sb = StringBuilder(HEADER).append('\n')
        sb.append(S_SHORT).append('\n')
            .append(Prefs.get(ctx).getString(Prefs.SHORTCUTS, "") ?: "").append('\n')
        sb.append(S_WORDS).append('\n')
            .append(read(ctx, SuggestionEngine.WORDS_FILE)).append('\n')
        sb.append(S_BIGRAMS).append('\n')
            .append(read(ctx, SuggestionEngine.BIGRAMS_FILE)).append('\n')
        return sb.toString()
    }

    fun import(ctx: Context, text: String): Boolean {
        val lines = text.lines()
        if (lines.isEmpty() || lines[0].trim() != HEADER) return false

        var section = ""
        val shorts = StringBuilder()
        val words = StringBuilder()
        val bigrams = StringBuilder()
        for (l in lines.drop(1)) {
            if (l == S_SHORT || l == S_WORDS || l == S_BIGRAMS) {
                section = l
                continue
            }
            when (section) {
                S_SHORT -> shorts.append(l).append('\n')
                S_WORDS -> words.append(l).append('\n')
                S_BIGRAMS -> bigrams.append(l).append('\n')
            }
        }
        Prefs.get(ctx).edit().putString(Prefs.SHORTCUTS, shorts.toString().trim()).apply()
        File(ctx.filesDir, SuggestionEngine.WORDS_FILE).writeText(words.toString().trim())
        File(ctx.filesDir, SuggestionEngine.BIGRAMS_FILE).writeText(bigrams.toString().trim())
        return true
    }
}
