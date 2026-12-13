package com.quickcall.app

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView

class ContactAdapter(
    private val activity: Activity,
    private val onFavoriteChanged: () -> Unit,
) : BaseAdapter() {

    private var items: List<Contact> = emptyList()
    private var favorites: Set<Long> = emptySet()

    fun submit(list: List<Contact>, fav: Set<Long>) {
        items = list
        favorites = fav
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = items[position].id

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(activity).inflate(R.layout.item_contact, parent, false)
        val c = items[position]

        Avatar.apply(v.findViewById(R.id.initial), c.name)
        v.findViewById<TextView>(R.id.name).text = c.name
        v.findViewById<TextView>(R.id.number).text = c.number

        val star = v.findViewById<ImageView>(R.id.star)
        star.setImageResource(if (c.id in favorites) R.drawable.ic_star_on else R.drawable.ic_star_off)
        star.setOnClickListener {
            Favorites.toggle(activity, c.id)
            onFavoriteChanged()
        }

        // সারিতে চাপলে পুরো মেনু (SMS, এডিট, ডিলিট, কপি…)
        v.setOnClickListener { QuickMenu.show(activity, c.number, c) }

        v.findViewById<ImageView>(R.id.btn_phone).setOnClickListener {
            Actions.run(activity, Actions.PHONE, c.number, -1L)
        }
        setupWhatsApp(v, R.id.btn_wa_call, R.id.btn_wa_call_badge, c.hasWhatsApp) {
            Actions.run(activity, Actions.WA_CALL, c.number, c.waCallId ?: -1L)
        }
        setupWhatsApp(v, R.id.btn_wa_msg, R.id.btn_wa_msg_badge, c.hasWhatsApp) {
            Actions.run(activity, Actions.WA_CHAT, c.number, c.waChatId ?: -1L)
        }
        return v
    }

    private fun setupWhatsApp(row: View, buttonId: Int, badgeId: Int, enabled: Boolean, action: () -> Unit) {
        val button = row.findViewById<ImageView>(buttonId)
        Avatar.waButton(button, row.findViewById(badgeId), enabled)
        button.setOnClickListener(if (enabled) View.OnClickListener { action() } else null)
    }
}
