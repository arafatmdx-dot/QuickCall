package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.widget.Toast

/**
 * ব্লক করা নম্বরের তালিকা। দুইভাবে কল আটকায়:
 *  1) সেভ না থাকা নম্বর: BlockScreeningService (Android 10+, "কল ব্লক" অনুমতি দিলে) কল কেটে দেয়।
 *  2) সেভ থাকা কন্টাক্ট: কন্টাক্টে "সরাসরি ভয়েসমেইলে পাঠাও" চালু করি, ফোন নিজেই কল কেটে দেয়।
 */
object Blocklist {
    private const val PREFS = "quickcall"
    private const val KEY = "blocked"
    const val REQ_ROLE = 31

    private fun sp(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(number: String): String? =
        ContactRepo.numberKey(number) ?: number.filter { it.isDigit() }.ifEmpty { null }

    fun numbers(context: Context): List<String> =
        (sp(context).getStringSet(KEY, emptySet()) ?: emptySet()).sorted()

    fun keys(context: Context): Set<String> = numbers(context).mapNotNull { key(it) }.toSet()

    fun isBlocked(context: Context, number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        val k = key(number) ?: return false
        return k in keys(context)
    }

    private fun save(context: Context, set: Set<String>) {
        sp(context).edit().putStringSet(KEY, set).apply()
    }

    fun add(activity: Activity, number: String) {
        val clean = number.trim()
        if (key(clean) == null) {
            Toast.makeText(activity, activity.getString(R.string.enter_number), Toast.LENGTH_SHORT).show()
            return
        }
        if (!isBlocked(activity, clean)) save(activity, numbers(activity).toSet() + clean)
        setVoicemail(activity, clean, true)
        Toast.makeText(activity, activity.getString(R.string.blocked_toast, clean), Toast.LENGTH_SHORT).show()
        askScreeningRole(activity)
    }

    fun remove(context: Context, number: String) {
        val k = key(number)
        save(context, numbers(context).filter { key(it) != k }.toSet())
        setVoicemail(context, number, false)
        Toast.makeText(context, context.getString(R.string.unblocked_toast, number), Toast.LENGTH_SHORT).show()
    }

    fun toggle(activity: Activity, number: String) {
        if (isBlocked(activity, number)) remove(activity, number) else add(activity, number)
    }

    /** পরে সেভ করা কন্টাক্টেও ব্লক বসে যায় (অ্যাপ খুললে ব্যাকগ্রাউন্ডে চলে) */
    fun sync(context: Context) {
        for (n in numbers(context)) setVoicemail(context, n, true)
    }

    private fun setVoicemail(context: Context, number: String, on: Boolean) {
        if (context.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            val ids = ArrayList<Long>()
            context.contentResolver.query(lookup, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { c -> while (c.moveToNext()) ids.add(c.getLong(0)) }
            val values = ContentValues()
            values.put(ContactsContract.Contacts.SEND_TO_VOICEMAIL, if (on) 1 else 0)
            for (id in ids) {
                context.contentResolver.update(
                    ContactsContract.Contacts.CONTENT_URI, values,
                    "${ContactsContract.Contacts._ID} = ?", arrayOf(id.toString())
                )
            }
        } catch (_: Exception) {
        }
    }

    /** সেভ না থাকা নম্বর আটকাতে Android 10+ এ "কল ব্লক/স্ক্রিনিং" অনুমতি লাগে */
    fun screeningSupported() = Build.VERSION.SDK_INT >= 29

    fun hasScreeningRole(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        } catch (_: Exception) {
            false
        }
    }

    fun askScreeningRole(activity: Activity) {
        if (Build.VERSION.SDK_INT < 29 || hasScreeningRole(activity)) return
        try {
            val rm = activity.getSystemService(RoleManager::class.java) ?: return
            if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), REQ_ROLE)
            }
        } catch (_: Exception) {
        }
    }
}
