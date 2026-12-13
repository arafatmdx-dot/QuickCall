package com.quickcall.app

data class Contact(
    val id: Long,
    val name: String,
    val number: String,
    /** WhatsApp ভয়েস কলের data row (না থাকলে null) */
    val waCallId: Long?,
    /** WhatsApp চ্যাট/প্রোফাইলের data row (না থাকলে null) */
    val waChatId: Long?,
) {
    val hasWhatsApp: Boolean get() = waCallId != null || waChatId != null
    val initial: String get() = name.trim().firstOrNull()?.uppercase() ?: "?"
}
