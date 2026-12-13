package com.quickcall.app

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView

/** নামের অক্ষর দিয়ে রঙিন গোল ছবি, আর WhatsApp বাটন চালু/বন্ধ দেখানো */
object Avatar {
    private val COLORS = intArrayOf(
        0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFF8E24AA.toInt(),
        0xFFFB8C00.toInt(), 0xFF00897B.toInt(), 0xFF3949AB.toInt(), 0xFFD81B60.toInt(),
        0xFF6D4C41.toInt(), 0xFF546E7A.toInt()
    )

    fun apply(view: TextView, name: String) {
        view.text = name.trim().firstOrNull()?.uppercase() ?: "?"
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(COLORS[Math.floorMod(name.hashCode(), COLORS.size)])
        view.background = bg
    }

    /** WhatsApp বাটন: চালু হলে সবুজ + WA চিহ্ন, না হলে ধূসর আর ঝাপসা */
    fun waButton(button: View, badge: View?, enabled: Boolean) {
        button.setBackgroundResource(if (enabled) R.drawable.btn_wa_bg else R.drawable.btn_off_bg)
        button.isEnabled = enabled
        badge?.alpha = if (enabled) 1f else 0.35f
    }
}
