package com.example.banglakeyboard

import java.text.Normalizer
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextToolsTest {

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    @Test fun digits() {
        assertEquals("১২৩", BnDigits.toBangla("123"))
        assertEquals("123", BnDigits.toEnglish("১২৩"))
        assertEquals("৪৫", BnDigits.swap("45"))
        assertEquals("45", BnDigits.swap("৪৫"))
    }

    @Test fun calculator() {
        assertEquals(63.0, Calc.evaluate("12*5+3")!!, 1e-9)
        assertEquals(20.0, Calc.evaluate("(2+3)*4")!!, 1e-9)
        assertEquals(2.5, Calc.evaluate("10/4")!!, 1e-9)
        assertEquals(15.0, Calc.evaluate("১০+৫")!!, 1e-9)
        assertNull(Calc.evaluate("1/0"))
        assertNull(Calc.evaluate("2+"))
        assertEquals("12*5", Calc.trailingExpression("total 12*5"))
        assertNull(Calc.trailingExpression("hello"))
        assertEquals("63", Calc.format(63.0))
        assertEquals("2.5", Calc.format(2.5))
    }

    @Test fun banglaCalendar() {
        assertEquals(nfc("১ বৈশাখ ১৪৩৩"), nfc(BanglaCalendar.banglaText(LocalDate.of(2026, 4, 14))))
        assertEquals(nfc("৩০ চৈত্র ১৪৩২"), nfc(BanglaCalendar.banglaText(LocalDate.of(2026, 4, 13))))
        assertEquals(nfc("৪ পৌষ ১৪৩৩"), nfc(BanglaCalendar.banglaText(LocalDate.of(2026, 12, 19))))
        assertEquals("১৯ ডিসেম্বর ২০২৬", BanglaCalendar.gregorianText(LocalDate.of(2026, 12, 19)))
    }

    @Test fun fonts() {
        assertEquals(String(Character.toChars(0x1D400)), FontStyles.convert("A", FontStyles.Style.BOLD))
        assertEquals("\u210E", FontStyles.convert("h", FontStyles.Style.ITALIC))
        assertEquals("1 ", FontStyles.convert("1 ", FontStyles.Style.MONO))
    }

    @Test fun sadhuToCholit() {
        assertEquals(nfc("সে করছে"), nfc(SadhuCholit.toCholit("সে করিতেছে")))
        assertEquals(nfc("তার বাড়ি"), nfc(SadhuCholit.toCholit("তাহার বাড়ী")))
    }
}
