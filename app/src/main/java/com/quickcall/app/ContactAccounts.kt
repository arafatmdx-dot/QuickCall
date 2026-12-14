package com.quickcall.app

import android.Manifest
import android.accounts.AccountManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.RawContacts

/** কন্টাক্টগুলো কোথায় সেভ: ফোন, SIM, Google (ড্রাইভ/জিমেইল), WhatsApp ইত্যাদি */
object ContactAccounts {
    /** অ্যাকাউন্ট ছাড়া (শুধু ফোনে) সেভ করা কন্টাক্টের চাবি */
    const val PHONE_KEY = "|"

    data class Account(val key: String, val type: String, val name: String, val count: Int)

    fun keyOf(type: String?, name: String?) = "${type ?: ""}|${name ?: ""}"

    /** raw contact id → অ্যাকাউন্টের চাবি */
    fun rawContactAccounts(context: Context): Map<Long, String> {
        val map = HashMap<Long, String>()
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return map
        try {
            context.contentResolver.query(
                RawContacts.CONTENT_URI,
                arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
                "${RawContacts.DELETED} = 0",
                null,
                null
            )?.use { c ->
                while (c.moveToNext()) map[c.getLong(0)] = keyOf(c.getString(1), c.getString(2))
            }
        } catch (_: Exception) {
        }
        return map
    }

    /** সব অ্যাকাউন্ট আর প্রতিটায় কতজন (নম্বরসহ) কন্টাক্ট */
    fun list(context: Context): List<Account> {
        val raw = rawContactAccounts(context)
        val people = HashMap<String, MutableSet<Long>>()
        try {
            context.contentResolver.query(
                Phone.CONTENT_URI, arrayOf(Phone.RAW_CONTACT_ID, Phone.CONTACT_ID), null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val key = raw[c.getLong(0)] ?: PHONE_KEY
                    people.getOrPut(key) { HashSet() }.add(c.getLong(1))
                }
            }
        } catch (_: Exception) {
        }
        return people.map { (key, ids) ->
            Account(key, key.substringBefore('|'), key.substringAfter('|'), ids.size)
        }.sortedWith(compareBy({ order(it.type) }, { it.name }))
    }

    private fun isSim(type: String) = type.contains("sim", ignoreCase = true)
    private fun isPhone(type: String) =
        type.isEmpty() || type.contains("phone", ignoreCase = true) || type.contains("local", ignoreCase = true)

    private fun order(type: String) = when {
        isPhone(type) -> 0
        isSim(type) -> 1
        type == "com.google" -> 2
        else -> 3
    }

    /** মানুষের পড়ার মতো নাম: "ফোন", "SIM", "Google · a@gmail.com", "WhatsApp" … */
    fun label(context: Context, a: Account): String {
        val type = a.type
        return when {
            isSim(type) -> if (a.name.isNotEmpty() && a.name.length <= 16) "SIM · ${a.name}" else "SIM"
            isPhone(type) -> context.getString(R.string.acc_phone)
            type == "com.google" -> "Google · ${a.name}"
            else -> {
                val app = appLabel(context, type) ?: type
                if (a.name.isNotEmpty() && a.name != app && a.name != type) "$app · ${a.name}" else app
            }
        }
    }

    private fun appLabel(context: Context, type: String): String? = try {
        val d = AccountManager.get(context).authenticatorTypes.firstOrNull { it.type == type }
        if (d == null) null
        else context.packageManager.getResourcesForApplication(d.packageName).getString(d.labelId)
    } catch (_: Exception) {
        null
    }
}
