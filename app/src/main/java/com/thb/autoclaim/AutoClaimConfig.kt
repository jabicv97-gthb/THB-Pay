package com.thb.autoclaim

import android.content.Context

data class ClaimSettings(
    val isRunning: Boolean,
    val rangeTab: String,
    val minAmount: Double,
    val maxAmount: Double,
    val activeWallet: String,
    val autoSelectAccount: Boolean,
    val continuousLoop: Boolean
)

object AutoClaimConfig {
    private const val PREFS_NAME = "thb_auto_claim_prefs"

    private const val KEY_RUNNING = "is_running"
    private const val KEY_RANGE_TAB = "range_tab"
    private const val KEY_MIN_AMOUNT = "min_amount"
    private const val KEY_MAX_AMOUNT = "max_amount"
    private const val KEY_WALLET = "active_wallet"
    private const val KEY_AUTO_SELECT_ACCOUNT = "auto_select_account"
    private const val KEY_CONTINUOUS_LOOP = "continuous_loop"
    private const val KEY_LAST_STATUS = "last_status"

    val RANGE_TABS = listOf(
        "100 - 500",
        "501 - 2K",
        "2K - 5K",
        "5K - 10K",
        "10K - 25K",
        "25K - 50K"
    )

    val WALLET_ACCOUNTS = listOf(
        "jazzcash",
        "easypaisa",
        "nayapay",
        "sadapay",
        "opay",
        "upaisa",
        "digitt"
    )

    fun saveSettings(
        context: Context,
        rangeTab: String,
        minAmount: Double,
        maxAmount: Double,
        activeWallet: String,
        autoSelectAccount: Boolean,
        continuousLoop: Boolean
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_RANGE_TAB, rangeTab)
            .putFloat(KEY_MIN_AMOUNT, minAmount.toFloat())
            .putFloat(KEY_MAX_AMOUNT, maxAmount.toFloat())
            .putString(KEY_WALLET, activeWallet)
            .putBoolean(KEY_AUTO_SELECT_ACCOUNT, autoSelectAccount)
            .putBoolean(KEY_CONTINUOUS_LOOP, continuousLoop)
            .apply()
    }

    fun setRunning(context: Context, running: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RUNNING, running)
            .apply()
    }

    fun isRunning(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_RUNNING, false)
    }

    fun loadSettings(context: Context): ClaimSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ClaimSettings(
            isRunning = prefs.getBoolean(KEY_RUNNING, false),
            rangeTab = prefs.getString(KEY_RANGE_TAB, "100 - 500") ?: "100 - 500",
            minAmount = prefs.getFloat(KEY_MIN_AMOUNT, 100f).toDouble(),
            maxAmount = prefs.getFloat(KEY_MAX_AMOUNT, 50000f).toDouble(),
            activeWallet = prefs.getString(KEY_WALLET, "jazzcash") ?: "jazzcash",
            autoSelectAccount = prefs.getBoolean(KEY_AUTO_SELECT_ACCOUNT, true),
            continuousLoop = prefs.getBoolean(KEY_CONTINUOUS_LOOP, true)
        )
    }

    fun updateStatus(context: Context, status: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_STATUS, status)
            .apply()
    }

    fun getStatus(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_STATUS, "Idle") ?: "Idle"
    }
}
