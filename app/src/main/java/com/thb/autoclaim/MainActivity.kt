package com.thb.autoclaim

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvServiceStatus: TextView
    private lateinit var spinnerRangeTab: Spinner
    private lateinit var etMinAmount: EditText
    private lateinit var etMaxAmount: EditText
    private lateinit var spinnerWalletAccount: Spinner
    private lateinit var switchAutoSelectAccount: Switch
    private lateinit var switchContinuousLoop: Switch
    private lateinit var tvLiveLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvServiceStatus = findViewById(R.id.tvServiceStatus)
        spinnerRangeTab = findViewById(R.id.spinnerRangeTab)
        etMinAmount = findViewById(R.id.etMinAmount)
        etMaxAmount = findViewById(R.id.etMaxAmount)
        spinnerWalletAccount = findViewById(R.id.spinnerWalletAccount)
        switchAutoSelectAccount = findViewById(R.id.switchAutoSelectAccount)
        switchContinuousLoop = findViewById(R.id.switchContinuousLoop)
        tvLiveLog = findViewById(R.id.tvLiveLog)

        val tabAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            AutoClaimConfig.RANGE_TABS
        )
        spinnerRangeTab.adapter = tabAdapter

        val walletAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            AutoClaimConfig.WALLET_ACCOUNTS
        )
        spinnerWalletAccount.adapter = walletAdapter

        val saved = AutoClaimConfig.loadSettings(this)
        val tabIndex = AutoClaimConfig.RANGE_TABS.indexOf(saved.rangeTab)
        if (tabIndex >= 0) spinnerRangeTab.setSelection(tabIndex)

        val walletIndex = AutoClaimConfig.WALLET_ACCOUNTS.indexOf(saved.activeWallet)
        if (walletIndex >= 0) spinnerWalletAccount.setSelection(walletIndex)

        etMinAmount.setText(saved.minAmount.toInt().toString())
        etMaxAmount.setText(saved.maxAmount.toInt().toString())
        switchAutoSelectAccount.isChecked = saved.autoSelectAccount
        switchContinuousLoop.isChecked = saved.continuousLoop

        findViewById<Button>(R.id.btnEnableAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnStartAutoClaim).setOnClickListener {
            if (!isAccessibilityServiceEnabled()) {
                Toast.makeText(
                    this,
                    "Please enable THB Pay Auto Claim Service in Accessibility Settings first.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }

            val minVal = etMinAmount.text.toString().toDoubleOrNull() ?: 100.0
            val maxVal = etMaxAmount.text.toString().toDoubleOrNull() ?: 50000.0
            if (minVal > maxVal) {
                Toast.makeText(this, "Min PKR cannot be greater than Max PKR.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val selectedTab = spinnerRangeTab.selectedItem.toString()
            val selectedWallet = spinnerWalletAccount.selectedItem.toString()

            AutoClaimConfig.saveSettings(
                context = this,
                rangeTab = selectedTab,
                minAmount = minVal,
                maxAmount = maxVal,
                activeWallet = selectedWallet,
                autoSelectAccount = switchAutoSelectAccount.isChecked,
                continuousLoop = switchContinuousLoop.isChecked
            )
            AutoClaimConfig.setRunning(this, true)
            AutoClaimConfig.updateStatus(
                this,
                "Running: Tab [$selectedTab], Range [$minVal - $maxVal PKR], Wallet [$selectedWallet]"
            )
            refreshUiState()

            val launchIntent = packageManager.getLaunchIntentForPackage("com.thb.main")
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(
                    this,
                    "THB Pay (com.thb.main) not found. Open THB Pay manually now.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        findViewById<Button>(R.id.btnStopAutoClaim).setOnClickListener {
            AutoClaimConfig.setRunning(this, false)
            AutoClaimConfig.updateStatus(this, "Stopped by user.")
            refreshUiState()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUiState()
    }

    private fun refreshUiState() {
        val enabled = isAccessibilityServiceEnabled()
        tvServiceStatus.text = if (enabled) {
            "Accessibility Service: ON"
        } else {
            "Accessibility Service: OFF (Tap button below to enable)"
        }
        tvLiveLog.text = "Status: ${AutoClaimConfig.getStatus(this)}"
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabledServices.any {
            it.resolveInfo.serviceInfo.packageName == packageName &&
                it.resolveInfo.serviceInfo.name == ThbAutoClaimService::class.java.name
        }
    }
}
