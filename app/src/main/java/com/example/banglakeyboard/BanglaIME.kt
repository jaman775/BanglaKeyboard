package com.example.banglakeyboard

import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import java.io.File
import java.time.LocalDate

class BanglaIME : InputMethodService(), KeyboardView.Listener {

    private enum class Page { LETTERS, SYMBOLS1, SYMBOLS2 }

    /** সাজেশন বারের একটি ঘরে ট্যাপ করলে যা হবে */
    private class Slot(
        val commit: String,
        val appendSpace: Boolean,
        val deleteBefore: Int = 0,
        val isWord: Boolean = true
    )

    private lateinit var keyboardView: KeyboardView
    private lateinit var panel: PanelView
    private lateinit var suggestionRow: View
    private lateinit var toolsScroll: View
    private var suggestionSlots: List<TextView> = emptyList()

    private lateinit var engine: SuggestionEngine
    private lateinit var clipStore: ClipboardStore
    private lateinit var emoji: EmojiData
    private val prefs by lazy { Prefs.get(this) }

    private var viewStamp = ""
    private var userMode = InputMode.PHONETIC
    private var page = Page.LETTERS
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L
    private var lastSpaceTime = 0L

    private var directMode = false      // পাসওয়ার্ড, ইমেইল, URL, নাম্বার: সরাসরি লেখা
    private var isNumericField = false
    private var noLearn = false
    private var showSuggestions = true

    /** ফোনেটিক ইনপুটের কাঁচা রোমান অক্ষর (যেমন "ami") */
    private val buf = StringBuilder()
    private var lastWord = ""
    private var shortcuts: Map<String, String> = emptyMap()

    private var lastClipText: String? = null
    private var lastClipTime = 0L
    private var pendingVoice: String? = null

    private val effectiveMode: InputMode
        get() = if (directMode) InputMode.ENGLISH else userMode

    private val otpRegex = Regex("^\\d{4,8}$")
    private val phoneRegex = Regex("^\\+?[\\d\\s-]{9,16}$")

    // ---------------------------------------------------------------- লাইফসাইকেল

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { onClipChanged() }

