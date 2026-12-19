package com.example.banglakeyboard

enum class KeyType { CHAR, SHIFT, BACKSPACE, ENTER, SPACE, SYMBOLS, LANG, EMOJI, SPACER }

enum class ShiftState { OFF, ONCE, LOCK }

/** ফোনেটিক (অভ্র-স্টাইল), বিজয়-স্টাইল সরাসরি বাংলা, ইংরেজি */
enum class InputMode(val prefValue: String) {
    PHONETIC("bn"), BIJOY("bj"), ENGLISH("en");

    fun next(): InputMode = values()[(ordinal + 1) % values().size]

    companion object {
        fun from(v: String?): InputMode = values().firstOrNull { it.prefValue == v } ?: PHONETIC
    }
}

/**
 * label   = কীতে যা দেখায় (ও কমিট হয়)
 * shifted = শিফট চাপা অবস্থায় যা দেখায়/কমিট হয় (বিজয় লেআউটের জন্য)
 * hold    = লং-প্রেসে যা কমিট হয়
 */
data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val shifted: String? = null,
    val hold: String? = null
)

object Layouts {

    private const val EN_DIGITS = "1234567890"
    private const val BN_DIGITS = "১২৩৪৫৬৭৮৯০"

    // বিজয়-স্টাইল (প্রচলিত বিজয় ক্লাসিকের কাছাকাছি; কয়েকটি কী আনুমানিক)
    private val BJ_TOP = listOf(
        "ঙ" to "ং", "য" to "য়", "ড" to "ঢ", "প" to "ফ", "ট" to "ঠ",
        "চ" to "ছ", "জ" to "ঝ", "হ" to "ঞ", "গ" to "ঘ", "ড়" to "ঢ়"
    )
    private val BJ_MID = listOf(
        "ৃ" to "র্", "ু" to "ূ", "ি" to "ী", "া" to "অ", "্" to "।",
        "ব" to "ভ", "ক" to "খ", "ত" to "থ", "দ" to "ধ"
    )
    private val BJ_BOT = listOf(
        "্র" to "্য", "ও" to "ৗ", "ে" to "ৈ", "র" to "ল",
        "ন" to "ণ", "স" to "ষ", "শ" to "ঃ"
    )

    private fun chars(s: String) = s.map { Key(it.toString()) }
    private fun spacer() = Key("", KeyType.SPACER, 0.5f)
    private fun digitRow(bn: Boolean) = chars(if (bn) BN_DIGITS else EN_DIGITS)

    fun letters(mode: InputMode, numberRow: Boolean, banglaDigits: Boolean): List<List<Key>> {
        val bangla = mode != InputMode.ENGLISH
        val holdDigits = !numberRow
        val rows = mutableListOf<List<Key>>()

        if (numberRow) rows += digitRow(bangla && banglaDigits)

        if (mode == InputMode.BIJOY) {
            rows += BJ_TOP.mapIndexed { i, p ->
                Key(p.first, shifted = p.second, hold = if (holdDigits) EN_DIGITS[i].toString() else null)
            }
            rows += listOf(spacer()) + BJ_MID.map { Key(it.first, shifted = it.second) } + listOf(spacer())
            rows += listOf(Key("⇧", KeyType.SHIFT, 1.5f)) +
                    BJ_BOT.map { Key(it.first, shifted = it.second) } +
                    listOf(Key("⌫", KeyType.BACKSPACE, 1.5f))
        } else {
            val top = "qwertyuiop"
            rows += top.mapIndexed { i, c ->
                Key(c.toString(), hold = if (holdDigits) EN_DIGITS[i].toString() else null)
            }
            rows += listOf(spacer()) + chars("asdfghjkl") + listOf(spacer())
            rows += listOf(Key("⇧", KeyType.SHIFT, 1.5f)) + chars("zxcvbnm") +
                    listOf(Key("⌫", KeyType.BACKSPACE, 1.5f))
        }

        val langLabel = when (mode) {
            InputMode.PHONETIC -> "বাং"
            InputMode.BIJOY -> "বিজয়"
            InputMode.ENGLISH -> "EN"
        }
        rows += listOf(
            Key("?123", KeyType.SYMBOLS, 1.3f),
            Key("😊", KeyType.EMOJI, 1f),
            Key(langLabel, KeyType.LANG, 1.2f),
            Key(",", hold = "?"),
            Key(" ", KeyType.SPACE, 3.5f),
            Key(if (bangla) "।" else ".", hold = if (bangla) "." else "!"),
            Key("↵", KeyType.ENTER, 1.4f)
        )
        return rows
    }

    fun symbols(bangla: Boolean, banglaDigits: Boolean): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        rows += digitRow(bangla && banglaDigits)
        rows += listOf(spacer()) + chars("@#৳%&-+()") + listOf(spacer())
        rows += chars(if (bangla) "ঁৎঃ\"':;!?" else "_=*\"':;!?") +
                listOf(Key("⌫", KeyType.BACKSPACE, 1.5f))
        rows += listOf(
            Key("ABC", KeyType.SYMBOLS, 1.5f),
            Key(","),
            Key(" ", KeyType.SPACE, 3f),
            Key("।"),
            Key("."),
            Key("↵", KeyType.ENTER, 1.5f)
        )
        return rows
    }
}
