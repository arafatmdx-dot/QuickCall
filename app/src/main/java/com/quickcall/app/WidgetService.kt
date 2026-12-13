package com.quickcall.app

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class WidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)
}

private class Factory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<Contact> = emptyList()

    override fun onCreate() {}
    override fun onDestroy() {}

    override fun onDataSetChanged() {
        val fav = Favorites.get(context)
        items = if (fav.isEmpty()) emptyList() else ContactRepo.load(context).filter { it.id in fav }
    }

    override fun getCount() = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_item)
        val c = items.getOrNull(position) ?: return rv

        rv.setTextViewText(R.id.w_initial, c.initial)
        rv.setTextViewText(R.id.w_name, c.name)

        rv.setOnClickFillInIntent(R.id.w_phone, fill(Actions.PHONE, c, -1L))

        if (c.hasWhatsApp) {
            rv.setInt(R.id.w_wa_call, "setBackgroundResource", R.drawable.btn_wa_bg)
            rv.setOnClickFillInIntent(R.id.w_wa_call, fill(Actions.WA_CALL, c, c.waCallId ?: -1L))
        } else {
            rv.setInt(R.id.w_wa_call, "setBackgroundResource", R.drawable.btn_off_bg)
        }

        if (c.hasWhatsApp) {
            rv.setInt(R.id.w_wa_msg, "setBackgroundResource", R.drawable.btn_wa_bg)
            rv.setOnClickFillInIntent(R.id.w_wa_msg, fill(Actions.WA_CHAT, c, c.waChatId ?: -1L))
        } else {
            rv.setInt(R.id.w_wa_msg, "setBackgroundResource", R.drawable.btn_off_bg)
        }
        return rv
    }

    private fun fill(type: Int, c: Contact, dataId: Long) = Intent()
        .putExtra(Actions.EXTRA_TYPE, type)
        .putExtra(Actions.EXTRA_NUMBER, c.number)
        .putExtra(Actions.EXTRA_DATA_ID, dataId)

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = items.getOrNull(position)?.id ?: position.toLong()
    override fun hasStableIds() = true
}
