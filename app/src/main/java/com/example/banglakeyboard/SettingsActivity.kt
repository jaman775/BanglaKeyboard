package com.example.banglakeyboard

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import java.io.File

class SettingsActivity : Activity() {

    companion object {
        private const val REQ_BG = 101
        private const val REQ_EXPORT = 102
        private const val REQ_IMPORT = 103
        private val ONE_HAND_VALUES = listOf("off", "left", "right")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val prefs = Prefs.get(this)

        bindSwitch(R.id.sw_number_row, Prefs.NUMBER_ROW, false)
        bindSwitch(R.id.sw_sound, Prefs.SOUND, false)
        bindSwitch(R.id.sw_bangla_digits, Prefs.BANGLA_DIGITS, false)
        bindSwitch(R.id.sw_incognito, Prefs.INCOGNITO, false)

        val preview = findViewById<ThemePreviewView>(R.id.theme_preview)
        preview.theme = prefs.getString(Prefs.THEME, "gradient") ?: "gradient"
        bindSpinner(R.id.sp_theme, R.array.theme_names, Palette.THEME_VALUES, Prefs.THEME, "gradient") {
            preview.theme = it
        }
        bindSpinner(R.id.sp_onehand, R.array.onehand_names, ONE_HAND_VALUES, Prefs.ONE_HAND, "off")

        // ভাইব্রেশনের তীব্রতা
        val vibeNames = resources.getStringArray(R.array.vibe_names)
        val vibeText = findViewById<TextView>(R.id.tv_vibe)
        val vibeSeek = findViewById<SeekBar>(R.id.seek_vibe)
        val vibeStart = Haptics.level(prefs)
        vibeSeek.progress = vibeStart
        vibeText.text = vibeNames[vibeStart]
        vibeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                vibeText.text = vibeNames[progress]
                if (fromUser) {
                    prefs.edit().putInt(Prefs.VIBE, progress).apply()
                    Haptics.buzz(this@SettingsActivity, progress)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val seek = findViewById<SeekBar>(R.id.seek_height)
        seek.progress = prefs.getInt(Prefs.KEY_HEIGHT, 50)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) prefs.edit().putInt(Prefs.KEY_HEIGHT, progress).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val shortcuts = findViewById<EditText>(R.id.edit_shortcuts)
        shortcuts.setText(prefs.getString(Prefs.SHORTCUTS, ""))
        shortcuts.doAfterTextChanged {
            prefs.edit().putString(Prefs.SHORTCUTS, it?.toString() ?: "").apply()
        }

        findViewById<Button>(R.id.btn_enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btn_select).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<Button>(R.id.btn_bg_pick).setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*")
            startActivityForResult(i, REQ_BG)
        }
        findViewById<Button>(R.id.btn_bg_clear).setOnClickListener {
            File(filesDir, "kb_bg.jpg").delete()
            toast(R.string.bg_removed)
        }

        findViewById<Button>(R.id.btn_backup).setOnClickListener {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, "bangla-keyboard-backup.txt")
            startActivityForResult(i, REQ_EXPORT)
        }
        findViewById<Button>(R.id.btn_restore).setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/*")
            startActivityForResult(i, REQ_IMPORT)
        }

        findViewById<Button>(R.id.btn_clear).setOnClickListener {
            File(filesDir, SuggestionEngine.WORDS_FILE).delete()
            File(filesDir, SuggestionEngine.BIGRAMS_FILE).delete()
            File(filesDir, "clip_pins.txt").delete()
            prefs.edit().remove(Prefs.RECENT_EMOJI).apply()
            toast(R.string.cleared)
        }
    }

    override fun onResume() {
        super.onResume()
        val p = Prefs.get(this)
        findViewById<TextView>(R.id.tv_stats).text = getString(
            R.string.stats_fmt, p.getInt(Prefs.STAT_WORDS, 0), p.getInt(Prefs.STAT_CHARS, 0)
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_BG -> saveBackground(uri)
            REQ_EXPORT -> try {
                contentResolver.openOutputStream(uri)?.use {
                    it.write(BackupManager.export(this).toByteArray(Charsets.UTF_8))
                }
                toast(R.string.backup_done)
            } catch (e: Exception) {
                Toast.makeText(this, e.message ?: "error", Toast.LENGTH_LONG).show()
            }
            REQ_IMPORT -> try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                if (BackupManager.import(this, text)) {
                    findViewById<EditText>(R.id.edit_shortcuts)
                        .setText(Prefs.get(this).getString(Prefs.SHORTCUTS, ""))
                    toast(R.string.restore_done)
                } else {
                    toast(R.string.restore_fail)
                }
            } catch (e: Exception) {
                Toast.makeText(this, e.message ?: "error", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveBackground(uri: Uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 1400) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return
            File(filesDir, "kb_bg.jpg").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, it)
            }
            toast(R.string.bg_saved)
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "error", Toast.LENGTH_LONG).show()
        }
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private fun bindSwitch(viewId: Int, key: String, default: Boolean) {
        val prefs = Prefs.get(this)
        val sw = findViewById<Switch>(viewId)
        sw.isChecked = prefs.getBoolean(key, default)
        sw.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(key, checked).apply()
        }
    }

    private fun bindSpinner(
        viewId: Int, namesRes: Int, values: List<String>, key: String, def: String,
        onChange: ((String) -> Unit)? = null
    ) {
        val sp = findViewById<Spinner>(viewId)
        val adapter = ArrayAdapter.createFromResource(this, namesRes, android.R.layout.simple_spinner_item)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        sp.adapter = adapter
        val cur = Prefs.get(this).getString(key, def)
        sp.setSelection(values.indexOf(cur).coerceAtLeast(0))
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                Prefs.get(this@SettingsActivity).edit().putString(key, values[position]).apply()
                onChange?.invoke(values[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }
}
