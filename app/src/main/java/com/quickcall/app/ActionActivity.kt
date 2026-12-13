package com.quickcall.app

import android.app.Activity
import android.os.Bundle

/** উইজেট থেকে আসা চাপ ধরে সঠিক কল/চ্যাট চালু করে, তারপর নিজে বন্ধ হয়ে যায়। */
class ActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Actions.run(
            this,
            intent.getIntExtra(Actions.EXTRA_TYPE, 0),
            intent.getStringExtra(Actions.EXTRA_NUMBER) ?: "",
            intent.getLongExtra(Actions.EXTRA_DATA_ID, -1L)
        )
        finish()
    }
}
