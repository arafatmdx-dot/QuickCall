package com.quickcall.app

import android.content.Context

/** ⭐ দেওয়া কন্টাক্টগুলো ফোনে সেভ থাকে; উইজেটে শুধু এরাই দেখায়। */
object Favorites {
    private const val PREFS = "quickcall"
    private const val KEY = "favorites"

    fun get(context: Context): Set<Long> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())!!
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    /** true ফেরত দিলে এখন প্রিয়তে আছে */
    fun toggle(context: Context, id: Long): Boolean {
        val set = get(context).toMutableSet()
        val nowFavorite = if (set.remove(id)) false else set.add(id)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY, set.map { it.toString() }.toSet())
            .apply()
        return nowFavorite
    }

    fun remove(context: Context, id: Long) {
        val set = get(context).toMutableSet()
        if (set.remove(id)) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY, set.map { it.toString() }.toSet())
                .apply()
        }
    }
}
