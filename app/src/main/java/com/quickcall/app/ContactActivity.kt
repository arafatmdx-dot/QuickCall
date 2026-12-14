package com.quickcall.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** কন্টাক্ট বা নম্বরে চাপলে এই পাতা: ছবি, কল/WhatsApp/SMS বাটন, ব্লক, আর পুরো কল হিস্ট্রি */
class ContactActivity : Activity(), QuickMenu.Host {

    companion object {
        private const val EXTRA_NUMBER = "number"

        fun open(activity: Activity, number: String) {
            if (number.isBlank()) return
            activity.startActivity(Intent(activity, ContactActivity::class.java).putExtra(EXTRA_NUMBER, number))
        }
    }

    private lateinit var number: String
    private lateinit var header: View
    private lateinit var list: ListView
    private val adapter = HistoryAdapter()
    private var contact: Contact? = null
    private var sig = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val n = intent.getStringExtra(EXTRA_NUMBER)
        if (n.isNullOrBlank()) {
            finish()
            return
        }
        number = n
        sig = Prefs.signature(this)
        setContentView(R.layout.activity_contact)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        list = findViewById(R.id.history_list)
        header = layoutInflater.inflate(R.layout.contact_header, list, false)
        list.addHeaderView(header, null, false)
        list.adapter = adapter
        // হিস্ট্রির কোনো কল চেপে ধরলে মেনু (এই কলটা মুছুন ইত্যাদি)
        list.setOnItemLongClickListener { _, _, position, _ ->
            val i = position - list.headerViewsCount
            if (i in 0 until adapter.count) QuickMenu.show(this, number, contact, adapter.entry(i).ids)
            true
        }

