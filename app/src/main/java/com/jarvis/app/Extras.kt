package com.jarvis.app
import android.Manifest
import android.app.AppOpsManager
import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import android.provider.ContactsContract
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import android.location.LocationManager
import android.os.Process
import android.provider.Settings
import android.telephony.SmsManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Triggers {
  private val last = HashMap<String, Long>()
  private fun pr(c: Context) = c.getSharedPreferences("j", 0)
  fun add(c: Context, on: String, match: String, say: String, mins: Int = 0) {
    val a = JSONArray(pr(c).getString("trg", "[]")); a.put(JSONObject().put("on", on).put("match", match).put("say", say).put("mins", mins)); pr(c).edit().putString("trg", a.toString()).apply()
  }
  fun fire(c: Context, on: String, data: String = "") {
    val a = JSONArray(pr(c).getString("trg", "[]")); val now = System.currentTimeMillis()
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i); val m = o.getString("match")
      if (o.getString("on") == on && (m.isEmpty() || data.lowercase().contains(m)) && now - (last["$i$on"] ?: 0L) > 20000) { last["$i$on"] = now; JarvisService.announce?.invoke(o.getString("say")) }
    }
  }
  fun tick(c: Context) {
    val a = JSONArray(pr(c).getString("trg", "[]")); val now = System.currentTimeMillis(); val cur = Phone.label(c, JarvisAccess.pkg).lowercase()
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i); if (o.getString("on") != "dur") continue
      if (cur.contains(o.getString("match")) && (now - JarvisAccess.since) / 60000 >= o.optInt("mins", 20) && now - (last["d$i"] ?: 0L) > 600000) { last["d$i"] = now; JarvisService.announce?.invoke(o.getString("say")) }
    }
  }
  fun create(c: Context, s: String): String {
    val m = Regex("jab (.+?) to (.+?) (?:bolo|bolna|batana|bol dena)").find(s) ?: return "समझ नहीं आया, ऐसे बोलो: jab SMS aaye to ye bolo"
    val e = m.groupValues[1].trim(); val say = m.groupValues[2].trim()
    val dm = Regex("(.+?) (\\d+) (?:minute|min)").find(e)
    if (dm != null) { add(c, "dur", dm.groupValues[1].trim(), say, dm.groupValues[2].toInt()); return "ठीक है, trigger बन गया" }
    val (on, match) = when {
      "sms" in e -> "sms" to ""; "call" in e -> "call" to ""; "charger lag" in e -> "power_on" to ""; "charger hat" in e -> "power_off" to ""
      "screen on" in e || "unlock" in e -> "screen_on" to ""
      "notification" in e -> "notification" to e.replace("notification", "").replace(Regex(" (aaye|aye|aati|aaya).*"), "").trim()
      "airplane" in e -> "airplane" to ""; "headset" in e || "earphone" in e -> "headset" to ""; "bluetooth" in e -> "bluetooth" to ""
      else -> "app" to e.replace(Regex(" (khule|khulne|khole|khulta|open).*"), "").trim()
    }
    add(c, on, match, say); return "ठीक है, trigger बन गया"
  }
}

