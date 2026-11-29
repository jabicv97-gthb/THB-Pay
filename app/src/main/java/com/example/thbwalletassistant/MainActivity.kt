package com.example.thbwalletassistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val wallets = listOf("Easypaisa", "JazzCash", "NayaPay", "SadaPay")
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var min: EditText
    private lateinit var max: EditText
    private lateinit var account: Spinner
    private lateinit var side: Spinner
    private lateinit var checks: Map<String, CheckBox>
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("filters", Context.MODE_PRIVATE)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 24, 32, 24) }
        page.addView(TextView(this).apply { text = "THB Pay Auto Claim"; textSize = 25f; gravity = Gravity.CENTER })
        page.addView(TextView(this).apply { text = "Set your order limits and the wallet account THB Pay should select in its popup."; textSize = 14f; setPadding(0,12,0,16) })
        page.addView(label("Order type"))
        side = Spinner(this).apply { adapter = adapterOf(listOf("Buy", "Sell")); setSelection(if (prefs.getString("side","Buy")=="Sell") 1 else 0) }
        page.addView(side)
        page.addView(label("Active account (selected automatically in THB Pay)"))
        account = Spinner(this).apply { adapter = adapterOf(wallets); setSelection(wallets.indexOf(prefs.getString("account","Easypaisa")).coerceAtLeast(0)) }
        page.addView(account)
        page.addView(label("Order amount range (PKR)"))
        min = EditText(this).apply { hint="Minimum PKR"; inputType=2; setText(prefs.getString("min_amount","")) }
        max = EditText(this).apply { hint="Maximum PKR"; inputType=2; setText(prefs.getString("max_amount","")) }
        page.addView(min); page.addView(max)
        page.addView(label("Allowed payment methods"))
        val map = linkedMapOf<String,CheckBox>()
        wallets.forEach { w ->
            val cb=CheckBox(this).apply { text=w; isChecked=prefs.getBoolean("filter_$w", true) }
            map[w]=cb; page.addView(cb)
        }
        checks=map
        page.addView(TextView(this).apply { text="Order priority: highest eligible amount first"; textSize=15f; setPadding(0,12,0,12) })
        val save=Button(this).apply { text="Save settings"; setOnClickListener { saveSettings(); toast("Settings saved") } }
        page.addView(save)
        page.addView(Button(this).apply { text="Enable Accessibility Service"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
        page.addView(Button(this).apply { text="START AUTO CLAIM"; setOnClickListener {
            if (!valid()) return@setOnClickListener
            saveSettings(); prefs.edit().putBoolean("running",true).apply()
            status.text="RUNNING — return to THB Pay. Highest matching order will be attempted first."
            toast("Automation started")
        } })
        page.addView(Button(this).apply { text="STOP"; setOnClickListener { prefs.edit().putBoolean("running",false).apply(); status.text="STOPPED"; toast("Automation stopped") } })
        status=TextView(this).apply { text=if(prefs.getBoolean("running",false)) "RUNNING" else "STOPPED"; textSize=16f; setPadding(0,16,0,8) }
        page.addView(status)
        page.addView(TextView(this).apply {
            text="Safety: this tool only claims matching orders and selects the chosen wallet. It does not transfer money or enter PINs/OTPs. Keep the phone unlocked and THB Pay open. If screen labels are inaccessible or a result is unclear, automation pauses instead of guessing."
            textSize=12f; setPadding(0,12,0,0)
        })
        val scroll=ScrollView(this); scroll.addView(page); setContentView(scroll)
    }
    private fun adapterOf(items: List<String>) = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
    private fun label(s:String)=TextView(this).apply { text=s; textSize=16f; setPadding(0,14,0,4) }
    private fun valid():Boolean {
        val a=min.text.toString().toDoubleOrNull(); val b=max.text.toString().toDoubleOrNull()
        if(min.text.isNotBlank() && a==null || max.text.isNotBlank() && b==null || a!=null && b!=null && a>b) { toast("Enter a valid minimum and maximum range"); return false }
        if(checks.values.none{it.isChecked}) { toast("Select at least one allowed payment method"); return false }
        return true
    }
    private fun saveSettings() {
        val e=prefs.edit().putString("min_amount",min.text.toString()).putString("max_amount",max.text.toString())
            .putString("account",account.selectedItem.toString()).putString("side",side.selectedItem.toString())
        checks.forEach{(k,v)->e.putBoolean("filter_$k",v.isChecked)}; e.apply()
    }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
}
