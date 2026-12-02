package com.jarvis.app
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

class JarvisNotif : NotificationListenerService() {
  companion object {
    val list = CopyOnWriteArrayList<String>()
    var lastAct: android.app.Notification.Action? = null; var lastRi: android.app.RemoteInput? = null; var lastApp = ""
    fun reply(c: Context, text: String): String {
      val a = lastAct; val ri = lastRi; if (a == null || ri == null) return "reply करने लायक कोई notification नहीं मिली"
      Agent.pending = { Agent.pending = null; try { val i = Intent(); val b = Bundle(); b.putCharSequence(ri.resultKey, text); android.app.RemoteInput.addResultsToIntent(arrayOf(ri), i, b); a.actionIntent.send(c, 0, i); "reply भेज दिया" } catch (e: Exception) { "reply नहीं जा पाया" } }
      return "$lastApp पर ये reply भेजूँ: $text। हाँ बोलो"
    }
  }
  override fun onNotificationPosted(sbn: StatusBarNotification) {
    sbn.notification.actions?.forEach { a -> a.remoteInputs?.firstOrNull()?.let { ri -> lastAct = a; lastRi = ri; lastApp = Phone.label(this, sbn.packageName) } }
    val e = sbn.notification.extras; val t = e.getCharSequence("android.title") ?: ""; val x = e.getCharSequence("android.text") ?: ""
    if (sbn.packageName != packageName && (t.isNotEmpty() || x.isNotEmpty())) {
      list.add(Phone.label(this, sbn.packageName) + ": $t $x"); Triggers.fire(this, "notification", Phone.label(this, sbn.packageName) + " $t $x"); while (list.size > 15) list.removeAt(0)
    }
  }
}
