package com.quickcall.app

import android.app.Activity
import android.content.Context
import android.os.Bundle

/** উইজেট থেকে আসা চাপ ধরে সঠিক কল/চ্যাট চালু করে, তারপর নিজে বন্ধ হয়ে যায়। */
class ActionActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // সিম বাছাইয়ের প্রশ্ন এলে উত্তর দেওয়ার পর বন্ধ হয়
        Actions.run(
            this,
            intent.getIntExtra(Actions.EXTRA_TYPE, 0),
            intent.getStringExtra(Actions.EXTRA_NUMBER) ?: "",
            intent.getLongExtra(Actions.EXTRA_DATA_ID, -1L)
        ) { finish() }
    }
}
