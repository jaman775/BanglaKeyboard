package com.example.banglakeyboard

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast

/**
 * ভয়েস টাইপিং: সিস্টেমের স্পিচ রিকগনিশন চালায়, ফল ব্রডকাস্টে কীবোর্ডে পাঠায়।
 * (অডিও প্রক্রিয়া করে ডিভাইসের স্পিচ সার্ভিস, সাধারণত Google।)
 */
class VoiceActivity : Activity() {

    companion object {
        const val ACTION_RESULT = "com.example.banglakeyboard.VOICE_RESULT"
        const val EXTRA_TEXT = "text"
        private const val REQ = 77
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt))
        try {
            startActivityForResult(i, REQ)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_missing, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ && resultCode == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) {
                sendBroadcast(
                    Intent(ACTION_RESULT).setPackage(packageName).putExtra(EXTRA_TEXT, text)
                )
            }
        }
        finish()
    }
}
