package com.jarvis.app
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

class RemReceiver : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    if (i.action == Intent.ACTION_BOOT_COMPLETED) { Rem.rescheduleAll(c); return }
    val id = i.getStringExtra("id") ?: return; val msg = i.getStringExtra("msg") ?: ""
    val nm = c.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("r", "Reminders", NotificationManager.IMPORTANCE_HIGH))
    nm.notify(id.hashCode(), Notification.Builder(c, "r").setContentTitle("Jarvis").setContentText(msg).setSmallIcon(android.R.drawable.ic_popup_reminder).build())
    JarvisService.announce?.invoke("याद दिला रहा हूँ: $msg"); Rem.after(c, id)
  }
}

object Rem {
  private fun pr(c: Context) = c.getSharedPreferences("j", 0)
  private fun load(c: Context) = JSONArray(pr(c).getString("rem", "[]"))
  private fun next(h: Int, m: Int): Long { val cal = Calendar.getInstance(); cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m); cal.set(Calendar.SECOND, 0); if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1); return cal.timeInMillis }

  fun schedule(c: Context, id: String, h: Int, m: Int, msg: String) {
    val am = c.getSystemService(AlarmManager::class.java)
    val pi = PendingIntent.getBroadcast(c, id.hashCode(), Intent(c, RemReceiver::class.java).putExtra("id", id).putExtra("msg", msg), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val t = next(h, m)
    if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
  }
  fun add(c: Context, h: Int, m: Int, msg: String, daily: Boolean): String {
    val a = load(c); val id = System.currentTimeMillis().toString()
    a.put(JSONObject().put("id", id).put("h", h).put("m", m).put("msg", msg).put("daily", daily)); pr(c).edit().putString("rem", a.toString()).apply()
    schedule(c, id, h, m, msg); return "ठीक है, " + (if (daily) "रोज़ " else "") + h + ":" + "%02d".format(m) + " पर याद दिलाऊँगा"
  }
  fun after(c: Context, id: String) {
    val a = load(c); val n = JSONArray()
    for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.getString("id") == id) { if (o.getBoolean("daily")) { n.put(o); schedule(c, id, o.getInt("h"), o.getInt("m"), o.getString("msg")) } } else n.put(o) }
    pr(c).edit().putString("rem", n.toString()).apply()
  }
  fun rescheduleAll(c: Context) { val a = load(c); for (i in 0 until a.length()) { val o = a.getJSONObject(i); schedule(c, o.getString("id"), o.getInt("h"), o.getInt("m"), o.getString("msg")) } }
  fun list(c: Context): String { val a = load(c); if (a.length() == 0) return "कोई reminder नहीं है"; return (0 until a.length()).joinToString(". ") { val o = a.getJSONObject(it); o.getInt("h").toString() + ":" + "%02d".format(o.getInt("m")) + " " + o.getString("msg").take(40) } }
}
