package com.jarvis.app
import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

object Agent {
  @Volatile var pending: (() -> String)? = null
  private const val SYS = "तुम Android phone control agent हो। स्क्रीन की list मिलेगी: id|text|flags(c=clickable e=editable s=scrollable)|x,y। लक्ष्य पूरा करने का सिर्फ़ अगला एक step JSON में दो: {\"say\":\"छोटा Hinglish वाक्य\",\"action\":\"tap|type|scroll|back|home|enter|wait|done|confirm|longpress|system|url|tapxy|drag\",\"id\":number,\"text\":\"...\"}। 'say' हमेशा पहले लिखो। send, post, pay, delete, order जैसे आख़िरी step से पहले action=confirm दो और say में यूज़र से पूछो (अगर लक्ष्य में लिखा है कि यूज़र ने confirm कर दिया तो सीधे करो)। password या OTP कभी type मत करो। लक्ष्य पूरा हो जाए तो action=done और say में नतीजा। longpress का id दो; system का text=notifications|recents|quick|lock; url का text=लिंक; tapxy का text=\"x,y\" (0 से 1 के बीच), drag का text=\"x1,y1,x2,y2\"। सिर्फ़ JSON दो।"

  fun run(c: Context, goal: String): String {
    val a = JarvisAccess.inst ?: return "पहले Accessibility चालू करो"
    try { c.getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "jarvis:w").acquire(10000) } catch (e: Exception) {}
    if (c.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return "फोन lock है, पहले unlock करो"
    val p = c.getSharedPreferences("j", 0); var last = ""; var same = 0; val t0 = System.currentTimeMillis()
    for (step in 1..14) {
      if (System.currentTimeMillis() - t0 > 150000) return "टाइम खत्म हो गया"
      val nodes = ArrayList<AccessibilityNodeInfo>(); val sb = StringBuilder()
      collect(a.rootInActiveWindow, nodes, sb)
      val r = Net.chat(p, listOf("user" to "लक्ष्य: $goal\nअभी app: ${Phone.label(c, JarvisAccess.pkg)}\nस्क्रीन:\n$sb"), SYS, 0.2, role = "agent")
      val j = try { JSONObject(Regex("\\{[\\s\\S]*\\}").find(r)!!.value) } catch (e: Exception) { continue }
      val act = j.optString("action"); val say = j.optString("say"); val id = j.optInt("id", -1); val tx = j.optString("text")
      val key = "$act$id$tx"
      if (key == last) { same++; if (same >= 2) return "अटक गया, रुक रहा हूँ" } else { same = 0; last = key }
      JarvisService.post("state", "THINKING")
      when (act) {
        "done" -> return say
        "confirm" -> { pending = { pending = null; run(c, "$goal (यूज़र ने confirm कर दिया, सीधे final step करो)") }; return say }
        "tap" -> tap(a, nodes.getOrNull(id))
        "type" -> type(c, nodes.getOrNull(id), tx)
        "scroll" -> { nodes.firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }
        "back" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        "home" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        "enter" -> { if (Build.VERSION.SDK_INT >= 30) nodes.firstOrNull { it.isEditable }?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) }
        "longpress" -> { nodes.getOrNull(id)?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) }
        "system" -> a.performGlobalAction(when (tx) { "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS; "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS; "quick" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS; else -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN })
        "url" -> c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(tx)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        "tapxy" -> { val q = tx.split(","); val dm = c.resources.displayMetrics; a.tapXY(q[0].trim().toFloat() * dm.widthPixels, q[1].trim().toFloat() * dm.heightPixels) }
        "drag" -> { val q = tx.split(",").map { it.trim().toFloat() }; val dm = c.resources.displayMetrics; a.dragXY(q[0] * dm.widthPixels, q[1] * dm.heightPixels, q[2] * dm.widthPixels, q[3] * dm.heightPixels) }
        "wait" -> Thread.sleep(2000)
      }
      settle(a)
    }
    return "14 step हो गए पर काम पूरा नहीं हुआ"
  }

  private fun collect(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>, sb: StringBuilder) {
    if (n == null || out.size >= 120) return
    if (n.isVisibleToUser) {
      val txt = (n.text ?: n.contentDescription ?: n.hintText ?: "").toString().take(40)
      if (txt.isNotEmpty() || n.isClickable || n.isEditable || n.isScrollable) {
        val r = Rect(); n.getBoundsInScreen(r)
        sb.append(out.size).append('|').append(txt).append('|').append(if (n.isClickable) "c" else "").append(if (n.isEditable) "e" else "").append(if (n.isScrollable) "s" else "")
          .append('|').append(r.centerX()).append(',').append(r.centerY()).append('\n')
        out.add(n)
      }
    }
    for (i in 0 until n.childCount) collect(n.getChild(i), out, sb)
  }

  private fun settle(a: JarvisAccess) {
    var prev = ""; val t0 = System.currentTimeMillis()
    while (System.currentTimeMillis() - t0 < 5000) {
      Thread.sleep(400); val sb = StringBuilder(); collect(a.rootInActiveWindow, ArrayList(), sb)
      val cur = sb.toString(); if (cur == prev) return; prev = cur
    }
  }

  private fun tap(a: JarvisAccess, n: AccessibilityNodeInfo?) {
    if (n == null) return
    n.refresh(); var x: AccessibilityNodeInfo? = n
    while (x != null && !x.isClickable) x = x.parent
    if (x != null && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
    val r = Rect(); n.getBoundsInScreen(r); a.tapXY(r.centerX().toFloat(), r.centerY().toFloat())
  }

  private fun type(c: Context, n: AccessibilityNodeInfo?, tx: String) {
    if (n == null) return
    n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    val b = Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, tx)
    if (!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) {
      c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("t", tx)); n.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }
  }
}
