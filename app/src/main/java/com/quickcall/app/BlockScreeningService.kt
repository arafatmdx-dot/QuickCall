package com.quickcall.app

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService

/** আসা কল ব্লক তালিকায় থাকলে বাজার আগেই কেটে দেয় (সেভ না থাকা নম্বরের জন্য, Android 10+) */
class BlockScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val incoming = Build.VERSION.SDK_INT < 29 ||
            callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        val number = callDetails.handle?.schemeSpecificPart
        val block = incoming && Blocklist.isBlocked(this, number)

        val response = CallScreeningService.CallResponse.Builder()
            .setDisallowCall(block)
            .setRejectCall(block)
            .setSkipCallLog(false)
            .setSkipNotification(block)
            .build()
        respondToCall(callDetails, response)
    }
}
