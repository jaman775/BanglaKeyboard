package com.example.banglakeyboard

import java.text.Normalizer
import java.time.LocalDate
import java.time.Year
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** ইংরেজি ↔ বাংলা সংখ্যা */
object BnDigits {
    private const val EN = "0123456789"
    private const val BN = "০১২৩৪৫৬৭৮৯"

    fun toBangla(s: String): String = buildString {
        for (c in s) {
            val i = EN.indexOf(c)
            append(if (i >= 0) BN[i] else c)
        }
    }

    fun toEnglish(s: String): String = buildString {
        for (c in s) {
            val i = BN.indexOf(c)
            append(if (i >= 0) EN[i] else c)
        }
    }

    /** ইংরেজি সংখ্যা থাকলে বাংলায়, নইলে ইংরেজিতে */
    fun swap(s: String): String =
        if (s.any { it in '0'..'9' }) toBangla(s) else toEnglish(s)
}

/** স্টাইলিশ ইউনিকোড ফন্ট (শুধু A–Z, a–z) */
object FontStyles {
    enum class Style { BOLD, ITALIC, SCRIPT, MONO, CIRCLED }

    private fun cp(style: Style, idx: Int, upper: Boolean): Int = when (style) {
        Style.BOLD -> (if (upper) 0x1D400 else 0x1D41A) + idx
        Style.ITALIC ->
            if (!upper && idx == 7) 0x210E
            else (if (upper) 0x1D434 else 0x1D44E) + idx
        Style.SCRIPT -> (if (upper) 0x1D4D0 else 0x1D4EA) + idx
        Style.MONO -> (if (upper) 0x1D670 else 0x1D68A) + idx
        Style.CIRCLED -> (if (upper) 0x24B6 else 0x24D0) + idx
    }

