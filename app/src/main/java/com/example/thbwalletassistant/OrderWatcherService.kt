package com.example.thbwalletassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.Locale

class OrderWatcherService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false
    private var lastAttempt = ""
    private var lastAttemptAt = 0L
    private var phase = "SCAN"
    private var currentAccount = ""
    private var currentOrderKey = ""
    private var failures = 0

    override fun onServiceConnected() { super.onServiceConnected(); schedule(1200) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() != "com.thb.main") return
        if (!running()) { busy=false; return }
        if (!busy) schedule(700)
    }
    override fun onInterrupt() { }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun running() = getSharedPreferences("filters", MODE_PRIVATE).getBoolean("running", false)
    private fun schedule(ms:Long) { handler.removeCallbacks(tick); handler.postDelayed(tick, ms) }
    private val tick = Runnable { if (running() && !busy) processScreen() }

    private data class Candidate(val amount:Double, val wallet:String, val key:String, val claim:AccessibilityNodeInfo)
    private fun processScreen() {
        if (!running()) return
        val root=rootInActiveWindow ?: run { schedule(1800); return }
        val all=ArrayList<AccessibilityNodeInfo>(); collect(root,all)
        val texts=all.mapNotNull{it.text?.toString() ?: it.contentDescription?.toString()}
        val joined=texts.joinToString(" | ")
        val low=joined.lowercase(Locale.ROOT)
        val prefs=getSharedPreferences("filters", MODE_PRIVATE)
        val account=prefs.getString("account","Easypaisa") ?: "Easypaisa"
        currentAccount=account

        if (phase=="ACCOUNT") {
            val walletNode=all.firstOrNull{nodeText(it).equals(account,true)}
            if(walletNode==null) { pause("Selected account '$account' is not visible in the wallet popup."); return }
            busy=true
            if(!clickNode(walletNode)) { pause("Could not safely select $account."); return }
            handler.postDelayed({
                val r=rootInActiveWindow
                val ok=findButton(r,"OK") ?: findButton(r,"Ok")
                if(ok==null) { pause("Wallet selected, but OK button was not found. Please check THB Pay."); return@postDelayed }
                if(!clickNode(ok)) { pause("Could not confirm wallet selection."); return@postDelayed }
                phase="VERIFY"; handler.postDelayed({ verifyResult() },2200)
            },700)
            return
        }
        if (phase=="VERIFY") { verifyResult(); return }
        if (low.contains("claim failed") || low.contains("something went wrong")) { pause("THB Pay reported a claim failure. Check the app before restarting."); return }
        val side=prefs.getString("side","Buy") ?: "Buy"
        if (!low.contains(if(side.equals("Buy",true)) "buy" else "sell")) { schedule(1600); return }

        val candidates=ArrayList<Candidate>()
        for(n in all) {
            val t=nodeText(n)
            if(!t.contains("claim",true) || !t.contains("purchase",true) && !t.contains("order",true)) continue
            val card=ancestorText(n,4)
            val cardLow=card.lowercase(Locale.ROOT)
            val wallet=listOf("Easypaisa","JazzCash","NayaPay","SadaPay").firstOrNull{cardLow.contains(it.lowercase(Locale.ROOT))} ?: continue
            if(!prefs.getBoolean("filter_$wallet",true)) continue
            val amount=Regex("(?:PKR\\s*)?([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*PKR",RegexOption.IGNORE_CASE)
                .find(card)?.groupValues?.getOrNull(1)?.replace(",","")?.toDoubleOrNull() ?: continue
            val min=prefs.getString("min_amount","")?.toDoubleOrNull(); val max=prefs.getString("max_amount","")?.toDoubleOrNull()
            if(min!=null && amount<min || max!=null && amount>max) continue
            val key="$side|$wallet|$amount|${card.hashCode()}"
            candidates.add(Candidate(amount,wallet,key,n))
        }
        val chosen=candidates.distinctBy{it.key}.maxByOrNull{it.amount}
        if(chosen==null) { refreshAndRetry(); return }
        val now=System.currentTimeMillis()
        if(chosen.key==lastAttempt && now-lastAttemptAt<45_000) { refreshAndRetry(); return }
        busy=true; currentOrderKey=chosen.key; lastAttempt=chosen.key; lastAttemptAt=now
        if(!clickNode(chosen.claim)) { pause("Could not safely click the selected order. Automation paused."); return }
        phase="ACCOUNT"
        handler.postDelayed({ busy=false; processScreen() },1800)
    }

    private fun verifyResult() {
        if(!running()) { busy=false; return }
        val root=rootInActiveWindow ?: run { busy=false; schedule(1500); return }
        val texts=ArrayList<AccessibilityNodeInfo>(); collect(root,texts)
        val s=texts.joinToString(" | "){nodeText(it)}.lowercase(Locale.ROOT)
        if(s.contains("claim failed") || s.contains("failed")) { pause("Claim failed or was rejected. Review THB Pay; automation paused."); return }
        if(s.contains("claim successful") || s.contains("success") || s.contains("order placed") || s.contains("order details")) {
            phase="SCAN"; busy=false; failures=0; refreshAndRetry(); return
        }
        // Do not blindly repeat a claim if the app's outcome is not explicit.
        pause("Claim result could not be verified. Automation paused to prevent duplicate claims.")
    }

    private fun refreshAndRetry() {
        if(!running()) { busy=false; return }
        phase="SCAN"; busy=true
        val root=rootInActiveWindow
        val refresh=findByWords(root,listOf("refresh","reload"))
        if(refresh!=null && clickNode(refresh)) {
            handler.postDelayed({busy=false; schedule(1800)},1800); return
        }
        // Common pull-to-refresh gesture on the visible order list.
        val dm=resources.displayMetrics
        val x=dm.widthPixels*0.52f; val y1=dm.heightPixels*0.34f; val y2=dm.heightPixels*0.72f
        val path=Path().apply{moveTo(x,y1); lineTo(x,y2)}
        val gesture=GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,80,520)).build()
        val dispatched=dispatchGesture(gesture,null,null)
        handler.postDelayed({busy=false; if(dispatched) schedule(2200) else pause("Could not refresh the order list. Automation paused.")},1800)
    }

    private fun pause(message:String) {
        getSharedPreferences("filters",MODE_PRIVATE).edit().putBoolean("running",false).apply()
        busy=false; phase="SCAN"; failures++
        Toast.makeText(this,"THB Auto Claim stopped: $message",Toast.LENGTH_LONG).show()
    }
    private fun collect(n:AccessibilityNodeInfo?,out:MutableList<AccessibilityNodeInfo>) { if(n==null)return; out.add(n); for(i in 0 until n.childCount) collect(n.getChild(i),out) }
    private fun nodeText(n:AccessibilityNodeInfo)=listOfNotNull(n.text?.toString(),n.contentDescription?.toString()).joinToString(" ").trim()
    private fun ancestorText(n:AccessibilityNodeInfo,levels:Int):String { var cur=n; var best=nodeText(cur); repeat(levels){val p=cur.parent?:return best; cur=p; val t=treeText(cur); if(t.length>best.length) best=t}; return best }
    private fun treeText(n:AccessibilityNodeInfo):String { val a=ArrayList<AccessibilityNodeInfo>(); collect(n,a); return a.joinToString(" "){nodeText(it)} }
    private fun findButton(root:AccessibilityNodeInfo?,label:String):AccessibilityNodeInfo? { val a=ArrayList<AccessibilityNodeInfo>(); collect(root,a); return a.firstOrNull{nodeText(it).equals(label,true)} }
    private fun findByWords(root:AccessibilityNodeInfo?,words:List<String>):AccessibilityNodeInfo? { val a=ArrayList<AccessibilityNodeInfo>(); collect(root,a); return a.firstOrNull{n->words.any{nodeText(n).contains(it,true)} && n.isClickable} }
    private fun clickNode(n:AccessibilityNodeInfo):Boolean { var cur:AccessibilityNodeInfo?=n; repeat(6){if(cur==null)return false; if(cur!!.isClickable)return cur!!.performAction(AccessibilityNodeInfo.ACTION_CLICK); cur=cur!!.parent}; return false }
}