object Money {
  private fun f(c: Context) = File(c.filesDir, "expenses.txt")
  fun add(c: Context, amt: Double, note: String) { f(c).appendText(LocalDate.now().toString() + "|" + amt + "|" + note.replace("|", " ").replace("\n", " ") + "\n") }
  fun sms(c: Context, b: String) {
    if (!Regex("debited|spent|paid|purchase|withdrawn", RegexOption.IGNORE_CASE).containsMatchIn(b)) return
    val m = Regex("(?:rs\\.?|inr|₹)\\s?([\\d,]+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(b) ?: return
    add(c, m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return, b.take(40))
  }
  fun total(c: Context, month: Boolean): String {
    if (!f(c).exists()) return "अभी कोई खर्चा दर्ज नहीं है"
    val key = if (month) LocalDate.now().toString().take(7) else LocalDate.now().toString()
    val s = f(c).readLines().filter { it.startsWith(key) }.sumOf { it.split("|").getOrNull(1)?.toDoubleOrNull() ?: 0.0 }
    return (if (month) "इस महीने" else "आज") + " कुल " + s.toInt() + " रुपये खर्च हुए"
  }
}

object Diary {
  private fun f(c: Context) = File(c.filesDir, "diary.txt")
  fun add(c: Context, t: String) { f(c).appendText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm")) + ": " + t.replace("\n", " ") + "\n") }
  fun last(c: Context) = if (!f(c).exists()) "डायरी खाली है" else f(c).readLines().takeLast(3).joinToString(". ")
}

object Sos {
  @Volatile var cancel = false; @Volatile var active = false
  fun start(c: Context): String {
    cancel = false; active = true
    Thread {
      Thread.sleep(6000); active = false
      if (cancel) { JarvisService.announce?.invoke("SOS रोक दिया"); return@Thread }
      try { send(c) } catch (e: Exception) { JarvisService.post("err", "SOS: " + e.message) }
    }.start()
    return "SOS भेज रहा हूँ, रोकना हो तो 6 सेकंड में रुको बोलो"
  }
  private fun send(c: Context) {
    val nums = (c.getSharedPreferences("j", 0).getString("sos_nums", "") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (nums.isEmpty()) { JarvisService.announce?.invoke("SOS नंबर settings में डालो"); return }
    val lm = c.getSystemService(LocationManager::class.java)
    val loc = try { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } } catch (e: SecurityException) { null }
    val txt = "SOS! मुझे मदद चाहिए." + (if (loc != null) " Location: https://maps.google.com/?q=" + loc.latitude + "," + loc.longitude else "")
    val sm = SmsManager.getDefault(); nums.forEach { sm.sendMultipartTextMessage(it, null, sm.divideMessage(txt), null, null) }
    JarvisService.announce?.invoke("SOS भेज दिया")
  }
}

object Brief {
  fun birthdays(c: Context): String {
    try {
      val md = SimpleDateFormat("-MM-dd", Locale.US).format(Date()); val l = ArrayList<String>()
      c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE), ContactsContract.Data.MIMETYPE + "=? AND " + ContactsContract.CommonDataKinds.Event.TYPE + "=?", arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, "3"), null)?.use {
        while (it.moveToNext()) { val d = it.getString(1) ?: continue; if (d.endsWith(md) || d.startsWith("--" + md.drop(1))) l.add(it.getString(0)) }
      }
      return if (l.isEmpty()) "" else "आज " + l.joinToString(", ") + " का जन्मदिन है"
    } catch (e: Exception) { return "" }
  }
  fun events(c: Context): String {
    try {
      val end = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
      val b = CalendarContract.Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(b, System.currentTimeMillis()); ContentUris.appendId(b, end)
      val l = ArrayList<String>()
      c.contentResolver.query(b.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN), null, null, "begin ASC")?.use { while (it.moveToNext() && l.size < 4) l.add(it.getString(0) + " " + SimpleDateFormat("h:mm a", Locale.US).format(Date(it.getLong(1)))) }
      return if (l.isEmpty()) "आज कोई event नहीं है" else "आज: " + l.joinToString(", ")
    } catch (e: Exception) { return "" }
  }
  fun text(c: Context): String {
    val w = Phone.run(c, "mausam") ?: ""; val n = Phone.run(c, "khabar") ?: ""
    return "सुप्रभात! $w। " + events(c) + "। " + birthdays(c) + " " + JarvisNotif.list.size + " notifications आई हैं। $n"
  }
  fun check(c: Context) {
    val p = c.getSharedPreferences("j", 0); val t = (p.getString("brief", "") ?: "").trim(); if (t.isEmpty()) return
    val now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")); val today = LocalDate.now().toString()
    if (now == t && p.getString("brief_day", "") != today) { p.edit().putString("brief_day", today).apply(); JarvisService.announce?.invoke(text(c)) }
  }
}

object Diag {
  private fun usageOk(c: Context) = try { c.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED } catch (e: Exception) { false }
  private fun items(c: Context): List<Pair<String, Boolean>> {
    val p = c.getSharedPreferences("j", 0); fun has(k: String) = !(p.getString(k, "") ?: "").isBlank()
    return listOf("Mic" to (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0), "Accessibility" to (JarvisAccess.inst != null),
      "Notification access" to (Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: "").contains(c.packageName),
      "Display over apps" to Settings.canDrawOverlays(c), "Usage access" to usageOk(c), "Wake model" to File(c.filesDir, "vosk/vosk-model-small-en-us-0.15/am").exists(),
      "LLM key" to (has("gemini") || has("groq") || has("openrouter")), "ElevenLabs key+voice" to (has("eleven") && has("voice")), "Service चालू" to JarvisService.running)
  }
  fun report(c: Context): String {
    val p = c.getSharedPreferences("j", 0)
    return items(c).joinToString("\n") { (if (it.second) "✅ " else "❌ ") + it.first } + "\nModels: gemini=" + p.getString("gm", "auto") + " groq=" + p.getString("qm", "auto") + " openrouter=" + p.getString("om", "auto") +
      "\nSkills: " + (File(c.filesDir, "skills").list()?.size ?: 0) + "\nLast error: " + p.getString("last_err", "-")
  }
  fun spoken(c: Context): String { val bad = items(c).filter { !it.second }.map { it.first }; return if (bad.isEmpty()) "सब ठीक है" else "ये ठीक नहीं हैं: " + bad.joinToString(", ") }
}