    fun convert(text: String, style: Style): String {
        val sb = StringBuilder()
        for (ch in text) {
            when (ch) {
                in 'A'..'Z' -> sb.appendCodePoint(cp(style, ch - 'A', true))
                in 'a'..'z' -> sb.appendCodePoint(cp(style, ch - 'a', false))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}

/** সাধু → চলিত (সরল শব্দ-তালিকা ভিত্তিক) */
object SadhuCholit {
    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    private val pairs: List<Pair<String, String>> by lazy {
        listOf(
            "করিতেছি" to "করছি", "করিতেছ" to "করছ", "করিতেছে" to "করছে", "করিতেছেন" to "করছেন",
            "বলিতেছি" to "বলছি", "বলিতেছে" to "বলছে", "যাইতেছি" to "যাচ্ছি", "যাইতেছে" to "যাচ্ছে",
            "খাইতেছি" to "খাচ্ছি", "দেখিতেছি" to "দেখছি", "হইতেছে" to "হচ্ছে",
            "করিয়া" to "করে", "বলিয়া" to "বলে", "দেখিয়া" to "দেখে", "খাইয়া" to "খেয়ে",
            "পাইয়া" to "পেয়ে", "লইয়া" to "নিয়ে", "দিয়া" to "দিয়ে", "হইয়া" to "হয়ে",
            "হইয়াছে" to "হয়েছে", "হইবে" to "হবে", "হইল" to "হলো",
            "গিয়াছে" to "গেছে", "গিয়াছি" to "গেছি", "আসিয়াছে" to "এসেছে", "আসিয়াছি" to "এসেছি",
            "আসিব" to "আসব", "যাইব" to "যাব", "করিব" to "করব", "বলিব" to "বলব",
            "দিব" to "দেব", "লইব" to "নেব",
            "তাহাদের" to "তাদের", "তাহাকে" to "তাকে", "তাহারা" to "তারা", "তাহার" to "তার", "তাহা" to "তা",
            "ইহা" to "এটা", "উহা" to "ওটা", "কিরূপ" to "কেমন", "এইরূপ" to "এরকম",
            "বাড়ী" to "বাড়ি", "সহিত" to "সাথে", "নিকট" to "কাছে", "পশ্চাৎ" to "পিছনে",
            "অদ্য" to "আজ", "কল্য" to "কাল"
        ).map { norm(it.first) to norm(it.second) }
            .sortedByDescending { it.first.length }
    }

    fun toCholit(text: String): String {
        var r = norm(text)
        for ((s, c) in pairs) r = r.replace(s, c)
        return r
    }
}

/** সরল ক্যালকুলেটর: "12*5+3" → 63 */
object Calc {
    private const val ALLOWED = "0123456789০১২৩৪৫৬৭৮৯.+-*/×÷() "

    fun trailingExpression(text: String): String? {
        var i = text.length
        while (i > 0 && text[i - 1] in ALLOWED) i--
        val e = text.substring(i).trim()
        val hasOp = e.any { it in "+-*/×÷" }
        val hasDigit = e.any { it in '0'..'9' || it in '০'..'৯' }
        return if (hasOp && hasDigit) e else null
    }

    fun evaluate(expr: String): Double? {
        val s = BnDigits.toEnglish(expr).replace('×', '*').replace('÷', '/').replace(" ", "")
        return try {
            val p = Parser(s)
            val v = p.parseExpr()
            if (p.pos != s.length || v.isNaN() || v.isInfinite()) null else v
        } catch (e: Exception) {
            null
        }
    }

    fun format(v: Double): String {
        if (v == floor(v) && abs(v) < 1e15) return v.toLong().toString()
        return String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }

    private class Parser(val s: String) {
        var pos = 0

        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        fun parseExpr(): Double {
            var v = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = s[pos++]
                val r = parseTerm()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (peek() == '*' || peek() == '/') {
                val op = s[pos++]
                val r = parseFactor()
                v = if (op == '*') v * r else v / r
            }
            return v
        }

        private fun parseFactor(): Double {
            val c = peek()
            if (c == '-') { pos++; return -parseFactor() }
            if (c == '+') { pos++; return parseFactor() }
            if (c == '(') {
                pos++
                val v = parseExpr()
                if (peek() != ')') throw IllegalArgumentException("missing )")
                pos++
                return v
            }
            val start = pos
            while (peek().isDigit() || peek() == '.') pos++
            if (start == pos) throw IllegalArgumentException("number expected")
            return s.substring(start, pos).toDouble()
        }
    }
}

/** বাংলাদেশের সংশোধিত বাংলা পঞ্জিকা (১৪ এপ্রিল = ১ বৈশাখ) */
object BanglaCalendar {
    private val GREG = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )
    private val BN_MONTHS = listOf(
        "বৈশাখ", "জ্যৈষ্ঠ", "আষাঢ়", "শ্রাবণ", "ভাদ্র", "আশ্বিন",
        "কার্তিক", "অগ্রহায়ণ", "পৌষ", "মাঘ", "ফাল্গুন", "চৈত্র"
    )

    /** (দিন, মাসের সূচক ০–১১, বাংলা সাল) */
    fun banglaDate(d: LocalDate): Triple<Int, Int, Int> {
        val thisStart = LocalDate.of(d.year, 4, 14)
        val startOfYear: LocalDate
        val year: Int
        if (!d.isBefore(thisStart)) {
            startOfYear = thisStart
            year = d.year - 593
        } else {
            startOfYear = LocalDate.of(d.year - 1, 4, 14)
            year = d.year - 594
        }
        var rem = ChronoUnit.DAYS.between(startOfYear, d).toInt()
        val leap = Year.isLeap((startOfYear.year + 1).toLong())
        val lens = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, if (leap) 30 else 29, 30)
        var m = 0
        while (m < 11 && rem >= lens[m]) {
            rem -= lens[m]
            m++
        }
        return Triple(rem + 1, m, year)
    }

    fun banglaText(d: LocalDate): String {
        val (day, m, y) = banglaDate(d)
        return BnDigits.toBangla("$day") + " " + BN_MONTHS[m] + " " + BnDigits.toBangla("$y")
    }

    fun gregorianText(d: LocalDate): String =
        BnDigits.toBangla("${d.dayOfMonth}") + " " + GREG[d.monthValue - 1] + " " +
                BnDigits.toBangla("${d.year}")
}
