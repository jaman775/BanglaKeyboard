package com.example.banglakeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** সেটিংসে থিমের ছোট প্রিভিউ: সাজেশন বার, তিন সারি কী ও এন্টার কী। */
class ThemePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var theme: String = "gradient"
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        val pal = Palette.forContext(context, theme)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()

        if (pal.isGradient) {
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(pal.gradientTop, pal.gradientMid, pal.gradientBottom),
                null, Shader.TileMode.CLAMP
            )
        } else {
            paint.shader = null
            paint.color = pal.background
        }
        canvas.drawRoundRect(0f, 0f, w, h, 12 * d, 12 * d, paint)
        paint.shader = null

        text.color = pal.text
        text.textSize = 14 * d
        canvas.drawText("আমি      আমার      আমরা", w / 2, 22 * d, text)

        val rows = listOf("ঙযডপটচজহগড", "ৃুিবঁাকতদ", "োেরনসম")
        val top = 34 * d
        val rowH = (h - top - 6 * d) / rows.size
        val gap = 3 * d
        border.strokeWidth = d
        border.color = pal.keyBorder

        rows.forEachIndexed { r, letters ->
            val last = r == rows.lastIndex
            val keys = letters.length + (if (last) 1 else 0)
            val kw = (w - 2 * gap) / keys
            for (i in 0 until keys) {
                val accent = last && i == keys - 1
                val l = gap + i * kw
                val t = top + r * rowH
                paint.color = if (accent) pal.accent else pal.key
                canvas.drawRoundRect(
                    l + gap / 2, t + gap / 2, l + kw - gap / 2, t + rowH - gap / 2,
                    6 * d, 6 * d, paint
                )
                if (pal.keyBorder != 0) {
                    canvas.drawRoundRect(
                        l + gap / 2, t + gap / 2, l + kw - gap / 2, t + rowH - gap / 2,
                        6 * d, 6 * d, border
                    )
                }
                text.color = if (accent) pal.accentText else pal.text
                text.textSize = 16 * d
                val raw = if (accent) "↵" else letters[i].toString()
                val shown = if (!accent && Character.getType(raw[0]) != Character.OTHER_LETTER.toInt())
                    "\u25CC$raw" else raw
                val y = t + rowH / 2 - (text.descent() + text.ascent()) / 2
                canvas.drawText(shown, l + kw / 2, y, text)
            }
        }
    }
}