    private val voiceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val t = intent?.getStringExtra(VoiceActivity.EXTRA_TEXT) ?: return
            val ic = currentInputConnection
            if (ic != null) ic.commitText("$t ", 1) else pendingVoice = t
        }
    }

    override fun onCreate() {
        super.onCreate()
        engine = SuggestionEngine(this)
        clipStore = ClipboardStore(this)
        emoji = EmojiData(this)
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .addPrimaryClipChangedListener(clipListener)
        } catch (e: Exception) {
            // উপেক্ষা
        }
        ContextCompat.registerReceiver(
            this, voiceReceiver, IntentFilter(VoiceActivity.ACTION_RESULT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onDestroy() {
        engine.flush()
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .removePrimaryClipChangedListener(clipListener)
            unregisterReceiver(voiceReceiver)
        } catch (e: Exception) {
            // উপেক্ষা
        }
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun currentStamp(): String =
        (prefs.getString(Prefs.THEME, "gradient") ?: "gradient") + "|" +
                File(filesDir, "kb_bg.jpg").lastModified()

    private fun loadBackground(): Bitmap? {
        val f = File(filesDir, "kb_bg.jpg")
        return if (f.exists()) try {
            BitmapFactory.decodeFile(f.path)
        } catch (e: Exception) {
            null
        } else null
    }

    private fun rounded(color: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = 8f * resources.displayMetrics.density
    }

    private fun iconButton(label: String, palette: Palette, desc: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            contentDescription = desc
            setOnClickListener { onClick() }
        }

    override fun onCreateInputView(): View {
        val theme = prefs.getString(Prefs.THEME, "gradient") ?: "gradient"
        val palette = Palette.forContext(this, theme)
        viewStamp = currentStamp()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        palette.applyTo(root)

        // উপরের বার: [⋯] [সাজেশন | টুলস] [🎤]
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(
            iconButton("⋯", palette, getString(R.string.tool_more)) { toggleTools() },
            LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val frame = FrameLayout(this)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val slots = ArrayList<TextView>()
        for (i in 0 until 3) {
            if (i > 0) {
                val sep = View(this)
                sep.setBackgroundColor((palette.text and 0x00FFFFFF) or 0x44000000)
                val lp = LinearLayout.LayoutParams(dp(1), dp(22))
                lp.gravity = Gravity.CENTER_VERTICAL
                row.addView(sep, lp)
            }
            val tv = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 18f
                setTextColor(palette.text)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            tv.setOnClickListener { onSuggestionTapped(tv) }
            slots.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        suggestionSlots = slots
        suggestionRow = row
        frame.addView(row, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for ((icon, desc, action) in tools()) {
            val chip = iconButton(icon, palette, desc) {
                hideTools()
                action()
            }
            chip.background = rounded(palette.key)
            toolsRow.addView(chip, LinearLayout.LayoutParams(dp(44), dp(36)).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(toolsRow)
        }
        toolsScroll = hs
        frame.addView(hs, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        topBar.addView(frame, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        topBar.addView(
            iconButton("🎤", palette, getString(R.string.tool_voice)) { startVoice() },
            LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))

        // বডি: কীবোর্ড অথবা প্যানেল
        val body = FrameLayout(this)
        keyboardView = KeyboardView(this).also {
            it.listener = this
            it.palette = palette
            it.backgroundBitmap = loadBackground()
        }
        panel = PanelView(this, palette).also {
            it.onClose = { closePanel() }
            it.visibility = View.GONE
        }
        body.addView(keyboardView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        body.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(250)))
        root.addView(body, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        applyBodyLayout()
        refreshLayout()
        return root
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setInputView(onCreateInputView())
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!::keyboardView.isInitialized || currentStamp() != viewStamp) {
            setInputView(onCreateInputView())
        }
        if (!::keyboardView.isInitialized) return

        buf.setLength(0)
        lastWord = ""
        engine.reloadIfChanged()
        shortcuts = Prefs.parseShortcuts(prefs.getString(Prefs.SHORTCUTS, ""))
        userMode = InputMode.from(prefs.getString(Prefs.MODE, "bn"))
        detectField(info)
        page = if (isNumericField) Page.SYMBOLS1 else Page.LETTERS
        shift = ShiftState.OFF

        keyboardView.vibeLevel = Haptics.level(prefs)
        keyboardView.sound = prefs.getBoolean(Prefs.SOUND, false)
        closePanel()
        hideTools()
        applyBodyLayout()
        refreshLayout()
        showNextWordsOrClip()
        updateAutoCaps()

        pendingVoice?.let {
            currentInputConnection?.commitText("$it ", 1)
            pendingVoice = null
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (buf.isNotEmpty()) {
            currentInputConnection?.finishComposingText()
            buf.setLength(0)
        }
        engine.flush()
        if (::panel.isInitialized) closePanel()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        // ইউজার কার্সর অন্য জায়গায় সরালে কম্পোজিং বাতিল
        if (buf.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            buf.setLength(0)
            currentInputConnection?.finishComposingText()
            clearSuggestions()
        }
    }

    // ---------------------------------------------------------------- ফিল্ড ও লেআউট

    private fun detectField(info: EditorInfo) {
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION

        isNumericField = cls == InputType.TYPE_CLASS_NUMBER ||
                cls == InputType.TYPE_CLASS_PHONE ||
                cls == InputType.TYPE_CLASS_DATETIME

        val password = when (cls) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
        val emailOrUri = cls == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                        variation == InputType.TYPE_TEXT_VARIATION_URI)

        directMode = password || emailOrUri || isNumericField
        noLearn = password ||
                (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        showSuggestions = (info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
    }

    private fun applyBodyLayout() {
        if (!::keyboardView.isInitialized) return
        keyboardView.rowHeightDp = prefs.getInt(Prefs.KEY_HEIGHT, 50).toFloat()

        val oneHand = prefs.getString(Prefs.ONE_HAND, "off") ?: "off"
        val w = if (oneHand == "off") ViewGroup.LayoutParams.MATCH_PARENT
        else (resources.displayMetrics.widthPixels * 0.82f).toInt()
        val g = when (oneHand) {
            "left" -> Gravity.START
            "right" -> Gravity.END
            else -> Gravity.NO_GRAVITY
        }
        keyboardView.layoutParams =
            FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, g)
        panel.layoutParams = FrameLayout.LayoutParams(w, keyboardView.heightForRows(5), g)
    }

    private fun refreshLayout() {
        if (!::keyboardView.isInitialized) return
        val mode = effectiveMode
        val bangla = mode != InputMode.ENGLISH
        val numberRow = prefs.getBoolean(Prefs.NUMBER_ROW, false)
        val bnDigits = prefs.getBoolean(Prefs.BANGLA_DIGITS, false)

        keyboardView.setLayout(
            when (page) {
                Page.LETTERS -> Layouts.letters(mode, numberRow, bnDigits)
                Page.SYMBOLS1 -> Layouts.symbols1(bangla)
                Page.SYMBOLS2 -> Layouts.symbols2(bangla)
            }
        )
        keyboardView.shiftState = shift
        keyboardView.spaceLabel = getString(
            when (mode) {
                InputMode.PHONETIC -> R.string.lang_bn
                InputMode.JATIYA -> R.string.lang_jt
                InputMode.ENGLISH -> R.string.lang_en
            }
        )
        keyboardView.enterLabel = enterLabel()
    }

    private fun enterLabel(): String {
        val ei = currentInputEditorInfo ?: return "↵"
        if (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "↵"
        return when (ei.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> getString(R.string.enter_send)
            EditorInfo.IME_ACTION_SEARCH -> getString(R.string.enter_search)
            EditorInfo.IME_ACTION_GO -> getString(R.string.enter_go)
            EditorInfo.IME_ACTION_NEXT -> getString(R.string.enter_next)
            EditorInfo.IME_ACTION_DONE -> getString(R.string.enter_done)
            else -> "↵"
        }
    }

    // ---------------------------------------------------------------- কী ইভেন্ট

    override fun onKey(key: Key, repeatCount: Int) {
        when (key.type) {
            KeyType.CHAR -> handleChar(key)
            KeyType.SPACE -> handleSpace()
            KeyType.BACKSPACE -> handleBackspace(repeatCount)
            KeyType.ENTER -> handleEnter()
            KeyType.SHIFT -> handleShift()
            KeyType.SYMBOLS -> {
                commitComposing()
                page = if (page == Page.LETTERS) Page.SYMBOLS1 else Page.LETTERS
                refreshLayout()
            }
            KeyType.MORE -> {
                commitComposing()
                page = Page.SYMBOLS2
                refreshLayout()
            }
            KeyType.SYM1 -> {
                commitComposing()
                page = Page.SYMBOLS1
                refreshLayout()
            }
            KeyType.EMOJI -> {
                commitComposing()
                openEmoji()
            }
            KeyType.SPACER -> Unit
        }
    }

    override fun onLongPress(key: Key, hold: String?) {
        if (key.type == KeyType.SPACE) {
            cycleMode()
            return
        }
        val t = hold ?: return
        commitComposing()
        currentInputConnection?.commitText(t, 1)
        consumeShift()
    }

    /** স্পেস চেপে ধরলে: ফোনেটিক → জাতীয় → English */
    private fun cycleMode() {
        commitComposing()
        userMode = userMode.next()
        prefs.edit().putString(Prefs.MODE, userMode.prefValue).apply()
        refreshLayout()
        showNextWordsOrClip()
        updateAutoCaps()
    }

    override fun onSpaceSwipe(steps: Int) {
        commitComposing()
        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(code) }
    }

    private fun handleChar(key: Key) {
        val ic = currentInputConnection ?: return
        val shifted = shift != ShiftState.OFF
        var text = if (shifted && key.shifted != null) key.shifted else key.label

        val isRomanLetter = text.length == 1 && text[0].code < 128 && text[0].isLetter()
        if (isRomanLetter) {
            if (shifted) text = text.uppercase()
            if (effectiveMode == InputMode.PHONETIC) {
                buf.append(text)
                updateComposing()
            } else {
                ic.commitText(text, 1)
            }
            consumeShift()
            if (effectiveMode == InputMode.ENGLISH) updateAutoCaps()
            return
        }

        // সংখ্যা, চিহ্ন, বিজয়ের সরাসরি বাংলা অক্ষর
        commitComposing()
        ic.commitText(text, 1)
        consumeShift()
        if (text.length == 1 && text[0] in ",.।!?;:") lastWord = ""
        updateAutoCaps()
        if (effectiveMode == InputMode.JATIYA) refreshDirectBanglaSuggestions()
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()

        if (buf.isNotEmpty()) {
            commitComposing()
        } else {
            if (effectiveMode == InputMode.JATIYA) {
                val w = currentBanglaWord()
                if (w.length >= 2) registerWord(w)
            }
            if (!directMode && now - lastSpaceTime < 350) {
                // স্পেস দুইবার: আগের স্পেস মুছে দাঁড়ি/ফুলস্টপ
                val before = ic.getTextBeforeCursor(2, 0)
                if (before != null && before.length == 2 && before[1] == ' ' &&
                    !before[0].isWhitespace() && before[0] !in ".,!?;:।"
                ) {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(if (effectiveMode == InputMode.ENGLISH) ". " else "। ", 1)
                    lastSpaceTime = 0L
                    lastWord = ""
                    updateAutoCaps()
                    showNextWordsOrClip()
                    return
                }
            }
        }
        ic.commitText(" ", 1)
        lastSpaceTime = now
        updateAutoCaps()
        showNextWordsOrClip()
    }

    private fun handleBackspace(repeatCount: Int) {
        val ic = currentInputConnection ?: return
        if (buf.isNotEmpty()) {
            buf.setLength(buf.length - 1)
            if (buf.isEmpty()) {
                ic.setComposingText("", 1)
                ic.finishComposingText()
                clearSuggestions()
            } else {
                updateComposing()
            }
            return
        }
        if (repeatCount >= 14) deleteWordBeforeCursor() else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateAutoCaps()
        if (effectiveMode == InputMode.JATIYA) refreshDirectBanglaSuggestions() else clearSuggestions()
    }

    private fun deleteWordBeforeCursor() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        ic.deleteSurroundingText((before.length - i).coerceAtLeast(1), 0)
    }

    private fun handleEnter() {
        commitComposing()
        lastWord = ""
        val ei = currentInputEditorInfo
        val opts = ei?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            currentInputConnection?.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        updateAutoCaps()
        clearSuggestions()
    }

    private fun handleShift() {
        val now = SystemClock.uptimeMillis()
        shift = when {
            shift == ShiftState.LOCK -> ShiftState.OFF
            shift == ShiftState.ONCE && now - lastShiftTap < 350 -> ShiftState.LOCK
            shift == ShiftState.ONCE -> ShiftState.OFF
            else -> ShiftState.ONCE
        }
        lastShiftTap = now
        keyboardView.shiftState = shift
    }

    private fun consumeShift() {
        if (shift == ShiftState.ONCE) {
            shift = ShiftState.OFF
            keyboardView.shiftState = shift
        }
    }

    /** ইংরেজি মোডে বাক্যের শুরুতে অটো-ক্যাপিটাল */
    private fun updateAutoCaps() {
        if (!::keyboardView.isInitialized) return
        if (effectiveMode != InputMode.ENGLISH || shift == ShiftState.LOCK || page != Page.LETTERS) return
        val ei = currentInputEditorInfo ?: return
        if (ei.inputType == InputType.TYPE_NULL) return
        val caps = currentInputConnection?.getCursorCapsMode(ei.inputType) ?: 0
        val want = if (caps != 0) ShiftState.ONCE else ShiftState.OFF
        if (shift != want) {
            shift = want
            keyboardView.shiftState = want
        }
    }

    // ---------------------------------------------------------------- কম্পোজিং, শেখা, সাজেশন

    private fun isIncognito() = prefs.getBoolean(Prefs.INCOGNITO, false)
    private fun learnAllowed() = !noLearn && !isIncognito()

    private fun updateComposing() {
        val bn = engine.convert(buf.toString())
        currentInputConnection?.setComposingText(bn, 1)
        showSuggestionsFor(bn)
    }

    private fun commitComposing() {
        if (buf.isEmpty()) return
        val raw = buf.toString()
        val converted = engine.convert(raw)
        val expansion = shortcuts[raw] ?: shortcuts[converted]
        currentInputConnection?.commitText(expansion ?: converted, 1)
        if (expansion == null) registerWord(converted) else lastWord = ""
        buf.setLength(0)
        clearSuggestions()
    }

    private fun registerWord(word: String) {
        if (!noLearn) {
            prefs.edit()
                .putInt(Prefs.STAT_WORDS, prefs.getInt(Prefs.STAT_WORDS, 0) + 1)
                .putInt(Prefs.STAT_CHARS, prefs.getInt(Prefs.STAT_CHARS, 0) + word.length)
                .apply()
        }
        if (learnAllowed()) {
            engine.learn(word)
            if (lastWord.isNotEmpty()) engine.learnPair(lastWord, word)
        }
        lastWord = word
    }

    private fun setSlot(i: Int, display: String?, slot: Slot?) {
        if (i !in suggestionSlots.indices) return
        suggestionSlots[i].text = display ?: ""
        suggestionSlots[i].tag = slot
    }

    private fun clearSuggestions() {
        for (i in suggestionSlots.indices) setSlot(i, null, null)
    }

    private fun showSuggestionsFor(bn: String) {
        if (suggestionSlots.size < 3) return
        val others = if (showSuggestions) engine.suggest(bn, 2) else emptyList()
        val emojiStr = if (showSuggestions) engine.emojiFor(bn) else null

        setSlot(1, bn, Slot(bn, true))
        val o0 = others.getOrNull(0)
        val o1 = others.getOrNull(1)
        setSlot(0, o0, o0?.let { Slot(it, true) })
        if (emojiStr != null) {
            setSlot(2, emojiStr, Slot("$bn $emojiStr", true, isWord = false))
        } else {
            setSlot(2, o1, o1?.let { Slot(it, true) })
        }
    }

    private fun showNextWordsOrClip() {
        if (suggestionSlots.size < 3) return
        clearSuggestions()
        if (effectiveMode != InputMode.ENGLISH && showSuggestions && lastWord.isNotEmpty() &&
            !isIncognito()
        ) {
            val preds = engine.predictNext(lastWord, 3)
            preds.forEachIndexed { i, w -> setSlot(i, w, Slot(w, true)) }
            if (preds.isNotEmpty()) return
        }
        val clip = clipSuggestion()
        if (clip != null) {
            val shown = if (clip.length > 18) clip.take(18) + "…" else clip
            setSlot(1, "📋 $shown", Slot(clip, false, isWord = false))
        }
    }

    /** সদ্য কপি করা OTP / ফোন নাম্বার / লিংক */
    private fun clipSuggestion(): String? {
        if (noLearn || isIncognito()) return null
        val t = lastClipText ?: return null
        if (SystemClock.uptimeMillis() - lastClipTime > 120_000) return null
        return if (otpRegex.matches(t) || phoneRegex.matches(t) ||
            t.startsWith("http://") || t.startsWith("https://")
        ) t else null
    }

    private fun currentBanglaWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(30, 0)?.toString() ?: return ""
        var i = before.length
        while (i > 0 && before[i - 1] in '\u0980'..'\u09FF') i--
        return before.substring(i)
    }

    private fun refreshDirectBanglaSuggestions() {
        if (suggestionSlots.size < 3) return
        val w = currentBanglaWord()
        if (w.isEmpty() || !showSuggestions) {
            showNextWordsOrClip()
            return
        }
        clearSuggestions()
        val others = engine.suggest(w, 2)
        setSlot(1, w, Slot(w, true, deleteBefore = w.length))
        others.getOrNull(0)?.let { setSlot(0, it, Slot(it, true, w.length)) }
        others.getOrNull(1)?.let { setSlot(2, it, Slot(it, true, w.length)) }
    }

    private fun onSuggestionTapped(tv: TextView) {
        val s = tv.tag as? Slot ?: return
        val ic = currentInputConnection ?: return
        if (s.deleteBefore > 0) ic.deleteSurroundingText(s.deleteBefore, 0)
        ic.commitText(if (s.appendSpace) s.commit + " " else s.commit, 1)
        buf.setLength(0)
        if (s.isWord) registerWord(s.commit)
        lastSpaceTime = SystemClock.uptimeMillis()
        showNextWordsOrClip()
    }

    private fun onClipChanged() {
        if (isIncognito()) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val sensitive = clip.description?.extras
                ?.getBoolean("android.content.extra.IS_SENSITIVE", false) ?: false
            if (sensitive) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
            clipStore.add(text)
            lastClipText = text.trim()
            lastClipTime = SystemClock.uptimeMillis()
        } catch (e: Exception) {
            // ক্লিপবোর্ড পড়া না গেলে উপেক্ষা
        }
    }

    // ---------------------------------------------------------------- টুলস স্ট্রিপ ও প্যানেল

    /** (আইকন, বিবরণ, কাজ) */
    private fun tools(): List<Triple<String, String, () -> Unit>> = listOf(
        Triple("📋", getString(R.string.tool_clipboard), { openClipboard() }),
        Triple("😊", getString(R.string.tool_emoji), { openEmoji() }),
        Triple("✂", getString(R.string.tool_edit), { openEdit() }),
        Triple("Aa", getString(R.string.tool_text), { openTextTools() }),
        Triple("💬", getString(R.string.tool_phrases), { openPhrases() }),
        Triple("👆", getString(R.string.tool_onehand), { cycleOneHand() }),
        Triple("🕶", getString(R.string.tool_incognito), { toggleIncognito() }),
        Triple("⚙", getString(R.string.tool_settings), { openSettings() })
    )

    private fun toggleTools() {
        if (toolsScroll.visibility == View.VISIBLE) hideTools() else {
            commitComposing()
            toolsScroll.visibility = View.VISIBLE
            suggestionRow.visibility = View.GONE
        }
    }

    private fun hideTools() {
        if (!::toolsScroll.isInitialized) return
        toolsScroll.visibility = View.GONE
        suggestionRow.visibility = View.VISIBLE
    }

    private fun showPanel(
        title: String,
        items: List<PanelItem>,
        columns: Int,
        action: Pair<String, () -> Unit>? = null,
        tabs: List<String> = emptyList(),
        selected: Int = 0,
        onTab: ((Int) -> Unit)? = null
    ) {
        commitComposing()
        panel.show(title, items, columns, action, tabs, selected, onTab)
        keyboardView.visibility = View.GONE
        panel.visibility = View.VISIBLE
    }

    private fun closePanel() {
        if (!::panel.isInitialized) return
        panel.visibility = View.GONE
        keyboardView.visibility = View.VISIBLE
    }

    private fun toast(resId: Int) = Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()

    // ---- ইমোজি

    private fun recentEmojis(): List<String> =
        (prefs.getString(Prefs.RECENT_EMOJI, "") ?: "").split(' ').filter { it.isNotEmpty() }

    private fun pushRecent(e: String) {
        val list = ArrayList(recentEmojis())
        list.remove(e)
        list.add(0, e)
        prefs.edit().putString(Prefs.RECENT_EMOJI, list.take(24).joinToString(" ")).apply()
    }

    private fun lastTokenBeforeCursor(): String {
        val before = currentInputConnection?.getTextBeforeCursor(30, 0)?.toString() ?: return ""
        var i = before.length
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        return before.substring(i)
    }

    /** ট্যাব: ০ = 🔍 কার্সরের আগের শব্দ দিয়ে খোঁজা, ১ = সাম্প্রতিক, ২+ = ক্যাটাগরি */
    private fun openEmoji(tab: Int = -1) {
        commitComposing()
        val recents = recentEmojis()
        val cats = emoji.categories
        var t = tab
        if (t < 0) t = if (recents.isEmpty()) 2 else 1
        t = t.coerceIn(0, cats.size + 1)

        val query = if (t == 0) lastTokenBeforeCursor() else ""
        val list: List<String> = when (t) {
            0 -> engine.searchEmoji(query)
            1 -> recents
            else -> cats.getOrNull(t - 2)?.second ?: emptyList()
        }
        val title = when {
            t == 0 && query.isEmpty() -> getString(R.string.emoji_search_hint)
            t == 0 -> getString(R.string.emoji_search_title, query)
            else -> getString(R.string.tool_emoji)
        }
        val items = list.map { e ->
            PanelItem(e, onTap = {
                currentInputConnection?.commitText(e, 1)
                pushRecent(e)
            })
        }
        showPanel(
            title, items, 8,
            action = "⌫" to { handleBackspace(0) },
            tabs = listOf("🔍", "🕒") + cats.map { it.first },
            selected = t,
            onTab = { openEmoji(it) }
        )
    }

    // ---- ক্লিপবোর্ড

    private fun openClipboard() {
        val items = ArrayList<PanelItem>()
        for (p in clipStore.pins) {
            items.add(PanelItem(p, "📌", onTap = { pasteClip(p) }, onLong = { clipStore.togglePin(p); openClipboard() }))
        }
        for (h in clipStore.history) {
            if (clipStore.isPinned(h)) continue
            items.add(PanelItem(h, onTap = { pasteClip(h) }, onLong = { clipStore.togglePin(h); openClipboard() }))
        }
        if (items.isEmpty()) {
            items.add(PanelItem(getString(R.string.clipboard_empty), onTap = {}))
        }
        showPanel(
            getString(R.string.tool_clipboard), items, 1,
            action = getString(R.string.clear) to { clipStore.clearHistory(); openClipboard() }
        )
    }

    private fun pasteClip(text: String) {
        currentInputConnection?.commitText(text, 1)
        closePanel()
    }

    // ---- এডিট টুলস

    private fun ctxAction(id: Int) {
        commitComposing()
        currentInputConnection?.performContextMenuAction(id)
    }

    private fun sendKey(code: Int, meta: Int = 0) {
        val ic = currentInputConnection ?: return
        commitComposing()
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    }

    private fun openEdit() {
        val ctrl = KeyEvent.META_CTRL_ON
        val shiftMeta = KeyEvent.META_SHIFT_ON
        val items = listOf(
            PanelItem("সব সিলেক্ট", onTap = { ctxAction(android.R.id.selectAll) }),
            PanelItem("কপি", onTap = { ctxAction(android.R.id.copy) }),
            PanelItem("কাট", onTap = { ctxAction(android.R.id.cut) }),
            PanelItem("পেস্ট", onTap = { ctxAction(android.R.id.paste) }),
            PanelItem("আনডু", onTap = { ctxAction(android.R.id.undo) }),
            PanelItem("রিডু", onTap = { ctxAction(android.R.id.redo) }),
            PanelItem("মুছুন", onTap = { sendKey(KeyEvent.KEYCODE_DEL) }),
            PanelItem("শুরু", onTap = { sendKey(KeyEvent.KEYCODE_MOVE_HOME) }),
            PanelItem("◀", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_LEFT) }),
            PanelItem("▶", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) }),
            PanelItem("◀ শব্দ", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_LEFT, ctrl) }),
            PanelItem("শব্দ ▶", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT, ctrl) }),
            PanelItem("শেষ", onTap = { sendKey(KeyEvent.KEYCODE_MOVE_END) }),
            PanelItem("সিলেক্ট ◀", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_LEFT, shiftMeta) }),
            PanelItem("সিলেক্ট ▶", onTap = { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT, shiftMeta) })
        )
        showPanel(getString(R.string.tool_edit), items, 4)
    }

    // ---- টেক্সট টুলস

    /** সিলেক্ট করা অংশ, না থাকলে কার্সরের আগের শেষ শব্দ বদলে দেয় */
    private fun transformTarget(f: (String) -> String) {
        val ic = currentInputConnection ?: return
        commitComposing()
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) {
            ic.commitText(f(sel.toString()), 1)
            return
        }
        val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: return
        var i = before.length
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        val token = before.substring(i)
        if (token.isEmpty()) return
        ic.deleteSurroundingText(token.length, 0)
        ic.commitText(f(token), 1)
    }

    private fun runCalc() {
        val ic = currentInputConnection ?: return
        commitComposing()
        val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: return
        val expr = Calc.trailingExpression(before) ?: return
        val v = Calc.evaluate(expr) ?: return
        var res = Calc.format(v)
        if (expr.any { it in '০'..'৯' }) res = BnDigits.toBangla(res)
        ic.commitText(" = $res", 1)
    }

    private fun insertDate() {
        val d = LocalDate.now()
        currentInputConnection?.commitText(
            BanglaCalendar.banglaText(d) + " (" + BanglaCalendar.gregorianText(d) + ")", 1
        )
    }

    private fun openTextTools() {
        fun font(style: FontStyles.Style, sample: String) =
            PanelItem(FontStyles.convert(sample, style), onTap = {
                transformTarget { FontStyles.convert(it, style) }
                closePanel()
            })

        val items = listOf(
            PanelItem("১২৩ ⇄ 123", onTap = { transformTarget { BnDigits.swap(it) }; closePanel() }),
            PanelItem("সাধু → চলিত", onTap = { transformTarget { SadhuCholit.toCholit(it) }; closePanel() }),
            PanelItem("ABC ⇄ abc", onTap = {
                transformTarget { if (it == it.uppercase()) it.lowercase() else it.uppercase() }
                closePanel()
            }),
            PanelItem("🧮 হিসাব (12*5)", onTap = { runCalc(); closePanel() }),
            PanelItem("📅 আজকের তারিখ", onTap = { insertDate(); closePanel() }),
            font(FontStyles.Style.BOLD, "Bold"),
            font(FontStyles.Style.ITALIC, "Italic"),
            font(FontStyles.Style.SCRIPT, "Script"),
            font(FontStyles.Style.MONO, "Mono"),
            font(FontStyles.Style.CIRCLED, "Circle")
        )
        showPanel(getString(R.string.tool_text), items, 2)
    }

    // ---- ফ্রেজ ও শর্টকাট

    private fun openPhrases() {
        val list = ArrayList<String>()
        try {
            assets.open("phrases.txt").bufferedReader().useLines { seq ->
                seq.map { it.trim() }.filter { it.isNotEmpty() }.forEach { list.add(it) }
            }
        } catch (e: Exception) {
            // উপেক্ষা
        }
        list.addAll(shortcuts.values)
        val items = list.map { p ->
            PanelItem(p, onTap = {
                currentInputConnection?.commitText(p, 1)
                closePanel()
            })
        }
        showPanel(getString(R.string.tool_phrases), items, 2)
    }

    // ---- অন্যান্য টুল

    private fun startVoice() {
        commitComposing()
        val i = Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun cycleOneHand() {
        val next = when (prefs.getString(Prefs.ONE_HAND, "off")) {
            "off" -> "left"
            "left" -> "right"
            else -> "off"
        }
        prefs.edit().putString(Prefs.ONE_HAND, next).apply()
        applyBodyLayout()
    }

    private fun toggleIncognito() {
        val now = !isIncognito()
        prefs.edit().putBoolean(Prefs.INCOGNITO, now).apply()
        toast(if (now) R.string.incognito_on else R.string.incognito_off)
        showNextWordsOrClip()
    }

    private fun openSettings() {
        val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
