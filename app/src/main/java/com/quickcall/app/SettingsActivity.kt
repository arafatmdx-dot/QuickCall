package com.quickcall.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.CheckBox
import android.widget.RadioButton
import android.telecom.TelecomManager
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/** সেটিংস: ভাষা, ডার্ক মোড, ব্লক করা নম্বর, কল লগ মোছা */
class SettingsActivity : Activity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        // ভাষা
        val rgLang = findViewById<RadioGroup>(R.id.rg_lang)
        rgLang.check(if (Prefs.lang(this) == Prefs.LANG_EN) R.id.rb_lang_en else R.id.rb_lang_bn)
        rgLang.setOnCheckedChangeListener { _, id ->
            val lang = if (id == R.id.rb_lang_en) Prefs.LANG_EN else Prefs.LANG_BN
            if (lang != Prefs.lang(this)) {
                Prefs.setLang(this, lang)
                CallWidgetProvider.refresh(this)
                recreate()
            }
        }

        // থিম
        val rgTheme = findViewById<RadioGroup>(R.id.rg_theme)
        rgTheme.check(
            when (Prefs.theme(this)) {
                Prefs.THEME_LIGHT -> R.id.rb_theme_light
                Prefs.THEME_DARK -> R.id.rb_theme_dark
                else -> R.id.rb_theme_system
            }
        )
        rgTheme.setOnCheckedChangeListener { _, id ->
            val t = when (id) {
                R.id.rb_theme_light -> Prefs.THEME_LIGHT
                R.id.rb_theme_dark -> Prefs.THEME_DARK
                else -> Prefs.THEME_SYSTEM
            }
            if (t != Prefs.theme(this)) {
                Prefs.setTheme(this, t)
                recreate()
            }
        }

        // কন্টাক্ট কোথা থেকে দেখাবে + সিঙ্ক
        findViewById<View>(R.id.btn_sync).setOnClickListener { open(Intent(Settings.ACTION_SYNC_SETTINGS)) }
        findViewById<View>(R.id.btn_contacts_app).setOnClickListener {
            open(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        }

        // ব্লক
        findViewById<View>(R.id.btn_block_add).setOnClickListener { askNumberToBlock() }
        findViewById<View>(R.id.btn_allow_blocking).setOnClickListener { Blocklist.askScreeningRole(this) }
        findViewById<View>(R.id.btn_system_block).setOnClickListener {
            try {
                val tm = getSystemService(TelecomManager::class.java)
                startActivity(tm!!.createManageBlockedNumbersIntent())
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.action_failed), Toast.LENGTH_SHORT).show()
            }
        }

        // অন্যান্য
        findViewById<View>(R.id.btn_clear_log).setOnClickListener { QuickMenu.clearCallLog(this) }
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            null
        }
        findViewById<TextView>(R.id.version).text = getString(R.string.version, version ?: "")
    }

    override fun onResume() {
        super.onResume()
        refreshBlocked()
        setupSim()
        loadAccounts()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        setupSim()
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.action_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------- কল করার সিম ----------

    private fun setupSim() {
        val rg = findViewById<RadioGroup>(R.id.rg_sim)
        val note = findViewById<TextView>(R.id.sim_note)
        rg.setOnCheckedChangeListener(null)
        rg.removeAllViews()
        note.setOnClickListener(null)

        if (!Sims.hasPermission(this)) {
            note.text = getString(R.string.sim_need_permission)
            note.setTextColor(getColor(R.color.phone_blue))
            note.visibility = View.VISIBLE
            note.setOnClickListener { requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 41) }
            return
        }
        val sims = Sims.list(this)
        if (sims.size < 2) {
            note.text = getString(R.string.sim_single)
            note.setTextColor(getColor(R.color.text_sub))
            note.visibility = View.VISIBLE
            return
        }
        note.visibility = View.GONE

        // প্রথমটা "প্রতিবার জিজ্ঞেস করুন", তারপর প্রতিটা সিম
        val options = ArrayList<Pair<String?, String>>()
        options.add(null to getString(R.string.sim_ask))
        for (sim in sims) options.add(sim.handle.id to sim.label)
        val current = Sims.preferred(this, sims)?.handle?.id
        val idToSim = HashMap<Int, String?>()
        var checkedId = View.NO_ID
        for ((simId, label) in options) {
            val rb = RadioButton(this)
            rb.id = View.generateViewId()
            rb.text = label
            rb.textSize = 16f
            rb.setTextColor(getColor(R.color.text_main))
            rb.buttonTintList = ColorStateList.valueOf(getColor(R.color.tab_on))
            rb.setPadding(dp(12), 0, 0, 0)
            val lp = RadioGroup.LayoutParams(RadioGroup.LayoutParams.MATCH_PARENT, dp(52))
            lp.marginStart = dp(8)
            rb.layoutParams = lp
            rg.addView(rb)
            idToSim[rb.id] = simId
            if (simId == current) checkedId = rb.id
        }
        rg.check(checkedId)
        rg.setOnCheckedChangeListener { _, id -> Prefs.setCallSim(this, idToSim[id]) }
    }

    // ---------- কোন কন্টাক্ট দেখাবে ----------

    private fun loadAccounts() {
        Thread {
            val list = ContactAccounts.list(this)
            val labels = list.map { ContactAccounts.label(this, it) }
            runOnUiThread { if (!isFinishing && !isDestroyed) showAccounts(list, labels) }
        }.start()
    }

    private fun showAccounts(list: List<ContactAccounts.Account>, labels: List<String>) {
        val container = findViewById<LinearLayout>(R.id.account_list)
        container.removeAllViews()
        if (list.isEmpty()) {
            val tv = TextView(this)
            tv.text = getString(R.string.no_result)
            tv.setTextColor(getColor(R.color.text_sub))
            tv.setPadding(dp(16), dp(12), dp(16), dp(12))
            container.addView(tv)
            return
        }
        val hidden = Prefs.hiddenAccounts(this)
        list.forEachIndexed { i, acc ->
            val cb = CheckBox(this)
            cb.text = getString(R.string.account_row, labels[i], acc.count)
            cb.textSize = 16f
            cb.setTextColor(getColor(R.color.text_main))
            cb.buttonTintList = ColorStateList.valueOf(getColor(R.color.tab_on))
            cb.setPadding(dp(12), 0, 0, 0)
            cb.minHeight = dp(52)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = dp(8)
            cb.layoutParams = lp
            cb.isChecked = acc.key !in hidden
            cb.setOnCheckedChangeListener { _, checked -> Prefs.setAccountShown(this, acc.key, checked) }
            container.addView(cb)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        refreshBlocked()
    }

    private fun refreshBlocked() {
        // ব্লক কতটা কাজ করবে সেটা জানাই
        val status = findViewById<TextView>(R.id.block_status)
        val allow = findViewById<View>(R.id.btn_allow_blocking)
        when {
            !Blocklist.screeningSupported() -> {
                status.text = getString(R.string.block_old_android)
                allow.visibility = View.GONE
            }
            Blocklist.hasScreeningRole(this) -> {
                status.text = getString(R.string.blocking_active)
                allow.visibility = View.GONE
            }
            else -> {
                status.text = getString(R.string.block_need_role)
                allow.visibility = View.VISIBLE
            }
        }

        val container = findViewById<LinearLayout>(R.id.blocked_list)
        container.removeAllViews()
        val numbers = Blocklist.numbers(this)
        findViewById<View>(R.id.blocked_empty).visibility = if (numbers.isEmpty()) View.VISIBLE else View.GONE
        for (n in numbers) {
            val row = layoutInflater.inflate(R.layout.item_blocked, container, false)
            val c = ContactRepo.cache.lookup(n)
            val name = if (c != null && c.id > 0) c.name else null
            row.findViewById<TextView>(R.id.b_name).text = name ?: n
            val numView = row.findViewById<TextView>(R.id.b_number)
            numView.text = n
            numView.visibility = if (name == null) View.GONE else View.VISIBLE
            row.findViewById<View>(R.id.b_remove).setOnClickListener {
                Blocklist.remove(this, n)
                refreshBlocked()
            }
            container.addView(row)
        }
    }

    private fun askNumberToBlock() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_PHONE
        input.hint = getString(R.string.block_hint)
        val box = FrameLayout(this)
        val pad = (20 * resources.displayMetrics.density).toInt()
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle(R.string.block_add)
            .setView(box)
            .setPositiveButton(R.string.block) { _, _ ->
                val n = input.text.toString().trim()
                if (n.isNotEmpty()) {
                    Blocklist.add(this, n)
                    refreshBlocked()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
