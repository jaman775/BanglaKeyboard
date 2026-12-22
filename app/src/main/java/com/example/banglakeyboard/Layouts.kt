package com.example.banglakeyboard

enum class KeyType { CHAR, SHIFT, BACKSPACE, ENTER, SPACE, SYMBOLS, MORE, SYM1, EMOJI, SPACER }

enum class ShiftState { OFF, ONCE, LOCK }

/** ফোনেটিক, জাতীয় (সরাসরি বাংলা), ইংরেজি। স্পেস চেপে ধরলে এই ক্রমে বদলায়। */
enum class InputMode(val prefValue: String) {
    PHONETIC("bn"), JATIYA("jt"), ENGLISH("en");

    fun next(): InputMode = values()[(ordinal + 1) % values().size]

    companion object {
        fun from(v: String?): InputMode = values().firstOrNull { it.prefValue == v } ?: PHONETIC
    }
}

/**
 * label       = কমিট হওয়া অক্ষর
 * display     = কীতে অন্য কিছু দেখাতে চাইলে (যেমন Tab কী)
 * shifted     = শিফট চাপা অবস্থায় অক্ষর
 * hold        = লং-প্রেসের অক্ষর (কীর ডান-উপরে ছোট করে দেখায়)
 * holdShifted = শিফট চাপা অবস্থায় লং-প্রেসের অক্ষর
 */
data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val shifted: String? = null,
    val hold: String? = null,
    val holdShifted: String? = null,
    val display: String? = null
)

object Layouts {

    private const val EN_DIGITS = "1234567890"
    private const val BN_DIGITS = "১২৩৪৫৬৭৮৯০"
    private const val ZWJ = "\u200D"

    /** জাতীয় লেআউটের একটি কী: স্বাভাবিক, শিফট, লং-প্রেস, শিফট-লং-প্রেস */
    private class Jt(val n: String, val s: String?, val h: String?, val hs: String? = null)

    // রেফারেন্স স্ক্রিনশট থেকে তৈরি। অস্পষ্ট কী: ্ এর শিফট (ৗ) ও র এর শিফট (্র)।
    private val JT_TOP = listOf(
        Jt("ঙ", "ং", "ং"), Jt("য", "য়", "য়"), Jt("ড", "ঢ", "ঢ"), Jt("প", "ফ", "ফ"),
        Jt("ট", "ঠ", "ঠ"), Jt("চ", "ছ", "ছ"), Jt("জ", "ঝ", "ঝ"), Jt("হ", "ঞ", "ঞ"),
        Jt("গ", "ঘ", "ঘ"), Jt("ড়", "ঢ়", "ঢ়")
    )
    private val JT_MID = listOf(
        Jt("ৃ", "ঋ", "ঋ"), Jt("ু", "ূ", "উ", "ঊ"), Jt("ি", "ী", "ই", "ঈ"), Jt("ব", "ভ", "ভ"),
        Jt("্", "ৗ", null), Jt("া", "অ", "আ"), Jt("ক", "খ", "খ"), Jt("ত", "থ", "ৎ"),
        Jt("দ", "ধ", "ধ")
    )
    private val JT_BOT = listOf(
        Jt("ঁ", "ঃ", "ঃ"), Jt("ো", "ৌ", "ও", "ঔ"), Jt("ে", "ৈ", "এ", "ঐ"), Jt("র", "্র", "ল"),
        Jt("ন", "ণ", "ণ"), Jt("স", "ষ", "ষ"), Jt("ম", "শ", "শ")
    )

    private const val LATIN_TOP = "qwertyuiop"
    private const val LATIN_MID = "asdfghjkl"
    private const val LATIN_BOT = "zxcvbnm"
    private val MID_HINTS = listOf("@", "#", "&", "*", "-", "!", "?", "(", ")")
    private val BOT_HINTS = mapOf('z' to "\"", 'b' to "'", 'n' to ":", 'm' to "/")

    private fun jt(j: Jt) = Key(j.n, shifted = j.s, hold = j.h, holdShifted = j.hs)
    private fun latin(c: Char, hint: String?) = Key(c.toString(), hold = hint, holdShifted = hint)
    private fun spacer() = Key("", KeyType.SPACER, 0.5f)
    private fun shiftKey() = Key("⇧", KeyType.SHIFT, 1.5f)
    private fun backKey(w: Float = 1.5f) = Key("⌫", KeyType.BACKSPACE, w)

