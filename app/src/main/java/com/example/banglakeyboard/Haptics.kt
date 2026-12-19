package com.example.banglakeyboard

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator

/** ভাইব্রেশনের তীব্রতা: ০ = বন্ধ, ১ = হালকা, ২ = মাঝারি, ৩ = জোরালো */
object Haptics {

    @Suppress("DEPRECATION")
    fun buzz(context: Context, level: Int) {
        val (ms, amplitude) = when (level) {
            1 -> 8L to 60
            2 -> 16L to 130
            3 -> 28L to 255
            else -> return
        }
        val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
    }

    /** নতুন VIBE সেটিং না থাকলে পুরনো on/off সেটিং থেকে মান নেয় */
    fun level(prefs: android.content.SharedPreferences): Int =
        if (!prefs.contains(Prefs.VIBE) && !prefs.getBoolean(Prefs.HAPTICS, true)) 0
        else prefs.getInt(Prefs.VIBE, 2).coerceIn(0, 3)
}
