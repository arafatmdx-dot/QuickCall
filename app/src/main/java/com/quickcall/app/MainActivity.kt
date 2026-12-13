package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity(), QuickMenu.Host {

    companion object {
        const val EXTRA_FOCUS_SEARCH = "focus_search"
        private const val REQ_PERMS = 10

        private const val TAB_CONTACTS = 0
        private const val TAB_RECENTS = 1
        private const val TAB_DIAL = 2
    }

    private lateinit var search: EditText
    private lateinit var status: TextView
    private lateinit var adapter: ContactAdapter

    private lateinit var recentAdapter: CallLogAdapter
    private lateinit var recentStatus: TextView
    private lateinit var chips: List<TextView>

    private lateinit var dialNumber: TextView
    private lateinit var dialAdapter: ContactAdapter
    private lateinit var dialSave: TextView
    private lateinit var dialWaCall: ImageView
    private lateinit var dialWaMsg: ImageView

    private var loaded: ContactRepo.Loaded = ContactRepo.Loaded.EMPTY
    private var calls: List<CallEntry> = emptyList()
    private var callFilter = CallEntry.ALL
    private var tab = TAB_CONTACTS
    private val digits = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setupContacts()
        setupRecents()
        setupDialPad()

        findViewById<View>(R.id.tab_contacts).setOnClickListener { showTab(TAB_CONTACTS) }
        findViewById<View>(R.id.tab_recents).setOnClickListener { showTab(TAB_RECENTS) }
        findViewById<View>(R.id.tab_dial).setOnClickListener { showTab(TAB_DIAL) }
        findViewById<Button>(R.id.btn_add_widget).setOnClickListener { pinWidget() }

        showTab(TAB_CONTACTS)

        if (intent.getBooleanExtra(EXTRA_FOCUS_SEARCH, false)) {
            search.requestFocus()
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }

        val missing = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQ_PERMS)
    }

    /** কিছু মুছে ফেলার পর তালিকা আবার লোড */
    override fun reload() = loadData()

    override fun onResume() {
        super.onResume()
        loadData()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!hasContactsPermission()) showStatus(getString(R.string.need_permission))
        loadData()
    }

    /**
     * ব্যাক বাটন: খোঁজা লেখা থাকলে আগে সেটা মুছে মূল তালিকায় ফেরে,
     * অন্য ট্যাবে থাকলে কন্টাক্ট ট্যাবে ফেরে; মূল স্ক্রিনে থাকলে তবেই অ্যাপ বন্ধ।
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            tab == TAB_CONTACTS && search.text.isNotEmpty() -> {
                search.setText("")
                hideKeyboard()
                findViewById<ListView>(R.id.list).setSelection(0)
            }
            tab == TAB_DIAL && digits.isNotEmpty() -> {
                digits.setLength(0)
                onDigitsChanged()
            }
            tab != TAB_CONTACTS -> showTab(TAB_CONTACTS)
            else -> super.onBackPressed()
        }
    }

    // ---------- ট্যাব ----------

    private fun showTab(t: Int) {
        tab = t
        findViewById<View>(R.id.page_contacts).visibility = if (t == TAB_CONTACTS) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_recents).visibility = if (t == TAB_RECENTS) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_dial).visibility = if (t == TAB_DIAL) View.VISIBLE else View.GONE

        styleTab(R.id.tab_contacts_icon, R.id.tab_contacts_text, t == TAB_CONTACTS)
        styleTab(R.id.tab_recents_icon, R.id.tab_recents_text, t == TAB_RECENTS)
        styleTab(R.id.tab_dial_icon, R.id.tab_dial_text, t == TAB_DIAL)

        findViewById<TextView>(R.id.title).text = getString(
            when (t) {
                TAB_RECENTS -> R.string.tab_recents
                TAB_DIAL -> R.string.tab_dial
                else -> R.string.app_name
            }
        )
        updateSubtitle()
        if (t != TAB_CONTACTS) hideKeyboard()
        if (t == TAB_RECENTS) refreshRecents()
    }

    /** উপরে ছোট লেখা: কতগুলো কন্টাক্ট / কল */
    private fun updateSubtitle() {
        val sub = findViewById<TextView>(R.id.subtitle)
        sub.text = when (tab) {
            TAB_CONTACTS -> if (loaded.contacts.isEmpty()) "" else getString(R.string.n_contacts, loaded.contacts.size)
            TAB_RECENTS -> if (calls.isEmpty()) "" else getString(R.string.n_calls, calls.sumOf { it.count })
            else -> getString(R.string.dial_hint)
        }
        sub.visibility = if (sub.text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    /** গত ২৪ ঘণ্টার মিসড কল সংখ্যা কল লগ ট্যাবে দেখায় */
    private fun updateMissedBadge() {
        val since = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        val missed = calls.filter { it.kind == CallEntry.MISSED && it.date >= since }.sumOf { it.count }
        findViewById<TextView>(R.id.tab_recents_text).text =
            if (missed > 0) getString(R.string.tab_recents_missed, missed) else getString(R.string.tab_recents)
    }

    private fun styleTab(iconId: Int, textId: Int, on: Boolean) {
        val color = getColor(if (on) R.color.wa_dark else R.color.tab_off)
        findViewById<ImageView>(iconId).setColorFilter(color)
        findViewById<TextView>(textId).setTextColor(color)
    }

    // ---------- কন্টাক্ট ----------

    private fun setupContacts() {
        search = findViewById(R.id.search)
        status = findViewById(R.id.status)
        adapter = ContactAdapter(this) { onFavoritesChanged() }
        findViewById<ListView>(R.id.list).adapter = adapter

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = refreshList()
        })
        findViewById<View>(R.id.btn_new_contact).setOnClickListener { QuickMenu.saveContact(this, null) }
    }

    private fun onFavoritesChanged() {
        refreshList()
        refreshDialMatches()
        CallWidgetProvider.refresh(this)
    }

    private fun hasContactsPermission() =
        checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun loadData() {
        if (loaded.contacts.isEmpty() && hasContactsPermission()) showStatus(getString(R.string.loading))
        Thread {
            val l = ContactRepo.loadAll(applicationContext)
            val c = CallLogRepo.load(applicationContext)
            runOnUiThread {
                loaded = l
                calls = c
                refreshList()
                refreshRecents()
                refreshDialMatches()
                updateSubtitle()
                updateMissedBadge()
                CallWidgetProvider.refresh(this)
            }
        }.start()
    }

    private fun refreshList() {
        val q = search.text.toString().trim().lowercase()
        val qDigits = q.filter { it.isDigit() }
        val fav = Favorites.get(this)

        val filtered = loaded.contacts
            .filter {
                q.isEmpty() ||
                    it.name.lowercase().contains(q) ||
                    (qDigits.isNotEmpty() && it.number.filter { ch -> ch.isDigit() }.contains(qDigits))
            }
            .sortedByDescending { it.id in fav } // প্রিয়রা সবার উপরে

        adapter.submit(filtered, fav)
        when {
            !hasContactsPermission() -> showStatus(getString(R.string.need_permission))
            filtered.isEmpty() -> showStatus(getString(R.string.no_result))
            else -> showStatus(null)
        }
    }

    private fun showStatus(text: String?) {
        status.text = text ?: ""
        status.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    // ---------- কল লগ ----------

    private fun setupRecents() {
        recentStatus = findViewById(R.id.status_recents)
        recentAdapter = CallLogAdapter(this)
        findViewById<ListView>(R.id.recent_list).adapter = recentAdapter

        chips = listOf(
            findViewById<TextView>(R.id.chip_all),
            findViewById<TextView>(R.id.chip_missed),
            findViewById<TextView>(R.id.chip_out),
            findViewById<TextView>(R.id.chip_in)
        )
        findViewById<View>(R.id.chip_clear).setOnClickListener { QuickMenu.clearCallLog(this) }
        val filters = intArrayOf(CallEntry.ALL, CallEntry.MISSED, CallEntry.OUTGOING, CallEntry.INCOMING)
        chips.forEachIndexed { i, chip ->
            chip.setOnClickListener {
                callFilter = filters[i]
                refreshRecents()
            }
        }
    }

    private fun refreshRecents() {
        val filters = intArrayOf(CallEntry.ALL, CallEntry.MISSED, CallEntry.OUTGOING, CallEntry.INCOMING)
        chips.forEachIndexed { i, chip ->
            val on = filters[i] == callFilter
            chip.setBackgroundResource(if (on) R.drawable.chip_on else R.drawable.chip_off)
            chip.setTextColor(if (on) 0xFFFFFFFF.toInt() else getColor(R.color.text_main))
        }

        val list = if (callFilter == CallEntry.ALL) calls else calls.filter { it.kind == callFilter }
        recentAdapter.submit(list, loaded)

        val msg = when {
            !CallLogRepo.hasPermission(this) -> getString(R.string.need_call_log)
            list.isEmpty() -> getString(R.string.no_calls)
            else -> null
        }
        recentStatus.text = msg ?: ""
        recentStatus.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    // ---------- ডায়াল প্যাড ----------

    private fun setupDialPad() {
        dialNumber = findViewById(R.id.dial_number)
        dialSave = findViewById(R.id.dial_save)
        dialWaCall = findViewById(R.id.dial_wa_call)
        dialWaMsg = findViewById(R.id.dial_wa_msg)
        dialAdapter = ContactAdapter(this) { onFavoritesChanged() }
        findViewById<ListView>(R.id.dial_matches).adapter = dialAdapter

        val keys = arrayOf(
            arrayOf("1" to "", "2" to "ABC", "3" to "DEF"),
            arrayOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            arrayOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            arrayOf("*" to "", "0" to "+", "#" to "")
        )
        val pad = findViewById<LinearLayout>(R.id.keypad)
        val dp = resources.displayMetrics.density
        for (row in keys) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            for ((digit, letters) in row) {
                val key = TextView(this)
                key.text = if (letters.isEmpty()) digit else "$digit\n$letters"
                key.gravity = Gravity.CENTER
                key.textSize = 24f
                key.setTextColor(getColor(R.color.text_main))
                key.setBackgroundResource(R.drawable.dial_key_bg)
                key.setLineSpacing(0f, 0.85f)
                if (letters.isNotEmpty()) {
                    val sp = android.text.SpannableString(key.text)
                    sp.setSpan(
                        android.text.style.RelativeSizeSpan(0.45f), 2, sp.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    sp.setSpan(
                        android.text.style.ForegroundColorSpan(getColor(R.color.text_sub)), 2, sp.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    key.text = sp
                }
                val lp = LinearLayout.LayoutParams(0, (58 * dp).toInt(), 1f)
                key.layoutParams = lp
                key.setOnClickListener { press(digit) }
                if (digit == "0") key.setOnLongClickListener { press("+"); true }
                r.addView(key)
            }
            pad.addView(r)
        }

        val back = findViewById<ImageView>(R.id.dial_back)
        back.setOnClickListener {
            if (digits.isNotEmpty()) {
                digits.setLength(digits.length - 1)
                onDigitsChanged()
            }
        }
        back.setOnLongClickListener {
            digits.setLength(0)
            onDigitsChanged()
            true
        }

        findViewById<View>(R.id.dial_call).setOnClickListener {
            val n = digits.toString()
            if (n.isEmpty()) {
                // খালি থাকলে শেষ ডায়াল করা নম্বর বসিয়ে দেয়
                val last = calls.firstOrNull { it.kind == CallEntry.OUTGOING && it.number.isNotBlank() }
                if (last != null) {
                    digits.append(last.number)
                    onDigitsChanged()
                } else {
                    Toast.makeText(this, getString(R.string.enter_number), Toast.LENGTH_SHORT).show()
                }
            } else {
                Actions.run(this, Actions.PHONE, n, -1L)
            }
        }
        dialWaCall.setOnClickListener {
            val n = digits.toString()
            if (n.isNotEmpty()) Actions.run(this, Actions.WA_CALL, n, loaded.lookup(n)?.waCallId ?: -1L)
        }
        dialWaMsg.setOnClickListener {
            val n = digits.toString()
            if (n.isNotEmpty()) Actions.run(this, Actions.WA_CHAT, n, loaded.lookup(n)?.waChatId ?: -1L)
        }
        dialSave.setOnClickListener { QuickMenu.saveContact(this, digits.toString()) }
        dialNumber.setOnLongClickListener {
            if (digits.isNotEmpty()) QuickMenu.show(this, digits.toString(), loaded.lookup(digits.toString()))
            true
        }
        onDigitsChanged()
    }

    private fun press(s: String) {
        digits.append(s)
        onDigitsChanged()
    }

    private fun onDigitsChanged() {
        dialNumber.text = digits.toString()
        val n = digits.toString()
        val match = if (n.length >= 7) loaded.lookup(n) else null
        val saved = match != null && match.id > 0
        dialSave.visibility = if (n.length >= 3 && !saved) View.VISIBLE else View.GONE

        val wa = match?.hasWhatsApp == true
        Avatar.waButton(dialWaCall, findViewById(R.id.dial_wa_call_badge), wa)
        Avatar.waButton(dialWaMsg, findViewById(R.id.dial_wa_msg_badge), n.isNotEmpty())
        refreshDialMatches()
    }

    private fun refreshDialMatches() {
        if (!::dialAdapter.isInitialized) return
        val d = digits.filter { it.isDigit() }.toString()
        val fav = Favorites.get(this)
        val list = if (d.isEmpty()) {
            emptyList()
        } else {
            // নম্বরে মিল, অথবা কিপ্যাডের অক্ষর দিয়ে নামে মিল (যেমন 2=ABC)
            loaded.contacts.filter {
                it.number.filter { ch -> ch.isDigit() }.contains(d) || t9(it.name).contains(d)
            }.take(50)
        }
        dialAdapter.submit(list, fav)
    }

    private fun t9(name: String): String {
        val sb = StringBuilder()
        for (ch in name.lowercase()) {
            sb.append(
                when (ch) {
                    in 'a'..'c' -> '2'
                    in 'd'..'f' -> '3'
                    in 'g'..'i' -> '4'
                    in 'j'..'l' -> '5'
                    in 'm'..'o' -> '6'
                    in 'p'..'s' -> '7'
                    in 't'..'v' -> '8'
                    in 'w'..'z' -> '9'
                    else -> ' '
                }
            )
        }
        return sb.toString()
    }

    // ---------- অন্যান্য ----------

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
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
