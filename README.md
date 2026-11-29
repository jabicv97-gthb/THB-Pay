# THB Pay Auto Claim (v2.0)

Automated Android Accessibility companion for THB Pay (`com.thb.main`).

## Automated Loop Flow
1. **Configure at Startup:** Choose the THB Pay range tab (`100 - 500`, `501 - 2K`, `2K - 5K`, `5K - 10K`, `10K - 25K`, `25K - 50K`), enter custom **Min PKR** and **Max PKR** limits, and pick your **Active Wallet Account** (`jazzcash`, `easypaisa`, `nayapay`, `sadapay`, `opay`, `upaisa`, `digitt`).
2. **Refresh Page:** Taps the configured range tab (or performs a pull-to-refresh gesture) to load fresh orders.
3. **Highest-Order Priority Selection:** Scans visible order cards matching your active wallet and PKR range, picks the **highest PKR amount first**, and clicks **Claim purchase order**.
4. **Wallet Selection & Auto-OK:** Automatically taps your active wallet in the **Select wallet** popup (or waits for you to tap an account if **Auto-tap selected wallet** is toggled OFF), then automatically clicks **OK** / **Confirm** and dismisses any **Claim failed -> Done** dialogs.
5. **Continuous Repeat:** Refreshes the page again and repeats the cycle automatically until you tap **STOP AUTO CLAIM**.
