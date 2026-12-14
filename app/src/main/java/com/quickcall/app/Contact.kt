package com.quickcall.app

data class Contact(
    val id: Long,
    val name: String,
    val number: String,
    /** WhatsApp ভয়েস কলের data row (না থাকলে null) */
    val waCallId: Long?,
    /** WhatsApp চ্যাট/প্রোফাইলের data row (না থাকলে null) */
    val waChatId: Long?,
    /** ফোনের কন্টাক্টে সেভ করা ছবি (থাম্বনেইল), না থাকলে null */
    val photo: String? = null,
) {
    val hasWhatsApp: Boolean get() = waCallId != null || waChatId != null
    val initial: String get() = name.trim().firstOrNull()?.uppercase() ?: "?"
}
