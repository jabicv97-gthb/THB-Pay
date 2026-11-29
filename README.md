# THB Pay Auto Claim — Android Studio project

This is an experimental companion Accessibility Service for the supplied THB Pay APK (`com.thb.main`). It does not modify or repackage THB Pay.

## Included
- Startup configuration for Buy/Sell, PKR minimum/maximum, one active wallet account, and allowed payment methods (Easypaisa, JazzCash, NayaPay, SadaPay).
- Highest-amount-first matching order selection.
- Attempts the visible Claim Purchase Order control, chooses the configured account in the wallet popup, and presses OK.
- Refresh/retry loop with duplicate-attempt suppression and conservative stop conditions.
- No PIN, OTP, password, payment transfer, or payment confirmation automation.

## Important test limitation
The supplied recording shows the Buy page, order cards, Claim Purchase Order controls, and Select wallet popup. It does not establish that every control exposes usable Android Accessibility nodes, nor does it show a successful claim confirmation state. The service therefore pauses if the account/OK/result cannot be identified or if the claim outcome is ambiguous. Its screen-text parsing and pull-to-refresh gesture must be validated on the actual phone before live use. The highest-first logic depends on the card's accessibility parent containing both the amount and wallet label.

## Build
Open this folder in Android Studio (JDK 17+, Android SDK Platform 35), allow Gradle sync, then Build > Build APK(s). The output is `app/build/outputs/apk/debug/app-debug.apk`.

## Install and operate
1. Install the companion app alongside THB Pay.
2. Open the companion, choose Buy/Sell, select the account once, set range and allowed payment methods.
3. Enable its Accessibility service in Android Settings.
4. Open THB Pay on the intended order list and tap START AUTO CLAIM in the companion. Return to THB Pay.
5. Keep the device unlocked. Use STOP in the companion at any time.

This project is supplied as source because this build environment has no Android SDK/Gradle installation; no installable APK has been compiled or tested here.
