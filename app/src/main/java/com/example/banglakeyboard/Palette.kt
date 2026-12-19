package com.example.banglakeyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

class Palette(
    val background: Int,
    val key: Int,
    val funcKey: Int,
    val pressed: Int,
    val text: Int,
    val accent: Int,
    val accentText: Int
) {
    companion object {
        val THEME_VALUES = listOf("system", "light", "dark", "amoled", "blue", "green", "pink")

        private fun c(hex: String) = Color.parseColor(hex)

        private val LIGHT by lazy {
            Palette(c("#E8EAED"), c("#FFFFFF"), c("#C7CBD1"), c("#BFC5CC"), c("#1F1F1F"), c("#1A73E8"), c("#FFFFFF"))
        }
        private val DARK by lazy {
            Palette(c("#202124"), c("#3C4043"), c("#2B2D30"), c("#5F6368"), c("#E8EAED"), c("#8AB4F8"), c("#202124"))
        }
        private val AMOLED by lazy {
            Palette(c("#000000"), c("#1A1A1A"), c("#0F0F0F"), c("#3A3A3A"), c("#EEEEEE"), c("#8AB4F8"), c("#000000"))
        }
        private val BLUE by lazy {
            Palette(c("#1E3A5F"), c("#2F5B8E"), c("#244A75"), c("#4577AD"), c("#FFFFFF"), c("#FFC107"), c("#1F1F1F"))
        }
        private val GREEN by lazy {
            Palette(c("#1B4332"), c("#2D6A4F"), c("#245A42"), c("#40916C"), c("#FFFFFF"), c("#F4A261"), c("#1F1F1F"))
        }
        private val PINK by lazy {
            Palette(c("#FCE4EC"), c("#FFFFFF"), c("#F8BBD0"), c("#F48FB1"), c("#4A1424"), c("#D81B60"), c("#FFFFFF"))
        }

        fun forContext(context: Context, theme: String = "system"): Palette {
            val night = (context.resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return when (theme) {
                "light" -> LIGHT
                "dark" -> DARK
                "amoled" -> AMOLED
                "blue" -> BLUE
                "green" -> GREEN
                "pink" -> PINK
                else -> if (night) DARK else LIGHT
            }
        }
    }
}
