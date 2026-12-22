package com.example.banglakeyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneticEngineTest {

    private fun nfc(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC)

    private fun check(roman: String, bangla: String) =
        assertEquals("$roman →", nfc(bangla), nfc(PhoneticEngine.convert(roman)))

    @Test fun basicWords() {
        check("ami", "আমি")
        check("tumi", "তুমি")
        check("kemon", "কেমন")
        check("desh", "দেশ")
        check("boi", "বই")
        check("kothay", "কথায়")
    }

    @Test fun anusvaraAndConjuncts() {
        check("bangla", "বাংলা")
        check("bangladesh", "বাংলাদেশ")
        check("ongko", "অঙ্ক")
        check("dhonyobad", "ধন্যবাদ")
        check("kkhoma", "ক্ষমা")
        check("shukriya", "শুক্রিয়া")
        check("hocche", "হচ্ছে")
        check("icche", "ইচ্ছে")
    }

    @Test fun capitalLetters() {
        check("tOmar", "তোমার")
        check("bhalO", "ভালো")
        check("Taka", "টাকা")
    }

    @Test fun unknownCharactersPassThrough() {
        check("", "")
        check("1", "1")
    }
}
