package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager

/** ডুয়াল সিম: কোন সিম দিয়ে কল যাবে */
object Sims {
    data class Sim(val handle: PhoneAccountHandle, val label: String)

    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /** ফোনে চালু থাকা সিমগুলো ("SIM 1 · Grameenphone" ধরনের নামসহ) */
    fun list(context: Context): List<Sim> {
        if (!hasPermission(context)) return emptyList()
        val fromTelecom = fromTelecom(context)
        if (fromTelecom.size >= 2) return fromTelecom
        // Samsung ইত্যাদি ফোনে Telecom অনেক সময় একটা সিমই দেখায়, তাই SubscriptionManager থেকেও দেখি
        val fromSubs = fromSubscriptions(context, fromTelecom)
        return if (fromSubs.size > fromTelecom.size) fromSubs else fromTelecom
    }

    private fun fromTelecom(context: Context): List<Sim> = try {
        val tm = context.getSystemService(TelecomManager::class.java)
        tm?.callCapablePhoneAccounts?.mapIndexed { i, h ->
            val carrier = tm.getPhoneAccount(h)?.label?.toString()?.trim()
            val slot = "SIM ${i + 1}"
            Sim(h, if (carrier.isNullOrEmpty()) slot else "$slot · $carrier")
        } ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    @Suppress("DEPRECATION")
    private fun fromSubscriptions(context: Context, known: List<Sim>): List<Sim> = try {
        val sm = context.getSystemService(SubscriptionManager::class.java)
        val subs = sm?.activeSubscriptionInfoList?.sortedBy { it.simSlotIndex } ?: emptyList()
        subs.map { info ->
            val subId = info.subscriptionId.toString()
            val iccId = runCatching { info.iccId }.getOrNull() ?: ""
            // Telecom-এর হ্যান্ডেলের id সাধারণত subId বা ICCID; মিললে সেটাই নিই, না মিললে নিজেই বানাই
            val handle = known.firstOrNull { it.handle.id == subId || (iccId.isNotEmpty() && it.handle.id == iccId) }?.handle
                ?: PhoneAccountHandle(TELEPHONY_SERVICE, subId)
            val carrier = (info.displayName ?: info.carrierName)?.toString()?.trim()
            val slot = "SIM ${info.simSlotIndex + 1}"
            Sim(handle, if (carrier.isNullOrEmpty()) slot else "$slot · $carrier")
        }
    } catch (_: Exception) {
        emptyList()
    }

    private val TELEPHONY_SERVICE = ComponentName(
        "com.android.phone", "com.android.services.telephony.TelephonyConnectionService"
    )

    /** সেটিংসে ঠিক করা সিম (না থাকলে বা "প্রতিবার জিজ্ঞেস" হলে null) */
    fun preferred(context: Context, sims: List<Sim>): Sim? {
        val id = Prefs.callSim(context) ?: return null
        return sims.firstOrNull { it.handle.id == id }
    }

    fun call(activity: Activity, uri: Uri, handle: PhoneAccountHandle) {
        try {
            val extras = Bundle()
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            activity.getSystemService(TelecomManager::class.java)!!.placeCall(uri, extras)
            return
        } catch (_: Exception) {
            // নিচের সাধারণ উপায়ে চেষ্টা
        }
        val slot = list(activity).indexOfFirst { it.handle == handle }
        val intent = Intent(Intent.ACTION_CALL, uri).putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
        if (slot >= 0) {
            // Samsung/অন্যান্য ফোনের জন্য সিম স্লটের সাধারণ extra-গুলো
            intent.putExtra("com.android.phone.extra.slot", slot)
            intent.putExtra("simSlot", slot)
            intent.putExtra("slot", slot)
            intent.putExtra("simslot", slot)
        }
        activity.startActivity(intent)
    }

    /**
     * দুটো সিম থাকলে কোনটা দিয়ে কল যাবে জিজ্ঞেস করে।
     * true ফেরত দিলে প্রশ্ন দেখানো হয়েছে; বন্ধ হলে onDone ডাকা হবে।
     */
    fun callWithChoice(activity: Activity, uri: Uri, onDone: (() -> Unit)?): Boolean {
        val sims = list(activity)
        if (sims.size < 2) {
            activity.startActivity(Intent(Intent.ACTION_CALL, uri))
            return false
        }
        val chosen = preferred(activity, sims)
        if (chosen != null) {
            call(activity, uri, chosen.handle)
            return false
        }
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.choose_sim, uri.schemeSpecificPart))
            .setItems(sims.map { it.label }.toTypedArray()) { _, which -> call(activity, uri, sims[which].handle) }
            .setOnDismissListener { onDone?.invoke() }
            .show()
        return true
    }
}
