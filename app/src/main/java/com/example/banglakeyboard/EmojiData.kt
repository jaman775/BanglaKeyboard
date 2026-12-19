package com.example.banglakeyboard

import android.content.Context

/** assets/emoji.txt থেকে ক্যাটাগরি অনুযায়ী ইমোজি লোড করে। */
class EmojiData(context: Context) {

    /** (ট্যাব আইকন, ইমোজি তালিকা) */
    val categories: List<Pair<String, List<String>>>

    init {
        val cats = ArrayList<Pair<String, List<String>>>()
        try {
            var name: String? = null
            var current = ArrayList<String>()
            context.applicationContext.assets.open("emoji.txt").bufferedReader().useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("#")) {
                        if (name != null) cats.add(name!! to current)
                        name = line.substring(1).trim().split(' ').first()
                        current = ArrayList()
                    } else {
                        current.addAll(line.split(' ').filter { it.isNotEmpty() })
                    }
                }
            }
            if (name != null) cats.add(name!! to current)
        } catch (e: Exception) {
            // খালি থাকবে
        }
        categories = cats
    }
}