        bind(ContactRepo.cache.lookup(number), emptyList())
    }

    override fun onResume() {
        super.onResume()
        if (sig != Prefs.signature(this)) {
            recreate()
            return
        }
        load()
    }

    override fun reload() = load()

    private fun load() {
        Thread {
            val loaded = ContactRepo.loadAll(applicationContext)
            val hist = CallLogRepo.loadFor(applicationContext, number)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) bind(loaded.lookup(number), hist)
            }
        }.start()
    }

    private fun simCall() = Actions.run(this, Actions.PHONE, number, -1L)

    private fun waCall() = Actions.run(this, Actions.WA_CALL, number, contact?.waCallId ?: -1L)

    private fun bind(c: Contact?, hist: List<CallEntry>) {
        contact = c
        val saved = c != null && c.id > 0
        val wa = c?.hasWhatsApp == true
        val cachedName = hist.firstOrNull { !it.cachedName.isNullOrBlank() }?.cachedName
        val name: String = when {
            c != null && saved -> c.name
            !cachedName.isNullOrBlank() -> cachedName
            else -> number
        }

        findViewById<TextView>(R.id.top_title).text = name
        Avatar.bind(header.findViewById(R.id.h_initial), header.findViewById(R.id.h_photo), name, c?.photo)
        Avatar.callBadge(header.findViewById(R.id.h_avatar_call), wa)
        header.findViewById<View>(R.id.h_avatar).setOnClickListener { if (wa) waCall() else simCall() }

        header.findViewById<TextView>(R.id.h_name).text = name
        val numView = header.findViewById<TextView>(R.id.h_number)
        numView.text = number
        numView.visibility = if (name == number) View.GONE else View.VISIBLE

        val blocked = Blocklist.isBlocked(this, number)
        header.findViewById<View>(R.id.h_blocked).visibility = if (blocked) View.VISIBLE else View.GONE

        // প্রথম সারি: কল, WhatsApp কল, WhatsApp মেসেজ, SMS
        val a1 = header.findViewById<LinearLayout>(R.id.h_actions)
        a1.removeAllViews()
        action(a1, R.drawable.ic_phone, R.drawable.btn_phone_bg, R.string.a_call) { simCall() }
        action(a1, R.drawable.ic_phone, R.drawable.btn_wa_bg, R.string.a_wa_call, enabled = wa) { waCall() }
        action(a1, R.drawable.ic_chat, R.drawable.btn_wa_bg, R.string.a_wa_msg) {
            Actions.run(this, Actions.WA_CHAT, number, contact?.waChatId ?: -1L)
        }
        action(a1, R.drawable.ic_sms, R.drawable.btn_phone_bg, R.string.a_sms) { QuickMenu.sms(this, number) }

        // দ্বিতীয় সারি: সেভ/এডিট, ব্লক, আরও
        val a2 = header.findViewById<LinearLayout>(R.id.h_actions2)
        a2.removeAllViews()
        val blue = getColor(R.color.phone_blue)
        val red = getColor(R.color.missed_red)
        if (c != null && saved) {
            action(a2, R.drawable.ic_edit, R.drawable.avatar_bg, R.string.a_edit, tint = blue) {
                QuickMenu.editContact(this, c.id)
            }
        } else {
            action(a2, R.drawable.ic_person_add, R.drawable.avatar_bg, R.string.a_save, tint = blue) {
                QuickMenu.saveContact(this, number)
            }
        }
        action(a2, R.drawable.ic_block, R.drawable.avatar_bg, if (blocked) R.string.unblock else R.string.block, tint = red) {
            Blocklist.toggle(this, number)
            load()
        }
        action(a2, R.drawable.ic_more, R.drawable.avatar_bg, R.string.a_more, tint = blue) {
            QuickMenu.show(this, number, contact)
        }

        val empty = header.findViewById<TextView>(R.id.h_empty)
        empty.text = getString(if (CallLogRepo.hasPermission(this)) R.string.no_history else R.string.need_call_log)
        empty.visibility = if (hist.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(hist)
    }

    /** গোল বোতাম + নিচে ছোট লেখা */
    private fun action(
        parent: LinearLayout,
        icon: Int,
        bg: Int,
        label: Int,
        enabled: Boolean = true,
        tint: Int? = null,
        onClick: () -> Unit,
    ) {
        val dp = resources.displayMetrics.density
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.layoutParams = LinearLayout.LayoutParams((80 * dp).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)

        val img = ImageView(this)
        img.setImageResource(icon)
        img.setBackgroundResource(bg)
        val pad = (13 * dp).toInt()
        img.setPadding(pad, pad, pad, pad)
        img.elevation = 2 * dp
        img.layoutParams = LinearLayout.LayoutParams((52 * dp).toInt(), (52 * dp).toInt())
        if (tint != null) img.setColorFilter(tint)
        img.contentDescription = getString(label)

        val tv = TextView(this)
        tv.text = getString(label)
        tv.textSize = 12f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(getColor(R.color.text_sub))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = (6 * dp).toInt()
        tv.layoutParams = lp

        box.addView(img)
        box.addView(tv)
        if (enabled) {
            img.setOnClickListener { onClick() }
            box.setOnClickListener { onClick() }
        } else {
            box.alpha = 0.35f
        }
        parent.addView(box)
    }

    private inner class HistoryAdapter : BaseAdapter() {
        private var items: List<CallEntry> = emptyList()

        fun submit(l: List<CallEntry>) {
            items = l
            notifyDataSetChanged()
        }

        fun entry(i: Int) = items[i]

        override fun getCount() = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: layoutInflater.inflate(R.layout.item_history, parent, false)
            val e = items[position]
            val icon: Int
            val color: Int
            val label: Int
            when (e.kind) {
                CallEntry.MISSED -> {
                    icon = R.drawable.ic_call_missed; color = R.color.missed_red; label = R.string.t_missed
                }
                CallEntry.OUTGOING -> {
                    icon = R.drawable.ic_call_made; color = R.color.phone_blue; label = R.string.t_outgoing
                }
                else -> {
                    icon = R.drawable.ic_call_received; color = R.color.tab_on; label = R.string.t_incoming
                }
            }
            val type = v.findViewById<ImageView>(R.id.hi_type)
            type.setImageResource(icon)
            type.setColorFilter(getColor(color))

            val kind = v.findViewById<TextView>(R.id.hi_kind)
            kind.text = getString(label)
            kind.setTextColor(getColor(if (e.kind == CallEntry.MISSED) R.color.missed_red else R.color.text_main))

            v.findViewById<TextView>(R.id.hi_time).text = DateUtils.formatDateTime(
                this@ContactActivity, e.date,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
            )
            v.findViewById<TextView>(R.id.hi_dur).text =
                if (e.kind != CallEntry.MISSED && e.duration > 0) DateUtils.formatElapsedTime(e.duration) else ""
            return v
        }
    }
}
