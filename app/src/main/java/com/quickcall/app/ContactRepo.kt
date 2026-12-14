package com.quickcall.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Data

/**
 * ফোনের কন্টাক্ট পড়ে। WhatsApp নিজেই প্রতিটা কন্টাক্টে নিজের কিছু row যোগ করে রাখে,
 * সেগুলো দেখে বোঝা যায় কার WhatsApp আছে, আর সেখান থেকে সরাসরি কল/চ্যাট খোলা যায়।
 *
 * দুইভাবে মেলাই:
 *  1) একই কন্টাক্টের (CONTACT_ID) সাথে WhatsApp row জোড়া থাকলে।
 *  2) জোড়া না থাকলেও (ফোন অনেক সময় WhatsApp-এর কন্টাক্টকে আলাদা রেখে দেয়)
 *     WhatsApp row-এর নম্বর (8801XXXXXXXXX@s.whatsapp.net) আর কন্টাক্টের নম্বরের
 *     শেষ ১০ ডিজিট মিললে।
 * সাধারণ WhatsApp আর WhatsApp Business দুটোই ধরা হয়।
 */
object ContactRepo {
    const val WA_CALL_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
    const val WA_CHAT_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.profile"
    const val WAB_CALL_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.voip.call"
    const val WAB_CHAT_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"

    private val CALL_MIMES = setOf(WA_CALL_MIME, WAB_CALL_MIME)
    private val ALL_MIMES = arrayOf(WA_CALL_MIME, WA_CHAT_MIME, WAB_CALL_MIME, WAB_CHAT_MIME)

    /** নম্বর মেলানোর চাবি: শুধু ডিজিট, শেষ ১০টা (01712345678, +8801712345678 দুটোই একই চাবি) */
    fun numberKey(raw: String?): String? {
        if (raw == null) return null
        val digits = raw.substringBefore('@').filter { it.isDigit() }
        return if (digits.length >= 7) digits.takeLast(10) else null
    }

    /** সব কন্টাক্ট + নম্বর দিয়ে খোঁজার টেবিল (কল লগ আর ডায়াল প্যাডের জন্য) */
    class Loaded(
        val contacts: List<Contact>,
        /** নম্বরের চাবি → কন্টাক্ট (কন্টাক্টের সব নম্বর ধরে) */
        val byNumber: Map<String, Contact>,
        val waCallByNumber: Map<String, Long>,
        val waChatByNumber: Map<String, Long>,
    ) {
        /** এই নম্বরের কন্টাক্ট; না থাকলে WhatsApp-এর তথ্য দিয়ে একটা নামহীন কন্টাক্ট */
        fun lookup(number: String): Contact? {
            val key = ContactRepo.numberKey(number) ?: return null
            byNumber[key]?.let { return it }
            val call = waCallByNumber[key]
            val chat = waChatByNumber[key]
            if (call == null && chat == null) return null
            return Contact(-1L, number, number, call, chat)
        }

        companion object {
            val EMPTY = Loaded(emptyList(), emptyMap(), emptyMap(), emptyMap())
        }
    }

    /** শেষবার লোড করা তালিকা (অন্য স্ক্রিন দ্রুত খোলার জন্য) */
    @Volatile
    var cache: Loaded = Loaded.EMPTY

    fun load(context: Context): List<Contact> = loadAll(context).contacts

    fun loadAll(context: Context): Loaded {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return Loaded.EMPTY
        }
        val cr = context.contentResolver

        val callByContact = HashMap<Long, Long>()
        val chatByContact = HashMap<Long, Long>()
        val callByNumber = HashMap<String, Long>()
        val chatByNumber = HashMap<String, Long>()

        cr.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID, Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA3),
            "${Data.MIMETYPE} IN (?, ?, ?, ?)",
            ALL_MIMES,
            null
        )?.use { c ->
            while (c.moveToNext()) {
                val dataId = c.getLong(0)
                val contactId = c.getLong(1)
                val isCall = c.getString(2) in CALL_MIMES
                // DATA1 সাধারণত "8801XXXXXXXXX@s.whatsapp.net"; না থাকলে DATA3-এ নম্বর লেখা থাকে
                val key = numberKey(c.getString(3)) ?: numberKey(c.getString(4))
                if (isCall) {
                    callByContact.putIfAbsent(contactId, dataId)
                    if (key != null) callByNumber.putIfAbsent(key, dataId)
                } else {
                    chatByContact.putIfAbsent(contactId, dataId)
                    if (key != null) chatByNumber.putIfAbsent(key, dataId)
                }
            }
        }

        // সেটিংসে যেসব অ্যাকাউন্ট (SIM, Google…) লুকানো, তাদের কন্টাক্ট তালিকায় দেখাই না
        val rawAccount = ContactAccounts.rawContactAccounts(context)
        val hidden = Prefs.hiddenAccounts(context)
        val visibleIds = HashSet<Long>()

        val result = LinkedHashMap<Long, Contact>()
        val keysOfContact = HashMap<Long, MutableList<String>>()
        cr.query(
            Phone.CONTENT_URI,
            arrayOf(
                Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.IS_SUPER_PRIMARY,
                Phone.PHOTO_THUMBNAIL_URI, Phone.RAW_CONTACT_ID
            ),
            null,
            null,
            "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val contactId = c.getLong(0)
                val name = c.getString(1) ?: continue
                val number = c.getString(2) ?: continue
                val isPrimary = c.getInt(3) == 1
                val photo = c.getString(4)
                val account = rawAccount[c.getLong(5)] ?: ContactAccounts.PHONE_KEY
                if (account !in hidden) visibleIds.add(contactId)
                val key = numberKey(number)
                if (key != null) keysOfContact.getOrPut(contactId) { ArrayList() }.add(key)

                val old = result[contactId]
                // এই নম্বরে বা একই কন্টাক্টে WhatsApp আছে কি না
                val call = callByContact[contactId] ?: key?.let { callByNumber[it] } ?: old?.waCallId
                val chat = chatByContact[contactId] ?: key?.let { chatByNumber[it] } ?: old?.waChatId

                // একই মানুষের একাধিক নম্বর থাকলে: ডিফল্ট নম্বর, নইলে যে নম্বরে WhatsApp আছে, নইলে প্রথমটা
                val keepNumber = when {
                    old == null -> number
                    isPrimary -> number
                    !old.hasWhatsApp && key != null && (callByNumber[key] != null || chatByNumber[key] != null) -> number
                    else -> old.number
                }
                result[contactId] = Contact(contactId, name, keepNumber, call, chat, photo ?: old?.photo)
            }
        }
        val byNumber = HashMap<String, Contact>()
        for ((id, keys) in keysOfContact) {
            val contact = result[id] ?: continue
            for (k in keys) byNumber.putIfAbsent(k, contact)
        }
        // কল লগে নাম দেখানোর জন্য byNumber-এ সবাই থাকে, তালিকায় শুধু দৃশ্যমানরা
        val visible = if (hidden.isEmpty()) result.values.toList() else result.values.filter { it.id in visibleIds }
        val loaded = Loaded(visible, byNumber, callByNumber, chatByNumber)
        cache = loaded
        return loaded
    }
}
