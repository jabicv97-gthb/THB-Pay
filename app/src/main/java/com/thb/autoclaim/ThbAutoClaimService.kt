package com.thb.autoclaim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThbAutoClaimService : AccessibilityService() {

    private enum class LoopState {
        REFRESH_PAGE,
        WAIT_FOR_REFRESH,
        SCAN_AND_CLAIM_HIGHEST,
        HANDLE_WALLET_POPUP,
        CONFIRM_OK_OR_DONE,
        COOLDOWN_BEFORE_REPEAT
    }

    private data class OrderCandidate(
        val amount: Double,
        val wallet: String,
        val claimButtonNode: AccessibilityNodeInfo
    )

    private val handler = Handler(Looper.getMainLooper())
    private var state = LoopState.REFRESH_PAGE
    private var isLoopScheduled = false
    private var lastClaimedAmount: Double = -1.0
    private var lastClaimTimestamp: Long = 0L

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (!AutoClaimConfig.isRunning(this@ThbAutoClaimService)) {
                state = LoopState.REFRESH_PAGE
                isLoopScheduled = false
                return
            }

            try {
                executeStateStep()
            } catch (e: Exception) {
                AutoClaimConfig.updateStatus(this@ThbAutoClaimService, "Error: ${e.message}")
            }

            val delayMs = when (state) {
                LoopState.WAIT_FOR_REFRESH -> 1200L
                LoopState.HANDLE_WALLET_POPUP -> 550L
                LoopState.CONFIRM_OK_OR_DONE -> 550L
                LoopState.COOLDOWN_BEFORE_REPEAT -> 900L
                else -> 650L
            }
            handler.postDelayed(this, delayMs)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        startLoopIfNeeded()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (AutoClaimConfig.isRunning(this)) {
            startLoopIfNeeded()
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(loopRunnable)
        isLoopScheduled = false
    }

    private fun startLoopIfNeeded() {
        if (!isLoopScheduled) {
            isLoopScheduled = true
            state = LoopState.REFRESH_PAGE
            handler.post(loopRunnable)
        }
    }

    private fun executeStateStep() {
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != "com.thb.main") {
            return
        }

        val settings = AutoClaimConfig.loadSettings(this)

        // 1. Handle any "Claim failed" / "Done" popup immediately at any stage
        val doneBtn = findClickableNodeByExactText(root, listOf("Done"))
        if (doneBtn != null) {
            clickNodeOrBounds(doneBtn)
            AutoClaimConfig.updateStatus(this, "Dismissed Claim failed dialog -> Refreshing...")
            state = LoopState.REFRESH_PAGE
            return
        }

        // 2. Handle "Select wallet" bottom sheet if open
        if (hasNodeWithText(root, "Select wallet")) {
            state = LoopState.HANDLE_WALLET_POPUP
        }

        when (state) {
            LoopState.REFRESH_PAGE -> {
                // Ensure Buy tab and PKR are active, then select configured range tab or pull-to-refresh
                val buyTab = findClickableNodeByExactText(root, listOf("Buy"))
                if (buyTab != null && !buyTab.isSelected) {
                    clickNodeOrBounds(buyTab)
                }

                val rangeTabNode = findClickableNodeByExactText(root, listOf(settings.rangeTab))
                if (rangeTabNode != null) {
                    clickNodeOrBounds(rangeTabNode)
                    AutoClaimConfig.updateStatus(this, "Refreshed tab [${settings.rangeTab}]")
                    state = LoopState.WAIT_FOR_REFRESH
                } else {
                    performPullToRefreshGesture()
                    AutoClaimConfig.updateStatus(this, "Pulled to refresh order list")
                    state = LoopState.WAIT_FOR_REFRESH
                }
            }

            LoopState.WAIT_FOR_REFRESH -> {
                state = LoopState.SCAN_AND_CLAIM_HIGHEST
            }

            LoopState.SCAN_AND_CLAIM_HIGHEST -> {
                val candidates = collectMatchingOrders(root, settings)
                if (candidates.isEmpty()) {
                    AutoClaimConfig.updateStatus(
                        this,
                        "No ${settings.activeWallet} orders in ${settings.minAmount.toInt()}-${settings.maxAmount.toInt()} PKR. Refreshing..."
                    )
                    state = LoopState.REFRESH_PAGE
                    return
                }

                // Highest amount first priority within configured range
                val bestOrder = candidates.maxByOrNull { it.amount } ?: return

                // Prevent rapid double-clicking the exact same failed order within 2.5 seconds
                val now = System.currentTimeMillis()
                if (bestOrder.amount == lastClaimedAmount && (now - lastClaimTimestamp) < 2500L && candidates.size > 1) {
                    val secondBest = candidates.filter { it.amount != lastClaimedAmount }.maxByOrNull { it.amount }
                    if (secondBest != null) {
                        claimCandidate(secondBest)
                        return
                    }
                }

                claimCandidate(bestOrder)
            }

            LoopState.HANDLE_WALLET_POPUP -> {
                // Check if an "OK" / "Confirm" button is already visible after user or service selected wallet
                val okButton = findClickableNodeByExactText(root, listOf("OK", "Ok", "Confirm"))
                if (okButton != null) {
                    clickNodeOrBounds(okButton)
                    AutoClaimConfig.updateStatus(this, "Clicked OK automatically!")
                    state = LoopState.COOLDOWN_BEFORE_REPEAT
                    return
                }

                if (settings.autoSelectAccount) {
                    val walletRow = findWalletRowInPopup(root, settings.activeWallet)
                    if (walletRow != null) {
                        clickNodeOrBounds(walletRow)
                        AutoClaimConfig.updateStatus(this, "Selected active wallet [${settings.activeWallet}]")
                        state = LoopState.CONFIRM_OK_OR_DONE
                    } else {
                        AutoClaimConfig.updateStatus(
                            this,
                            "Wallet [${settings.activeWallet}] not active/installed in popup."
                        )
                    }
                } else {
                    // User manually taps active account; service waits and clicks OK as soon as it appears
                    AutoClaimConfig.updateStatus(
                        this,
                        "Waiting for you to tap active account... will auto-click OK"
                    )
                }
            }

            LoopState.CONFIRM_OK_OR_DONE -> {
                val okButton = findClickableNodeByExactText(root, listOf("OK", "Ok", "Confirm"))
                if (okButton != null) {
                    clickNodeOrBounds(okButton)
                    AutoClaimConfig.updateStatus(this, "Confirmed OK -> Preparing next refresh cycle")
                    state = LoopState.COOLDOWN_BEFORE_REPEAT
                } else if (!hasNodeWithText(root, "Select wallet")) {
                    // Popup already closed after wallet click
                    AutoClaimConfig.updateStatus(this, "Wallet confirmed -> Refreshing next cycle")
                    state = LoopState.COOLDOWN_BEFORE_REPEAT
                }
            }

            LoopState.COOLDOWN_BEFORE_REPEAT -> {
                if (settings.continuousLoop) {
                    state = LoopState.REFRESH_PAGE
                } else {
                    AutoClaimConfig.setRunning(this, false)
                    AutoClaimConfig.updateStatus(this, "Single cycle completed. Stopped.")
                }
            }
        }
    }

    private fun claimCandidate(candidate: OrderCandidate) {
        lastClaimedAmount = candidate.amount
        lastClaimTimestamp = System.currentTimeMillis()
        clickNodeOrBounds(candidate.claimButtonNode)
        AutoClaimConfig.updateStatus(
            this,
            "Claiming highest match: ${candidate.amount.toInt()} PKR (${candidate.wallet})"
        )
        state = LoopState.HANDLE_WALLET_POPUP
    }

    private fun collectMatchingOrders(
        root: AccessibilityNodeInfo,
        settings: ClaimSettings
    ): List<OrderCandidate> {
        val claimButtons = mutableListOf<AccessibilityNodeInfo>()
        collectNodesByText(root, "Claim purchase order", claimButtons)

        val results = mutableListOf<OrderCandidate>()
        val targetWallet = settings.activeWallet.lowercase()

        for (btn in claimButtons) {
            val cardNode = findCardContainer(btn) ?: continue
            val cardTexts = mutableListOf<String>()
            extractAllTexts(cardNode, cardTexts)

            val fullCardText = cardTexts.joinToString(" ").lowercase()

            // Verify wallet matches user's selected active account (e.g., jazzcash, easypaisa)
            if (!fullCardText.contains(targetWallet)) continue

            // Extract PKR amount (e.g., "49999.00 PKR" or "500.00 PKR")
            val amount = extractPkrAmount(cardTexts) ?: continue

            if (amount in settings.minAmount..settings.maxAmount) {
                results.add(OrderCandidate(amount = amount, wallet = targetWallet, claimButtonNode = btn))
            }
        }
        return results
    }

    private fun findCardContainer(claimButton: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = claimButton.parent
        var depth = 0
        while (current != null && depth < 6) {
            val texts = mutableListOf<String>()
            extractAllTexts(current, texts)
            val joined = texts.joinToString(" ")
            val claimCount = texts.count { it.equals("Claim purchase order", ignoreCase = true) }
            if (joined.contains("PKR", ignoreCase = true) && claimCount == 1) {
                return current
            }
            current = current.parent
            depth++
        }
        return null
    }

    private fun extractPkrAmount(texts: List<String>): Double? {
        val regex = Regex("""(\d+(?:\.\d+)?)\s*PKR""", RegexOption.IGNORE_CASE)
        for (t in texts) {
            // Skip reward line like "+849.98 PKR"
            if (t.trim().startsWith("+")) continue
            val match = regex.find(t)
            if (match != null) {
                return match.groupValues[1].toDoubleOrNull()
            }
        }
        return null
    }

    private fun findWalletRowInPopup(root: AccessibilityNodeInfo, targetWallet: String): AccessibilityNodeInfo? {
        val matches = mutableListOf<AccessibilityNodeInfo>()
        collectNodesByText(root, targetWallet, matches)
        for (node in matches) {
            var row: AccessibilityNodeInfo? = node
            var depth = 0
            while (row != null && depth < 5) {
                val rowTexts = mutableListOf<String>()
                extractAllTexts(row, rowTexts)
                val joined = rowTexts.joinToString(" ").lowercase()
                if (joined.contains(targetWallet.lowercase())) {
                    // Skip rows explicitly marked "Not installed"
                    if (joined.contains("not installed")) {
                        break
                    }
                    if (row.isClickable) return row
                }
                row = row.parent
                depth++
            }
        }
        return null
    }

    private fun findClickableNodeByExactText(
        root: AccessibilityNodeInfo,
        targets: List<String>
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            if (targets.any { it.equals(text, ignoreCase = true) || it.equals(desc, ignoreCase = true) }) {
                var clickable: AccessibilityNodeInfo? = node
                var depth = 0
                while (clickable != null && depth < 4) {
                    if (clickable.isClickable) return clickable
                    clickable = clickable.parent
                    depth++
                }
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun collectNodesByText(
        node: AccessibilityNodeInfo,
        query: String,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        if (text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectNodesByText(it, query, out) }
        }
    }

    private fun extractAllTexts(node: AccessibilityNodeInfo, out: MutableList<String>) {
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { extractAllTexts(it, out) }
        }
    }

    private fun hasNodeWithText(root: AccessibilityNodeInfo, query: String): Boolean {
        val list = mutableListOf<AccessibilityNodeInfo>()
        collectNodesByText(root, query, list)
        return list.isNotEmpty()
    }

    private fun clickNodeOrBounds(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return false

        val path = Path().apply {
            moveTo(rect.exactCenterX(), rect.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun performPullToRefreshGesture() {
        val displayMetrics = resources.displayMetrics
        val x = displayMetrics.widthPixels * 0.5f
        val startY = displayMetrics.heightPixels * 0.35f
        val endY = displayMetrics.heightPixels * 0.72f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        dispatchGesture(gesture, null, null)
    }
}
