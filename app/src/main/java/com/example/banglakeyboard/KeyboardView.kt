package com.example.banglakeyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import kotlin.math.abs

/**
 * নিজে আঁকা কীবোর্ড ভিউ: মাল্টি-টাচ, লং-প্রেস, ব্যাকস্পেস রিপিট,
 * স্পেসবারে সোয়াইপ করে কার্সর সরানো, থিম ও কাস্টম ব্যাকগ্রাউন্ড ছবি।
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onKey(key: Key, repeatCount: Int)
        fun onLongPress(key: Key)
        fun onSpaceSwipe(steps: Int)
    }

    var listener: Listener? = null
    var vibeLevel = 2
    var sound = false

    var palette: Palette = Palette.forContext(context)
        set(value) { field = value; invalidate() }
    var backgroundBitmap: Bitmap? = null
        set(value) { field = value; invalidate() }
    var rowHeightDp: Float = 50f
        set(value) { field = value; requestLayout(); buildRects(); invalidate() }

    var shiftState: ShiftState = ShiftState.OFF
        set(value) { field = value; invalidate() }
    var spaceLabel: String = ""
        set(value) { field = value; invalidate() }
    var enterLabel: String = "↵"
        set(value) { field = value; invalidate() }

    private class KeyBox(
        val key: Key,
        val row: Int,
        val left: Float,
        val right: Float,
        val draw: RectF
    )

    private class Ptr(var key: Key, val startX: Float) {
        var lastStepX = startX
        var consumed = false
        var swiping = false
    }

    private val density = resources.displayMetrics.density
    private val rowHeight: Float
        get() {
            val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            return rowHeightDp * density * (if (land) 0.82f else 1f)
        }
    private val padTop = 4f * density
    private val padBottom = 6f * density
    private val gap = 3f * density
    private val radius = 8f * density

    private var rows: List<List<Key>> = emptyList()
    private val boxes = ArrayList<KeyBox>()
    private val active = HashMap<Int, Ptr>()
    private val longPressRunnables = HashMap<Int, Runnable>()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private val handler = Handler(Looper.getMainLooper())
    private var repeatKey: Key? = null
    private var repeatCount = 0
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val k = repeatKey ?: return
            repeatCount++
            listener?.onKey(k, repeatCount)
            handler.postDelayed(this, 45)
        }
    }

    // ---------------------------------------------------------------- TalkBack

    private val a11y = object : ExploreByTouchHelper(this) {
        override fun getVirtualViewAt(x: Float, y: Float): Int {
            val i = boxes.indexOfFirst { it.key.type != KeyType.SPACER && it.draw.contains(x, y) }
            return if (i >= 0) i else INVALID_ID
        }

        override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
            boxes.forEachIndexed { i, b ->
                if (b.key.type != KeyType.SPACER) virtualViewIds.add(i)
            }
        }

        override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
            val b = boxes.getOrNull(id)
            if (b == null) {
                node.contentDescription = ""
                node.setBoundsInParent(Rect(0, 0, 1, 1))
                return
            }
            node.contentDescription = describe(b.key)
            node.setBoundsInParent(
                Rect(b.draw.left.toInt(), b.draw.top.toInt(), b.draw.right.toInt(), b.draw.bottom.toInt())
            )
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        }

        override fun onPerformActionForVirtualView(id: Int, action: Int, args: Bundle?): Boolean {
            if (action == AccessibilityNodeInfoCompat.ACTION_CLICK) {
                boxes.getOrNull(id)?.let { listener?.onKey(it.key, 0) }
                return true
            }
            return false
        }
    }

    init {
        ViewCompat.setAccessibilityDelegate(this, a11y)
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        a11y.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun describe(k: Key): String = when (k.type) {
        KeyType.SHIFT -> context.getString(R.string.acc_shift)
        KeyType.BACKSPACE -> context.getString(R.string.acc_backspace)
        KeyType.SPACE -> context.getString(R.string.acc_space)
        KeyType.LANG -> context.getString(R.string.acc_language)
        KeyType.EMOJI -> context.getString(R.string.acc_emoji)
        KeyType.ENTER -> enterLabel
        else -> labelFor(k)
    }

    fun heightForRows(n: Int): Int = (padTop + padBottom + n * rowHeight).toInt()

    fun setLayout(newRows: List<List<Key>>) {
        stopRepeat()
        cancelAllLongPress()
        active.clear()
        rows = newRows
        a11y.invalidateRoot()
        requestLayout()
        buildRects()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), heightForRows(rows.size))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildRects()
    }

    private fun buildRects() {
        boxes.clear()
        if (width == 0) return
        val side = 3f * density
        val usable = width - 2 * side
        val rh = rowHeight
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val unit = usable / total
            var x = side
            val top = padTop + r * rh
            for (k in row) {
                val w = k.weight * unit
                val rect = RectF(x + gap / 2, top + gap / 2, x + w - gap / 2, top + rh - gap / 2)
                boxes.add(KeyBox(k, r, x, x + w, rect))
                x += w
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = backgroundBitmap
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
            canvas.drawColor(0x55000000)
        } else {
            canvas.drawColor(palette.background)
        }

        for (b in boxes) {
            val k = b.key
            if (k.type == KeyType.SPACER) continue

            val pressed = active.values.any { it.key === k }
            val accent = k.type == KeyType.ENTER ||
                    (k.type == KeyType.SHIFT && shiftState != ShiftState.OFF)
            val func = k.type != KeyType.CHAR && k.type != KeyType.SPACE

            bgPaint.color = when {
                pressed -> palette.pressed
                accent -> palette.accent
                func -> palette.funcKey
                else -> palette.key
            }
            if (bmp != null) bgPaint.alpha = 190
            canvas.drawRoundRect(b.draw, radius, radius, bgPaint)

            val raw = labelFor(k)
            textPaint.color = if (accent && !pressed) palette.accentText else palette.text
            textPaint.textSize = (if (raw.codePointCount(0, raw.length) <= 1) 22f else 14f) * density
            val label = displayLabel(raw)
            val y = b.draw.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(label, b.draw.centerX(), y, textPaint)

            // লং-প্রেস ইঙ্গিত (ছোট অক্ষর, ডান-উপরে)
            val hint = k.hold
            if (hint != null && k.type == KeyType.CHAR && hint.length == 1) {
                textPaint.textSize = 10f * density
                textPaint.alpha = 140
                canvas.drawText(
                    displayLabel(hint),
                    b.draw.right - 9f * density,
                    b.draw.top + 13f * density,
                    textPaint
                )
                textPaint.alpha = 255
            }
        }
    }

    private fun labelFor(k: Key): String = when (k.type) {
        KeyType.SPACE -> spaceLabel
        KeyType.ENTER -> enterLabel
        KeyType.SHIFT -> if (shiftState == ShiftState.LOCK) "⇪" else "⇧"
        KeyType.CHAR -> when {
            shiftState != ShiftState.OFF && k.shifted != null -> k.shifted
            shiftState != ShiftState.OFF && k.label.length == 1 && k.label[0] in 'a'..'z' ->
                k.label.uppercase()
            else -> k.label
        }
        else -> k.label
    }

    /** কার/হসন্ত একা থাকলে আগে ◌ বসিয়ে দেখানো */
    private fun displayLabel(s: String): String {
        if (s.isEmpty()) return s
        val t = Character.getType(s[0])
        return if (t == Character.NON_SPACING_MARK.toInt() ||
            t == Character.COMBINING_SPACING_MARK.toInt()
        ) "\u25CC$s" else s
    }

    private fun keyAt(x: Float, y: Float): Key? {
        if (boxes.isEmpty() || rows.isEmpty()) return null
        val row = ((y - padTop) / rowHeight).toInt().coerceIn(0, rows.lastIndex)
        val cx = x.coerceIn(0f, width - 1f)
        return boxes.firstOrNull {
            it.row == row && cx >= it.left && cx < it.right && it.key.type != KeyType.SPACER
        }?.key
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                keyAt(e.getX(i), e.getY(i))?.let { press(e.getPointerId(i), it, e.getX(i)) }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val p = active[id]
                    val x = e.getX(i)

                    // স্পেসবারে ডানে-বামে টেনে কার্সর সরানো
                    if (p != null && p.key.type == KeyType.SPACE) {
                        val step = 22f * density
                        if (p.swiping || abs(x - p.startX) > step) {
                            p.swiping = true
                            p.consumed = true
                            val steps = ((x - p.lastStepX) / step).toInt()
                            if (steps != 0) {
                                listener?.onSpaceSwipe(steps)
                                p.lastStepX += steps * step
                            }
                        }
                        continue
                    }

                    val k = keyAt(x, e.getY(i))
                    if (k !== p?.key) {
                        if (p != null) cancelKey(id)
                        if (k != null) press(id, k, x)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                release(e.getPointerId(e.actionIndex))
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                stopRepeat()
                cancelAllLongPress()
                active.clear()
                invalidate()
            }
        }
        return true
    }

    private fun press(id: Int, key: Key, x: Float) {
        val p = Ptr(key, x)
        active[id] = p
        Haptics.buzz(context, vibeLevel)
        if (sound) playSoundEffect(SoundEffectConstants.CLICK)
        if (key.type == KeyType.BACKSPACE) {
            listener?.onKey(key, 0)
            startRepeat(key)
        } else if (key.hold != null) {
            val r = Runnable {
                val cur = active[id]
                if (cur === p && !p.consumed) {
                    p.consumed = true
                    if (vibeLevel > 0) Haptics.buzz(context, 3)
                    listener?.onLongPress(p.key)
                }
            }
            longPressRunnables[id] = r
            handler.postDelayed(r, 380)
        }
        invalidate()
    }

    private fun cancelKey(id: Int) {
        val p = active.remove(id)
        longPressRunnables.remove(id)?.let { handler.removeCallbacks(it) }
        if (p?.key?.type == KeyType.BACKSPACE) stopRepeat()
        invalidate()
    }

    private fun release(id: Int) {
        val p = active.remove(id) ?: return
        longPressRunnables.remove(id)?.let { handler.removeCallbacks(it) }
        when {
            p.key.type == KeyType.BACKSPACE -> stopRepeat()
            !p.consumed -> listener?.onKey(p.key, 0)
        }
    }

    private fun cancelAllLongPress() {
        longPressRunnables.values.forEach { handler.removeCallbacks(it) }
        longPressRunnables.clear()
    }

    private fun startRepeat(k: Key) {
        repeatKey = k
        repeatCount = 0
        handler.removeCallbacks(repeatRunnable)
        handler.postDelayed(repeatRunnable, 400)
    }

    private fun stopRepeat() {
        repeatKey = null
        handler.removeCallbacks(repeatRunnable)
    }

    override fun onDetachedFromWindow() {
        stopRepeat()
        cancelAllLongPress()
        super.onDetachedFromWindow()
    }
}