    /** বাংলা সংখ্যা দেখালে ইংরেজি সংখ্যা লং-প্রেসে, আর উল্টোটা */
    private fun digitKeys(bn: Boolean): List<Key> = (0 until 10).map { i ->
        val shown = if (bn) BN_DIGITS[i] else EN_DIGITS[i]
        val other = if (bn) EN_DIGITS[i] else BN_DIGITS[i]
        Key(shown.toString(), hold = other.toString(), holdShifted = other.toString())
    }

    private fun letterBottom(bangla: Boolean): List<Key> = listOf(
        Key(if (bangla) "?১২৩" else "?123", KeyType.SYMBOLS, 1.4f),
        Key("😊", KeyType.EMOJI, 1f),
        Key(","),
        Key(" ", KeyType.SPACE, 4.2f),
        Key(if (bangla) "।" else ".", hold = if (bangla) "." else null, holdShifted = if (bangla) "." else null),
        Key("↵", KeyType.ENTER, 1.5f)
    )

    private fun symbolBottom(bangla: Boolean): List<Key> = listOf(
        Key(if (bangla) "অকখ" else "ABC", KeyType.SYMBOLS, 1.4f),
        Key(","),
        Key(" ", KeyType.SPACE, 4.2f),
        Key("."),
        Key("↵", KeyType.ENTER, 1.5f)
    )

    fun letters(mode: InputMode, numberRow: Boolean, banglaDigits: Boolean): List<List<Key>> {
        val bangla = mode != InputMode.ENGLISH
        val rows = mutableListOf<List<Key>>()

        if (numberRow) rows += digitKeys(bangla && banglaDigits)

        if (mode == InputMode.JATIYA) {
            rows += JT_TOP.map { jt(it) }
            rows += listOf(spacer()) + JT_MID.map { jt(it) } + listOf(spacer())
            rows += listOf(shiftKey()) + JT_BOT.map { jt(it) } + listOf(backKey())
        } else {
            val dig = if (bangla && banglaDigits) BN_DIGITS else EN_DIGITS
            rows += LATIN_TOP.mapIndexed { i, c -> latin(c, if (numberRow) null else dig[i].toString()) }
            rows += listOf(spacer()) +
                    LATIN_MID.mapIndexed { i, c -> latin(c, MID_HINTS[i]) } + listOf(spacer())
            rows += listOf(shiftKey()) + LATIN_BOT.map { c -> latin(c, BOT_HINTS[c]) } +
                    listOf(backKey())
        }
        rows += letterBottom(bangla)
        return rows
    }

    /** সিম্বল পেজ ১: সংখ্যা ও সাধারণ চিহ্ন */
    fun symbols1(bangla: Boolean): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        rows += digitKeys(bangla)
        rows += listOf(
            Key("@"), Key("#"), Key("৳", hold = "$", holdShifted = "$"), Key("%"), Key("&"),
            Key("*", hold = "★", holdShifted = "★"), Key("-", hold = "_", holdShifted = "_"),
            Key("+"), Key("(", hold = "<", holdShifted = "<"), Key(")", hold = ">", holdShifted = ">")
        )
        rows += listOf(Key("=\\<", KeyType.MORE, 1.4f)) +
                listOf(Key("!"), Key("\""), Key("'"),
                    Key(":", hold = if (bangla) "ঃ" else null, holdShifted = if (bangla) "ঃ" else null),
                    Key(";"), Key("/"), Key("?")) +
                listOf(backKey(1.4f))
        rows += symbolBottom(bangla)
        return rows
    }

    /** সিম্বল পেজ ২: গাণিতিক ও বিশেষ চিহ্ন */
    fun symbols2(bangla: Boolean): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        rows += listOf(
            Key("~"), Key("`"), Key("|"), Key("€"), Key("√"), Key("π", hold = "Π", holdShifted = "Π"),
            Key("÷"), Key("×"), Key("{"), Key("}")
        )
        rows += listOf(
            Key("\t", display = "→|"), Key("£"), Key("$"), Key("%"),
            Key("^", hold = "→", holdShifted = "→"), Key("°", hold = "•", holdShifted = "•"),
            Key("_"), Key("=", hold = "≠", holdShifted = "≠"), Key("["), Key("]")
        )
        rows += listOf(Key(if (bangla) "?১২৩" else "?123", KeyType.SYM1, 1.4f)) +
                listOf(Key("্য", hold = "র${ZWJ}্য", holdShifted = "র${ZWJ}্য"),
                    Key("®"), Key("©"), Key("™"), Key("\\"), Key("<"), Key(">")) +
                listOf(backKey(1.4f))
        rows += symbolBottom(bangla)
        return rows
    }
}
