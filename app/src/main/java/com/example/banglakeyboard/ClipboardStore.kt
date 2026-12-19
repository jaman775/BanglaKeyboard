package com.example.banglakeyboard

import android.content.Context
import android.net.Uri
import java.io.File

/** ক্লিপবোর্ড হিস্ট্রি: ইতিহাস শুধু মেমোরিতে, পিন করা আইটেম ডিভাইসের ফাইলে। */
class ClipboardStore(context: Context) {

    private val pinFile = File(context.applicationContext.filesDir, "clip_pins.txt")

    val history = ArrayList<String>()   // নতুন আগে
    val pins = ArrayList<String>()

    init {
        try {
            if (pinFile.exists()) {
                pinFile.forEachLine { if (it.isNotBlank()) pins.add(Uri.decode(it)) }
            }
        } catch (e: Exception) {
            // উপেক্ষা
        }
    }

    fun add(text: String) {
        val t = text.trim()
        if (t.isEmpty() || t.length > 2000) return
        history.remove(t)
        history.add(0, t)
        while (history.size > 20) history.removeAt(history.size - 1)
    }

    fun isPinned(text: String) = pins.contains(text)

    fun togglePin(text: String) {
        if (!pins.remove(text)) pins.add(0, text)
        savePins()
    }

    fun clearHistory() = history.clear()

    fun clearAll() {
        history.clear()
        pins.clear()
        pinFile.delete()
    }

    private fun savePins() {
        try {
            pinFile.writeText(pins.joinToString("\n") { Uri.encode(it) })
        } catch (e: Exception) {
            // উপেক্ষা
        }
    }
}
