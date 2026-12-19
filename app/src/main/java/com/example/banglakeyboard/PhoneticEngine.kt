package com.example.banglakeyboard

/**
 * রোমান (ফোনেটিক) → বাংলা রূপান্তর ইঞ্জিন (অভ্র-স্টাইল, সরলীকৃত)।
 *
 * নিয়ম:
 *  - সবচেয়ে লম্বা মিল আগে ধরা হয় (chh > ch > c)।
 *  - ব্যঞ্জনের পর ব্যঞ্জন এলে মাঝে হসন্ত বসে (kt → ক্ত)।
 *  - ব্যঞ্জনের পর স্বর এলে কার-চিহ্ন বসে (ami → আমি, tumi → তুমি)।
 *  - "o" ব্যঞ্জনের পর কিছু বসায় না, শুধু জোড়া ভাঙে (kok → কক)।
 *  - বড় হাতের "O" = ো-কার (tOmar → তোমার)।
 */
object PhoneticEngine {

    private const val HASANTA = "\u09CD"

    private enum class State { START, CONSONANT, VOWEL, INHERENT }

    private val CONSONANTS = mapOf(
        "k" to "ক",
        "kh" to "খ",
        "g" to "গ",
        "gh" to "ঘ",
        "Ng" to "ঙ",
        "c" to "চ",
        "ch" to "চ",
        "chh" to "ছ",
        "cch" to "চ্ছ",
        "j" to "জ",
        "jh" to "ঝ",
        "NG" to "ঞ",
        "T" to "ট",
        "Th" to "ঠ",
        "D" to "ড",
        "Dh" to "ঢ",
        "N" to "ণ",
        "t" to "ত",
        "th" to "থ",
        "d" to "দ",
        "dh" to "ধ",
        "n" to "ন",
        "p" to "প",
        "ph" to "ফ",
        "f" to "ফ",
        "b" to "ব",
        "bh" to "ভ",
        "v" to "ভ",
        "m" to "ম",
        "z" to "য",
        "r" to "র",
        "l" to "ল",
        "sh" to "শ",
        "S" to "শ",
        "Sh" to "ষ",
        "s" to "স",
        "h" to "হ",
        "R" to "ড়",
        "Rh" to "ঢ়",
        "Y" to "য়",
        "q" to "ক",
        "x" to "ক্স",
        "kkh" to "ক্ষ",
        "GG" to "জ্ঞ"
    )

    // কী -> (স্বতন্ত্র স্বর, কার-চিহ্ন)
    private val VOWELS = mapOf(
        "o" to Pair("অ", ""),
        "a" to Pair("আ", "া"),
        "i" to Pair("ই", "ি"),
        "I" to Pair("ঈ", "ী"),
        "ee" to Pair("ঈ", "ী"),
        "u" to Pair("উ", "ু"),
        "oo" to Pair("উ", "ু"),
        "U" to Pair("ঊ", "ূ"),
        "e" to Pair("এ", "ে"),
        "OI" to Pair("ঐ", "ৈ"),
        "O" to Pair("ও", "ো"),
        "OU" to Pair("ঔ", "ৌ"),
        "rri" to Pair("ঋ", "ৃ")
    )

    fun convert(input: String): String {
        val out = StringBuilder()
        var state = State.START
        var i = 0

        while (i < input.length) {
            val ch = input[i]

            // ং অথবা ঙ (ngk, ngg হলে ঙ্ক/ঙ্গ)
            if (input.startsWith("ng", i)) {
                val next = input.getOrNull(i + 2)
                if (next == 'k' || next == 'g') {
                    state = consonant(out, "ঙ", state)
                } else {
                    out.append("ং")
                    state = State.VOWEL
                }
                i += 2
                continue
            }

            // y: ব্যঞ্জনের পর য-ফলা, অন্যথায় য়
            if (ch == 'y') {
                if (state == State.CONSONANT) out.append(HASANTA).append("য") else out.append("য়")
                state = State.CONSONANT
                i++
                continue
            }

            // w: ব্যঞ্জনের পর ব-ফলা, অন্যথায় ও
            if (ch == 'w' || ch == 'W') {
                if (state == State.CONSONANT) {
                    out.append(HASANTA).append("ব")
                    state = State.CONSONANT
                } else {
                    out.append("ও")
                    state = State.VOWEL
                }
                i++
                continue
            }

            // সবচেয়ে লম্বা মিল আগে
            var matched = false
            for (len in 3 downTo 1) {
                if (i + len > input.length) continue
                val key = input.substring(i, i + len)

                val c = CONSONANTS[key]
                if (c != null) {
                    state = consonant(out, c, state)
                    i += len
                    matched = true
                    break
                }
                val v = VOWELS[key]
                if (v != null) {
                    state = vowel(out, key, v, state)
                    i += len
                    matched = true
                    break
                }
            }

            if (!matched) {
                // অজানা বড় হাতের অক্ষর হলে ছোট হাতের রূপ চেষ্টা করা
                val lower = ch.lowercaseChar().toString()
                val c = CONSONANTS[lower]
                val v = VOWELS[lower]
                when {
                    c != null -> state = consonant(out, c, state)
                    v != null -> state = vowel(out, lower, v, state)
                    else -> {
                        out.append(ch)
                        state = State.START
                    }
                }
                i++
            }
        }
        return out.toString()
    }

    private fun consonant(out: StringBuilder, bn: String, state: State): State {
        if (state == State.CONSONANT) out.append(HASANTA)
        out.append(bn)
        return State.CONSONANT
    }

    private fun vowel(out: StringBuilder, key: String, v: Pair<String, String>, state: State): State {
        val (independent, kar) = v
        return if (state == State.CONSONANT) {
            out.append(kar)
            if (key == "o") State.INHERENT else State.VOWEL
        } else {
            if (key == "o") {
                out.append(if (state == State.START) "অ" else "ও")
            } else {
                out.append(independent)
            }
            State.VOWEL
        }
    }
}
