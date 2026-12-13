package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        const val EXTRA_FOCUS_SEARCH = "focus_search"
        private const val REQ_PERMS = 10
    }

    private lateinit var search: EditText
    private lateinit var status: TextView
    private lateinit var adapter: ContactAdapter
    private var all: List<Contact> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        search = findViewById(R.id.search)
        status = findViewById(R.id.status)
        adapter = ContactAdapter(this) {
            refreshList()
            CallWidgetProvider.refresh(this)
        }
        findViewById<ListView>(R.id.list).adapter = adapter

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = refreshList()
        })

        findViewById<Button>(R.id.btn_add_widget).setOnClickListener { pinWidget() }

        if (intent.getBooleanExtra(EXTRA_FOCUS_SEARCH, false)) {
            search.requestFocus()
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }

        val missing = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQ_PERMS)
    }

    override fun onResume() {
        super.onResume()
        if (hasContactsPermission()) loadContacts()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasContactsPermission()) {
            loadContacts()
        } else {
            showStatus(getString(R.string.need_permission))
        }
    }

    private fun hasContactsPermission() =
        checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun loadContacts() {
        if (all.isEmpty()) showStatus(getString(R.string.loading))
        Thread {
            val list = ContactRepo.load(applicationContext)
            runOnUiThread {
                all = list
                refreshList()
                CallWidgetProvider.refresh(this)
            }
        }.start()
    }

    private fun refreshList() {
        val q = search.text.toString().trim().lowercase()
        val qDigits = q.filter { it.isDigit() }
        val fav = Favorites.get(this)

        val filtered = all
            .filter {
                q.isEmpty() ||
                    it.name.lowercase().contains(q) ||
                    (qDigits.isNotEmpty() && it.number.filter { ch -> ch.isDigit() }.contains(qDigits))
            }
            .sortedByDescending { it.id in fav } // প্রিয়রা সবার উপরে

        adapter.submit(filtered, fav)
        if (filtered.isEmpty() && hasContactsPermission()) showStatus(getString(R.string.no_result)) else showStatus(null)
    }

    private fun showStatus(text: String?) {
        status.text = text ?: ""
        status.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun pinWidget() {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, CallWidgetProvider::class.java), null, null)
        } else {
            Toast.makeText(this, getString(R.string.add_widget_manual), Toast.LENGTH_LONG).show()
        }
    }
}
