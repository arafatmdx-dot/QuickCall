package com.quickcall.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast

/** কন্টাক্ট বা নম্বরে চাপলে যে মেনু আসে, আর কন্টাক্ট সেভ/এডিট/SMS-এর কাজগুলো */
object QuickMenu {

    fun show(activity: Activity, number: String, contact: Contact?) {
        val saved = contact != null && contact.id > 0
        val wa = contact?.hasWhatsApp == true
        val title = if (saved) "${contact!!.name}\n$number" else number

        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun add(label: Int, action: () -> Unit) {
            labels.add(activity.getString(label)); actions.add(action)
        }

        add(R.string.m_sim_call) { Actions.run(activity, Actions.PHONE, number, -1L) }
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
}
