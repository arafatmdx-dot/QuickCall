package com.quickcall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.LruCache
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.TextView

/** কন্টাক্টের ছবি (থাকলে), নইলে নামের অক্ষর দিয়ে রঙিন গোল ছবি; আর WhatsApp বাটন চালু/বন্ধ */
object Avatar {
    private val COLORS = intArrayOf(
        0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFF8E24AA.toInt(),
        0xFFFB8C00.toInt(), 0xFF00897B.toInt(), 0xFF3949AB.toInt(), 0xFFD81B60.toInt(),
        0xFF6D4C41.toInt(), 0xFF546E7A.toInt()
    )

    /** একই ছবি বারবার পড়তে না হয় */
    private val cache = LruCache<String, Bitmap>(120)
    private val missing = HashSet<String>()

    fun apply(view: TextView, name: String) {
        view.text = name.trim().firstOrNull()?.uppercase() ?: "?"
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(COLORS[Math.floorMod(name.hashCode(), COLORS.size)])
        view.background = bg
    }

    /** ছবি থাকলে ছবি, না থাকলে অক্ষর */
    fun bind(initial: TextView, photo: ImageView, name: String, photoUri: String?) {
        apply(initial, name)
        val bmp = load(photo.context, photoUri)
        if (bmp != null) {
            photo.outlineProvider = ViewOutlineProvider.BACKGROUND
            photo.clipToOutline = true
            photo.setImageBitmap(bmp)
            photo.visibility = View.VISIBLE
            initial.visibility = View.INVISIBLE
        } else {
            photo.setImageDrawable(null)
            photo.visibility = View.GONE
            initial.visibility = View.VISIBLE
        }
    }

    private fun load(context: Context, uri: String?): Bitmap? {
        if (uri.isNullOrBlank() || uri in missing) return null
        cache.get(uri)?.let { return it }
        val bmp = try {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }
        if (bmp == null) missing.add(uri) else cache.put(uri, bmp)
        return bmp
    }

    /** ছবির উপরের ছোট কল বাটন: WhatsApp থাকলে সবুজ, না থাকলে নীল (সিম কল) */
    fun callBadge(badge: ImageView, hasWhatsApp: Boolean) {
        badge.setBackgroundResource(if (hasWhatsApp) R.drawable.btn_wa_bg else R.drawable.btn_phone_bg)
    }

    /** WhatsApp বাটন: চালু হলে সবুজ + WA চিহ্ন, না হলে ধূসর আর ঝাপসা */
    fun waButton(button: View, badge: View?, enabled: Boolean) {
        button.setBackgroundResource(if (enabled) R.drawable.btn_wa_bg else R.drawable.btn_off_bg)
        button.isEnabled = enabled
        badge?.alpha = if (enabled) 1f else 0.35f
    }
}
