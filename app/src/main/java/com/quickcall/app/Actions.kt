package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast

object Actions {
    const val EXTRA_TYPE = "type"
    const val EXTRA_NUMBER = "number"
    const val EXTRA_DATA_ID = "data_id"

    const val PHONE = 1
    const val WA_CALL = 2
    const val WA_CHAT = 3

    /** onDone: কাজ শেষ হলে (সিম বাছাইয়ের প্রশ্ন বন্ধ হলে) ডাকা হয় — উইজেটের অদৃশ্য স্ক্রিন বন্ধ করতে */
    fun run(activity: Activity, type: Int, number: String, dataId: Long, onDone: (() -> Unit)? = null) {
        var waiting = false
        try {
            when (type) {
                PHONE -> { waiting = phoneCall(activity, number, onDone) }
                WA_CALL -> openWhatsApp(activity, dataId, ContactRepo.WA_CALL_MIME, number, isCall = true)
                WA_CHAT -> openWhatsApp(activity, dataId, ContactRepo.WA_CHAT_MIME, number, isCall = false)
            }
        } catch (e: Exception) {
            Toast.makeText(activity, activity.getString(R.string.action_failed), Toast.LENGTH_SHORT).show()
        }
        if (!waiting) onDone?.invoke()
    }

    /** true = সিম বাছাইয়ের প্রশ্ন খোলা আছে */
    private fun phoneCall(activity: Activity, number: String, onDone: (() -> Unit)?): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        val canCall = activity.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        if (!canCall) {
            // অনুমতি না থাকলে ডায়ালারে নম্বর বসিয়ে দেয়
            activity.startActivity(Intent(Intent.ACTION_DIAL, uri))
            return false
        }
        // দুই সিম থাকলে কোনটা দিয়ে কল যাবে (সেটিংস অনুযায়ী বা জিজ্ঞেস করে)
        return Sims.callWithChoice(activity, uri, onDone)
    }

    private fun openWhatsApp(activity: Activity, dataId: Long, mime: String, number: String, isCall: Boolean) {
        if (dataId > 0) {
            val uri = Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, dataId.toString())
            // row-টার আসল mimetype নিই (WhatsApp Business হলে আলাদা)
            val realMime = try {
                activity.contentResolver.query(uri, arrayOf(ContactsContract.Data.MIMETYPE), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            } catch (_: Exception) { null } ?: mime
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, realMime)
            try {
                activity.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // নিচের বিকল্পে যাই
            }
        }
        if (isCall) {
            Toast.makeText(activity, activity.getString(R.string.wa_call_fallback), Toast.LENGTH_SHORT).show()
        }
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + toInternational(number))))
    }

    /** 01XXXXXXXXX → 8801XXXXXXXXX (বাংলাদেশি নম্বর ধরে নিয়ে) */
    fun toInternational(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            raw.trim().startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("01") -> "88$digits"
            else -> digits
        }
    }
}
