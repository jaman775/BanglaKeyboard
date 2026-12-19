package com.example.banglakeyboard

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class PanelItem(
    val label: String,
    val sub: String? = null,
    val onTap: () -> Unit,
    val onLong: (() -> Unit)? = null
)

/** ইমোজি, ক্লিপবোর্ড, এডিট, টেক্সট টুলস ইত্যাদির জন্য সাধারণ প্যানেল। */
class PanelView(context: Context, private val palette: Palette) : LinearLayout(context) {

    var onClose: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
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

        // হেডার: ABC | শিরোনাম | অ্যাকশন
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(chip("ABC", 15f, palette.funcKey, palette.text) { onClose?.invoke() },
            LinearLayout.LayoutParams(dp(64), dp(38)).apply { setMargins(dp(4), dp(3), dp(4), dp(3)) })
        header.addView(TextView(context).apply {
            text = title
            textSize = 15f
            setTextColor(palette.text)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = dp(6) })
        if (action != null) {
            header.addView(chip(action.first, 14f, palette.funcKey, palette.text) { action.second() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    setMargins(dp(4), dp(3), dp(4), dp(3))
                })
        }
        addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))

        // ট্যাব
        if (tabs.isNotEmpty()) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            tabs.forEachIndexed { i, t ->
                val sel = i == selectedTab
                row.addView(
                    chip(t, 18f, if (sel) palette.accent else palette.key,
                        if (sel) palette.accentText else palette.text) { onTab?.invoke(i) },
                    LinearLayout.LayoutParams(dp(52), dp(38)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                )
            }
            val hs = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }
            addView(hs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))
        }

        // আইটেম গ্রিড
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        val emojiLike = columns >= 6
        for (rowItems in items.chunked(columns)) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (item in rowItems) {
                val text = if (item.sub != null) "${item.label}  ${item.sub}" else item.label
                val c = chip(text, if (emojiLike) 24f else 15f, palette.key, palette.text) { item.onTap() }
                val longTap = item.onLong
                if (longTap != null) {
                    c.setOnLongClickListener { longTap(); true }
                }
                if (!emojiLike) {
                    c.maxLines = 2
                    c.ellipsize = TextUtils.TruncateAt.END
                }
                row.addView(c, LinearLayout.LayoutParams(0, if (emojiLike) dp(44) else ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            // খালি ঘর পূরণ
            repeat(columns - rowItems.size) {
                row.addView(View(context), LinearLayout.LayoutParams(0, dp(1), 1f))
            }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val scroll = ScrollView(context).apply { addView(col) }
        addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun chip(text: String, sp: Float, bg: Int, fg: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            this.text = text
            textSize = sp
            setTextColor(fg)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadius = 8f * density
            }
            setOnClickListener { onClick() }
        }
}
