package com.quickcall.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** সেটিংস: ভাষা (বাংলা/English) আর থিম (সিস্টেম/লাইট/ডার্ক) */
object Prefs {
    private const val PREFS = "quickcall"
    private const val KEY_LANG = "lang"
    private const val KEY_THEME = "theme"

    const val LANG_BN = "bn"
    const val LANG_EN = "en"

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    private fun sp(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lang(context: Context): String = sp(context).getString(KEY_LANG, LANG_BN) ?: LANG_BN

    fun theme(context: Context): Int = sp(context).getInt(KEY_THEME, THEME_SYSTEM)

    fun setLang(context: Context, lang: String) {
        sp(context).edit().putString(KEY_LANG, lang).commit()
        // Android 13+ এ পুরো অ্যাপের (উইজেটসহ) ভাষা বদলায়
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                    LocaleList.forLanguageTags(lang)
            } catch (_: Exception) {
            }
        }
    }

    fun setTheme(context: Context, theme: Int) {
        sp(context).edit().putInt(KEY_THEME, theme).commit()
    }

    // ---------- কল করার সিম ----------
    private const val KEY_SIM = "call_sim"

    /** null = প্রতিবার জিজ্ঞেস করবে */
    fun callSim(context: Context): String? = sp(context).getString(KEY_SIM, null)

    fun setCallSim(context: Context, id: String?) {
        sp(context).edit().putString(KEY_SIM, id).apply()
    }

    // ---------- কোন অ্যাকাউন্টের কন্টাক্ট দেখাবে ----------
    private const val KEY_HIDDEN_ACC = "hidden_accounts"

    fun hiddenAccounts(context: Context): Set<String> =
        sp(context).getStringSet(KEY_HIDDEN_ACC, emptySet())?.toSet() ?: emptySet()

    fun setAccountShown(context: Context, key: String, shown: Boolean) {
        val set = hiddenAccounts(context).toMutableSet()
        if (shown) set.remove(key) else set.add(key)
        sp(context).edit().putStringSet(KEY_HIDDEN_ACC, set).apply()
    }

    /** কোন সেটিং দিয়ে স্ক্রিন বানানো হয়েছিল; বদলালে স্ক্রিন নতুন করে বানাতে হবে */
    fun signature(context: Context) = lang(context) + theme(context)

    /** প্রতিটা স্ক্রিনের attachBaseContext-এ ডাকা হয়: ভাষা আর ডার্ক/লাইট বসিয়ে দেয় */
    fun wrap(base: Context): Context {
        val locale = Locale(lang(base))
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        cfg.setLayoutDirection(locale)
        val night = when (theme(base)) {
            THEME_DARK -> Configuration.UI_MODE_NIGHT_YES
            THEME_LIGHT -> Configuration.UI_MODE_NIGHT_NO
            else -> null
        }
        if (night != null) {
            cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
        return base.createConfigurationContext(cfg)
    }
}
