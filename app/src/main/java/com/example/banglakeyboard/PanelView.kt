package com.example.banglakeyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class PanelItem(
    val label: String,
    val sub: String? = null,
    val onTap: () -> Unit,
    val onLong: (() -> Unit)? = null
)

/**
 * ইমোজি, ক্লিপবোর্ড, এডিট, টেক্সট টুলস ইত্যাদির জন্য সাধারণ প্যানেল।
 * ট্যাব থাকলে (ইমোজি): উপরে আইকন-ট্যাব, নিচে [ABC … ⌫] বার।
 * ট্যাব না থাকলে: উপরে [ABC শিরোনাম অ্যাকশন] বার।
 */
class PanelView(context: Context, private val palette: Palette) : LinearLayout(context) {

    var onClose: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    init {
        orientation = VERTICAL
        if (!palette.isGradient) setBackgroundColor(palette.background)
    }

    fun show(
        title: String,
        items: List<PanelItem>,
        columns: Int,
        action: Pair<String, () -> Unit>? = null,
        tabs: List<String> = emptyList(),
        selectedTab: Int = 0,
        onTab: ((Int) -> Unit)? = null
    ) {
        removeAllViews()
        val hasTabs = tabs.isNotEmpty()

        if (hasTabs) {
            addView(tabRow(tabs, selectedTab, onTab),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        } else {
            addView(bar(title, action, titleInMiddle = true),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        }

        // আইটেম গ্রিড
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        val emojiLike = columns >= 6
        for (rowItems in items.chunked(columns)) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (item in rowItems) {
                val text = if (item.sub != null) "${item.label}  ${item.sub}" else item.label
                val c = chip(
                    text, if (emojiLike) 26f else 15f,
                    if (emojiLike) Color.TRANSPARENT else palette.key, palette.text
                ) { item.onTap() }
                val longTap = item.onLong
                if (longTap != null) {
                    c.setOnLongClickListener { longTap(); true }
                }
                if (!emojiLike) {
                    c.maxLines = 2
                    c.ellipsize = TextUtils.TruncateAt.END
                }
                row.addView(
                    c,
                    LinearLayout.LayoutParams(
                        0, if (emojiLike) dp(46) else ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                )
            }
            repeat(columns - rowItems.size) {
                row.addView(View(context), LinearLayout.LayoutParams(0, dp(1), 1f))
            }
            col.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val scroll = ScrollView(context).apply { addView(col) }
        addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        if (hasTabs) {
            addView(bar(title, action, titleInMiddle = true),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
        }
    }

    private fun tabRow(tabs: List<String>, selected: Int, onTab: ((Int) -> Unit)?): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tabs.forEachIndexed { i, t ->
            val sel = i == selected
            val tv = TextView(context).apply {
                text = t
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(palette.text)
                alpha = if (sel) 1f else 0.5f
                if (sel) {
                    background = GradientDrawable().apply {
                        setColor(palette.key)
                        cornerRadius = 10f * density
                    }
                }
                setOnClickListener { onTab?.invoke(i) }
            }
            row.addView(
                tv,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                    .apply { setMargins(dp(1), dp(3), dp(1), dp(3)) }
            )
        }
        return row
    }

    /** [ABC] [শিরোনাম] [অ্যাকশন] */
    private fun bar(title: String, action: Pair<String, () -> Unit>?, titleInMiddle: Boolean): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            chip("ABC", 16f, Color.TRANSPARENT, palette.text) { onClose?.invoke() }
                .apply { typeface = Typeface.DEFAULT_BOLD },
            LinearLayout.LayoutParams(dp(72), dp(38)).apply { setMargins(dp(4), dp(3), dp(4), dp(3)) }
        )
        header.addView(
            TextView(context).apply {
                text = title
                textSize = 14f
                setTextColor(palette.text)
                alpha = 0.8f
                gravity = if (titleInMiddle) Gravity.CENTER else Gravity.CENTER_VERTICAL
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        )
        if (action != null) {
            header.addView(
                chip(action.first, 16f, palette.key, palette.text) { action.second() },
                LinearLayout.LayoutParams(dp(64), dp(38)).apply { setMargins(dp(4), dp(3), dp(4), dp(3)) }
            )
        }
        return header
    }

    private fun chip(text: String, sp: Float, bg: Int, fg: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            this.text = text
            textSize = sp
            setTextColor(fg)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            if (bg != Color.TRANSPARENT) {
                background = GradientDrawable().apply {
                    setColor(bg)
                    cornerRadius = 8f * density
                }
            }
            setOnClickListener { onClick() }
        }
}
