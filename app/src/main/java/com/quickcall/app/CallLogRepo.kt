package com.quickcall.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog

/** কল লগের একটা লাইন (পরপর একই নম্বরের একই ধরনের কল এক লাইনে, count দিয়ে) */
data class CallEntry(
    val number: String,
    val cachedName: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
    val count: Int = 1,
    /** কল লগের আসল row-গুলোর _ID (মুছে ফেলার জন্য) */
    val ids: List<Long> = emptyList(),
) {
    val kind: Int
        get() = when (type) {
            CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> MISSED
            CallLog.Calls.OUTGOING_TYPE -> OUTGOING
            else -> INCOMING
        }

    companion object {
        const val ALL = 0
        const val MISSED = 1
        const val OUTGOING = 2
        const val INCOMING = 3
    }
}

object CallLogRepo {
    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    /** একটা নম্বরের সব কল (জোড়া না লাগিয়ে, নতুনগুলো আগে) — কন্টাক্টের পাতার কল হিস্ট্রি */
    fun loadFor(context: Context, number: String, limit: Int = 300): List<CallEntry> {
        if (!hasPermission(context)) return emptyList()
        val key = ContactRepo.numberKey(number)
        val tail = number.filter { it.isDigit() }.takeLast(7)
        if (tail.isEmpty()) return emptyList()
        val out = ArrayList<CallEntry>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                ),
                "${CallLog.Calls.NUMBER} LIKE ?",
                arrayOf("%$tail"),
                "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val n = c.getString(1) ?: ""
                    // শেষ ৭ ডিজিটে মিললেও আসল চাবি মিলিয়ে নিই
                    if (key != null && ContactRepo.numberKey(n) != key) continue
                    out.add(CallEntry(n, c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5), ids = listOf(c.getLong(0))))
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out
    }

    fun load(context: Context, limit: Int = 500): List<CallEntry> {
        if (!hasPermission(context)) return emptyList()
        val raw = ArrayList<CallEntry>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                ),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext() && raw.size < limit) {
                    val number = c.getString(1) ?: ""
                    raw.add(
                        CallEntry(
                            number, c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5),
                            ids = listOf(c.getLong(0))
                        )
                    )
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }

        // পরপর একই নম্বরের একই ধরনের কল জোড়া লাগাই
        val out = ArrayList<CallEntry>()
        for (e in raw) {
            val last = out.lastOrNull()
            if (last != null && last.kind == e.kind &&
                ContactRepo.numberKey(last.number) != null &&
                ContactRepo.numberKey(last.number) == ContactRepo.numberKey(e.number)
            ) {
                out[out.size - 1] = last.copy(count = last.count + 1, ids = last.ids + e.ids)
            } else {
                out.add(e)
            }
        }
        return out
    }
}
