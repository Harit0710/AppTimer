package com.harit.instatimer

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Searchable list of installed apps with a checkbox each; ticking one starts tracking it. */
class AppPickerActivity : Activity() {

    private var all: List<Apps.AppInfo> = emptyList()
    private var shown: List<Apps.AppInfo> = emptyList()
    private val selected = HashSet<String>()
    private val iconCache = HashMap<String, Drawable?>()
    private lateinit var status: TextView
    private val pickerAdapter = PickerAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        selected.addAll(Store.tracked(this))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(20), dp(20), dp(20), 0)
        }
        root.addView(tv("Choose apps to track", 24f, bold = true))
        root.addView(tv("Each ticked app gets its own timer, limit and chart.", 13f, Ui.MUTED).apply {
            setPadding(0, dp(2), 0, dp(14))
        })

        val search = EditText(this).apply {
            hint = "Search apps"
            setHintTextColor(Ui.MUTED)
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Ui.CARD) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter(s?.toString() ?: "")
            })
        }
        root.addView(search, block(10))

        status = tv("Loading your apps…", 14f, Ui.MUTED).apply { setPadding(dp(4), dp(8), 0, dp(8)) }
        root.addView(status)

        val list = ListView(this).apply {
            divider = null
            setAdapter(pickerAdapter)
            setOnItemClickListener { _, _, pos, _ -> toggle(shown[pos].pkg) }
        }
        root.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(pill("Done", Ui.ACCENT, 16f).apply { setOnClickListener { finish() } },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
                topMargin = dp(10); bottomMargin = dp(20)
            })
        setContentView(root)

        Thread {
            val apps = Apps.launchable(this)
            runOnUiThread {
                // Ticked apps first, then everything else alphabetically.
                all = apps.sortedBy { if (selected.contains(it.pkg)) 0 else 1 }
                filter(search.text.toString())
            }
        }.start()
    }

    private fun filter(q: String) {
        val query = q.trim().lowercase()
        shown = if (query.isEmpty()) all else all.filter { it.label.lowercase().contains(query) }
        status.text = if (all.isEmpty()) "Loading your apps…" else "${selected.size} selected"
        pickerAdapter.notifyDataSetChanged()
    }

    private fun toggle(pkg: String) {
        val on = !selected.contains(pkg)
        if (on) selected.add(pkg) else selected.remove(pkg)
        Store.setTracked(this, pkg, on)
        status.text = "${selected.size} selected"
        pickerAdapter.notifyDataSetChanged()
    }

    private inner class PickerAdapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@AppPickerActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(10), dp(6), dp(10))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(14) })
                addView(tv("", 15f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(CheckBox(context).apply { isClickable = false; isFocusable = false })
            }
            val app = shown[position]
            (row.getChildAt(0) as ImageView).setImageDrawable(
                iconCache.getOrPut(app.pkg) { Apps.icon(this@AppPickerActivity, app.pkg) }
            )
            (row.getChildAt(1) as TextView).text = app.label
            (row.getChildAt(2) as CheckBox).isChecked = selected.contains(app.pkg)
            return row
        }
    }
}
