package com.quickcall.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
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
