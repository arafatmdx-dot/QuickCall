package com.quickcall.app

import android.app.Activity
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView

class CallLogAdapter(private val activity: Activity) : BaseAdapter() {

    private var items: List<CallEntry> = emptyList()
    private var contacts: ContactRepo.Loaded = ContactRepo.Loaded.EMPTY

    fun submit(list: List<CallEntry>, loaded: ContactRepo.Loaded) {
        items = list
        contacts = loaded
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(activity).inflate(R.layout.item_call, parent, false)
        val e = items[position]
        val contact = if (e.number.isBlank()) null else contacts.lookup(e.number)
        val saved = contact != null && contact.id > 0

        val title = when {
            e.number.isBlank() -> activity.getString(R.string.private_number)
            saved -> contact!!.name
            !e.cachedName.isNullOrBlank() -> e.cachedName
            else -> e.number
        }
        Avatar.bind(v.findViewById(R.id.c_initial), v.findViewById(R.id.c_photo), title ?: "", contact?.photo)
        val nameView = v.findViewById<TextView>(R.id.c_name)
        val shown = if (e.count > 1) "$title (${e.count})" else title
        nameView.text = if (Blocklist.isBlocked(activity, e.number)) "🚫 $shown" else shown
        nameView.setTextColor(
            activity.getColor(if (e.kind == CallEntry.MISSED) R.color.missed_red else R.color.text_main)
        )

        val (icon, color, label) = when (e.kind) {
            CallEntry.MISSED -> Triple(R.drawable.ic_call_missed, R.color.missed_red, R.string.t_missed)
            CallEntry.OUTGOING -> Triple(R.drawable.ic_call_made, R.color.phone_blue, R.string.t_outgoing)
            else -> Triple(R.drawable.ic_call_received, R.color.tab_on, R.string.t_incoming)
        }
        val typeIcon = v.findViewById<ImageView>(R.id.c_type)
        typeIcon.setImageResource(icon)
        typeIcon.setColorFilter(activity.getColor(color))

        val time = DateUtils.getRelativeTimeSpanString(
            e.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
        )
        val sub = StringBuilder(activity.getString(label)).append(" · ").append(time)
        if (e.kind != CallEntry.MISSED && e.duration > 0) sub.append(" · ").append(DateUtils.formatElapsedTime(e.duration))
        if (saved || !e.cachedName.isNullOrBlank()) sub.append(" · ").append(e.number)
        v.findViewById<TextView>(R.id.c_sub).text = sub

        // চাপলে নম্বরের পাতা (পুরো কল হিস্ট্রি), চেপে ধরলে মেনু (মুছে ফেলা, ব্লক…)
        v.setOnClickListener { if (e.number.isNotBlank()) ContactActivity.open(activity, e.number) }
        v.setOnLongClickListener {
            if (e.number.isNotBlank()) QuickMenu.show(activity, e.number, contact, e.ids)
            true
        }

        val phone = v.findViewById<ImageView>(R.id.c_phone)
        phone.setOnClickListener { if (e.number.isNotBlank()) Actions.run(activity, Actions.PHONE, e.number, -1L) }

        val waCall = v.findViewById<ImageView>(R.id.c_wa_call)
        val hasWa = contact?.hasWhatsApp == true
        Avatar.waButton(waCall, v.findViewById(R.id.c_wa_call_badge), hasWa)
        waCall.setOnClickListener(
            if (hasWa) View.OnClickListener {
                Actions.run(activity, Actions.WA_CALL, e.number, contact!!.waCallId ?: -1L)
            } else null
        )

        // সেভ না থাকা নম্বরে "সেভ" বাটন দেখাই
        val save = v.findViewById<ImageView>(R.id.c_save)
        save.visibility = if (!saved && e.number.isNotBlank()) View.VISIBLE else View.GONE
        save.setOnClickListener { QuickMenu.saveContact(activity, e.number) }
        return v
    }
}
