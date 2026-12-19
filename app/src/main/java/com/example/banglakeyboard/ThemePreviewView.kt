package com.example.banglakeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** সেটিংসে থিমের ছোট প্রিভিউ: সাজেশন বার, তিন সারি কী ও এন্টার কী। */
class ThemePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var theme: String = "system"
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        val pal = Palette.forContext(context, theme)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()

        paint.color = pal.background
        canvas.drawRoundRect(0f, 0f, w, h, 12 * d, 12 * d, paint)

        text.color = pal.text
        text.textSize = 14 * d
        canvas.drawText("আমি      আমার      আমরা", w / 2, 22 * d, text)

        val rows = listOf("কখগঘঙচছজঝঞ", "অআইঈউঊঋএঐ", "ওঔটঠডঢণ")
        val top = 34 * d
        val rowH = (h - top - 6 * d) / rows.size
        val gap = 3 * d
        text.textSize = 16 * d

        rows.forEachIndexed { r, letters ->
            val keys = letters.length + (if (r == rows.lastIndex) 1 else 0)
            val kw = (w - 2 * gap) / keys
            for (i in 0 until keys) {
                val accent = r == rows.lastIndex && i == keys - 1
                val l = gap + i * kw
                val t = top + r * rowH
                paint.color = if (accent) pal.accent else pal.key
                canvas.drawRoundRect(
                    l + gap / 2, t + gap / 2, l + kw - gap / 2, t + rowH - gap / 2,
                    6 * d, 6 * d, paint
                )
                text.color = if (accent) pal.accentText else pal.text
                val label = if (accent) "↵" else letters[i].toString()
                val y = t + rowH / 2 - (text.descent() + text.ascent()) / 2
                canvas.drawText(label, l + kw / 2, y, text)
            }
        }
    }
}
