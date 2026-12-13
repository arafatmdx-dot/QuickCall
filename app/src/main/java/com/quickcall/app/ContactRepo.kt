package com.quickcall.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Data

/**
 * ফোনের কন্টাক্ট পড়ে। WhatsApp নিজেই প্রতিটা কন্টাক্টে নিজের কিছু row যোগ করে রাখে,
 * সেগুলো দেখে বোঝা যায় কার WhatsApp আছে, আর সেখান থেকে সরাসরি কল/চ্যাট খোলা যায়।
 */
object ContactRepo {
    const val WA_CALL_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
    const val WA_CHAT_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

    fun load(context: Context): List<Contact> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val cr = context.contentResolver

        val waCall = HashMap<Long, Long>()
        val waChat = HashMap<Long, Long>()
        cr.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID, Data.CONTACT_ID, Data.MIMETYPE),
            "${Data.MIMETYPE} IN (?, ?)",
            arrayOf(WA_CALL_MIME, WA_CHAT_MIME),
            null
        )?.use { c ->
            while (c.moveToNext()) {
                val dataId = c.getLong(0)
                val contactId = c.getLong(1)
                if (c.getString(2) == WA_CALL_MIME) waCall.putIfAbsent(contactId, dataId)
                else waChat.putIfAbsent(contactId, dataId)
            }
        }

        val result = LinkedHashMap<Long, Contact>()
        cr.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.IS_SUPER_PRIMARY),
            null,
            null,
            "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val contactId = c.getLong(0)
                val name = c.getString(1) ?: continue
                val number = c.getString(2) ?: continue
                val isPrimary = c.getInt(3) == 1
                // একই মানুষের একাধিক নম্বর থাকলে প্রথমটা (বা ডিফল্ট নম্বরটা) রাখি
                if (contactId !in result || isPrimary) {
                    result[contactId] = Contact(contactId, name, number, waCall[contactId], waChat[contactId])
                }
            }
        }
        return result.values.toList()
    }
}
