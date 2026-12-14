package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.widget.Toast

/** কন্টাক্ট বা নম্বরে চাপলে যে মেনু আসে, আর কন্টাক্ট সেভ/এডিট/SMS-এর কাজগুলো */
object QuickMenu {

    /** মুছে ফেলার পর তালিকা নতুন করে লোড করার জন্য (MainActivity এটা করে) */
    interface Host {
        fun reload()
    }

    fun show(activity: Activity, number: String, contact: Contact?, callIds: List<Long> = emptyList()) {
        val saved = contact != null && contact.id > 0
        val wa = contact?.hasWhatsApp == true
        val title = if (saved) "${contact!!.name}\n$number" else number

        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun add(label: Int, action: () -> Unit) {
            labels.add(activity.getString(label)); actions.add(action)
        }

        add(R.string.m_sim_call) { Actions.run(activity, Actions.PHONE, number, -1L) }
        if (activity !is ContactActivity) add(R.string.m_history) { ContactActivity.open(activity, number) }
        if (wa) {
            add(R.string.m_wa_call) { Actions.run(activity, Actions.WA_CALL, number, contact!!.waCallId ?: -1L) }
            add(R.string.m_wa_msg) { Actions.run(activity, Actions.WA_CHAT, number, contact!!.waChatId ?: -1L) }
        } else {
            add(R.string.m_wa_try) { Actions.run(activity, Actions.WA_CHAT, number, -1L) }
        }
        add(R.string.m_sms) { sms(activity, number) }
        if (saved) {
            add(R.string.m_view_contact) { viewContact(activity, contact!!.id) }
            add(R.string.m_edit_contact) { editContact(activity, contact!!.id) }
        } else {
            add(R.string.m_save_contact) { saveContact(activity, number) }
        }
        add(R.string.m_copy) { copy(activity, number) }
        add(R.string.m_share) { share(activity, if (saved) "${contact!!.name}: $number" else number) }
        val blocked = Blocklist.isBlocked(activity, number)
        add(if (blocked) R.string.m_unblock else R.string.m_block) {
            Blocklist.toggle(activity, number)
            (activity as? Host)?.reload()
        }
        if (callIds.isNotEmpty()) {
            add(R.string.m_delete_call) { deleteCalls(activity, callIds, null) }
            add(R.string.m_delete_all_calls) { deleteCalls(activity, emptyList(), number) }
        }
        if (saved) add(R.string.m_delete_contact) { deleteContact(activity, contact!!) }

        AlertDialog.Builder(activity)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun safeStart(activity: Activity, intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(activity, activity.getString(R.string.action_failed), Toast.LENGTH_SHORT).show()
        }
    }

    fun sms(activity: Activity, number: String) =
        safeStart(activity, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    /** ফোনের কন্টাক্ট অ্যাপে "নতুন কন্টাক্ট" খোলে, নম্বর বসানো থাকে */
    fun saveContact(activity: Activity, number: String?) {
        val i = Intent(ContactsContract.Intents.Insert.ACTION)
            .setType(ContactsContract.RawContacts.CONTENT_TYPE)
            .putExtra("finishActivityOnSaveCompleted", true)
        if (!number.isNullOrBlank()) i.putExtra(ContactsContract.Intents.Insert.PHONE, number)
        safeStart(activity, i)
    }

    fun viewContact(activity: Activity, id: Long) =
        safeStart(activity, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)))

    fun editContact(activity: Activity, id: Long) = safeStart(
        activity,
        Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id))
            .putExtra("finishActivityOnSaveCompleted", true)
    )

    private fun copy(activity: Activity, number: String) {
        val cm = activity.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("number", number))
        Toast.makeText(activity, activity.getString(R.string.copied), Toast.LENGTH_SHORT).show()
    }

    private fun share(activity: Activity, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        safeStart(activity, Intent.createChooser(i, null))
    }

    // ---------- মুছে ফেলা ----------

    private fun hasOrAsk(activity: Activity, permission: String): Boolean {
        if (activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return true
        activity.requestPermissions(arrayOf(permission), 21)
        Toast.makeText(activity, activity.getString(R.string.allow_then_retry), Toast.LENGTH_LONG).show()
        return false
    }

    private fun confirm(activity: Activity, message: String, action: () -> Unit) {
        AlertDialog.Builder(activity)
            .setMessage(message)
            .setPositiveButton(R.string.delete) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun done(activity: Activity, ok: Boolean) {
        Toast.makeText(
            activity,
            activity.getString(if (ok) R.string.deleted else R.string.action_failed),
            Toast.LENGTH_SHORT
        ).show()
        (activity as? Host)?.reload()
    }

    fun deleteContact(activity: Activity, contact: Contact) {
        if (!hasOrAsk(activity, Manifest.permission.WRITE_CONTACTS)) return
        confirm(activity, activity.getString(R.string.confirm_delete_contact, contact.name)) {
            val ok = try {
                activity.contentResolver.delete(
                    ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id), null, null
                ) > 0
            } catch (_: Exception) {
                false
            }
            if (ok) Favorites.remove(activity, contact.id)
            done(activity, ok)
        }
    }

    /** ids দিলে শুধু ওই কলগুলো, number দিলে ওই নম্বরের সব কল মোছে */
    fun deleteCalls(activity: Activity, ids: List<Long>, number: String?) {
        if (!hasOrAsk(activity, Manifest.permission.WRITE_CALL_LOG)) return
        val msg = activity.getString(if (number != null) R.string.confirm_delete_all_calls else R.string.confirm_delete_call)
        confirm(activity, msg) {
            val ok = try {
                val n = if (number != null) {
                    activity.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls.NUMBER} = ?", arrayOf(number))
                } else {
                    activity.contentResolver.delete(
                        CallLog.Calls.CONTENT_URI,
                        "${CallLog.Calls._ID} IN (${ids.joinToString(",")})",
                        null
                    )
                }
                n > 0
            } catch (_: Exception) {
                false
            }
            done(activity, ok)
        }
    }

    /** কল লগ পুরো খালি করা */
    fun clearCallLog(activity: Activity) {
        if (!hasOrAsk(activity, Manifest.permission.WRITE_CALL_LOG)) return
        confirm(activity, activity.getString(R.string.confirm_clear_log)) {
            val ok = try {
                activity.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null) >= 0
            } catch (_: Exception) {
                false
            }
            done(activity, ok)
        }
    }
}
