package com.jarvis.app
import android.app.NotificationManager
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.util.Calendar
import java.util.Locale

object Tools {
  private fun pr(c: Context) = c.getSharedPreferences("j", 0)
  val COLORS = mapOf("laal" to 0xFFFF3B30, "red" to 0xFFFF3B30, "neela" to 0xFF2F80FF, "blue" to 0xFF2F80FF, "hara" to 0xFF30D158, "green" to 0xFF30D158, "peela" to 0xFFFFD60A, "yellow" to 0xFFFFD60A, "gulabi" to 0xFFFF5FA2, "pink" to 0xFFFF5FA2, "safed" to 0xFFFFFFFF, "white" to 0xFFFFFFFF, "kala" to 0xFF05060A, "black" to 0xFF05060A, "orange" to 0xFFFF8C1A, "purple" to 0xFFA855F7)
  private const val NOFILES = "पहले All files access permission दो"
  private fun root() = android.os.Environment.getExternalStorageDirectory()
  private fun target(s: String, kw: String) = File(root(), s.substringAfter(kw).replace(Regex("\b(karo|do|ka|ki|naam|ke|andar|me)\b"), "").trim().ifBlank { "Download" })
  fun wallpaper(c: Context, color: Int): String { val bm = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888); bm.eraseColor(color); android.app.WallpaperManager.getInstance(c).setBitmap(bm); return "wallpaper बदल दिया" }
  fun shortcut(c: Context, s: String): String {
    val pm = c.packageManager
    val m = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).firstOrNull { val l = it.loadLabel(pm).toString().lowercase(); l.isNotEmpty() && l in s } ?: return "कौन सी app का shortcut?"
    val bm = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888); val d = m.loadIcon(pm); d.setBounds(0, 0, 128, 128); d.draw(android.graphics.Canvas(bm))
    val i = pm.getLaunchIntentForPackage(m.activityInfo.packageName)!!.setAction(Intent.ACTION_MAIN)
    val sc = android.content.pm.ShortcutInfo.Builder(c, "s" + m.activityInfo.packageName).setShortLabel(m.loadLabel(pm)).setIcon(android.graphics.drawable.Icon.createWithBitmap(bm)).setIntent(i).build()
    c.getSystemService(android.content.pm.ShortcutManager::class.java).requestPinShortcut(sc, null); return "shortcut का dialog खुल गया, Add दबा दो"
  }
  fun ls(s: String): String { if (!android.os.Environment.isExternalStorageManager()) return NOFILES; val l = target(s, "dikhao").list()?.sorted() ?: return "वो folder नहीं मिला"; return if (l.isEmpty()) "खाली है" else l.size.toString() + " चीज़ें: " + l.take(8).joinToString(", ") }
  fun mkdir(s: String): String { if (!android.os.Environment.isExternalStorageManager()) return NOFILES; return if (target(s, "banao").mkdirs()) "folder बन गया" else "नहीं बन पाया" }
  fun rm(s: String): String {
    if (!android.os.Environment.isExternalStorageManager()) return NOFILES
    val f = target(s, if ("hatao" in s) "hatao" else "delete")
    if (!f.exists()) return "वो file नहीं मिली"
    if (!f.canonicalPath.startsWith(root().canonicalPath + "/") ) return "ये नहीं हटा सकता"
    Agent.pending = { Agent.pending = null; if (f.deleteRecursively()) "हटा दिया" else "नहीं हट पाया" }
    return f.name + " हटा दूँ? हाँ बोलो"
  }
  private const val NEED = "पहले Write settings permission दो"

  fun brightness(c: Context, pct: Int): String {
    if (!Settings.System.canWrite(c)) return NEED
    Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
    Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, pct.coerceIn(1, 100) * 255 / 100); return "brightness $pct परसेंट कर दी"
  }
  fun fontScale(c: Context, x: Float): String { if (!Settings.System.canWrite(c)) return NEED; Settings.System.putFloat(c.contentResolver, Settings.System.FONT_SCALE, x); return "font size बदल दिया" }
  fun timeout(c: Context, min: Int): String { if (!Settings.System.canWrite(c)) return NEED; Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, min.coerceIn(1, 30) * 60000); return "screen timeout $min मिनट कर दिया" }
  fun rotation(c: Context, lock: Boolean): String {
    if (!Settings.System.canWrite(c)) return NEED
    Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (lock) 0 else 1); return if (lock) "rotation lock कर दिया" else "auto rotate चालू"
  }
  fun dnd(c: Context, on: Boolean): String {
    val nm = c.getSystemService(NotificationManager::class.java); if (!nm.isNotificationPolicyAccessGranted) return "पहले DND access दो"
    nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL); return if (on) "DND चालू" else "DND बंद"
  }
  fun where(c: Context): String {
    val lm = c.getSystemService(LocationManager::class.java)
    val l = try { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } } catch (e: SecurityException) { null } ?: return "location नहीं मिली, permission और GPS चेक करो"
    @Suppress("DEPRECATION") val a = try { Geocoder(c, Locale("hi", "IN")).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()?.getAddressLine(0) } catch (e: Exception) { null }
    return "तुम यहाँ हो: " + (a ?: (l.latitude.toString() + ", " + l.longitude))
  }
  fun music(c: Context, q: String): String {
    c.startActivity(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, q).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return "ठीक है, चला रहा हूँ"
  }
  fun code(c: Context, req: String, edit: Boolean): String {
    val p = pr(c); val prev = p.getString("last_code", "") ?: ""
    val out = Net.chat(p, listOf("user" to (if (edit) "पिछला code:\n$prev\nबदलाव: $req" else req) + "\nसिर्फ़ code दो, markdown fence नहीं।"), system = "तुम senior engineer हो। सिर्फ़ code दो, कोई explanation नहीं।", temp = 0.2, maxTok = 4000, role = "code").replace(Regex("```[a-zA-Z]*"), "").trim()
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", out)); p.edit().putString("last_code", out).apply()
    JarvisService.post("bot", out.take(1500)); return "code clipboard में copy कर दिया, " + out.lines().size + " लाइन का है"
  }
  fun coach(c: Context, q: String): String = Net.chat(pr(c), listOf("user" to q), system = "तुम viral video editing coach हो (hook पहले 2 सेकंड, pacing और cut rhythm, pattern interrupt, captions, zoom, sound design, B-roll, loop ending, retention graph, platform specs)। platform और niche न बताया हो तो मान लो और बता दो। Hinglish में 4-5 छोटे बोलने लायक वाक्य, बिना markdown। video cut या render करने की बात कभी मत करो, सिर्फ़ सलाह दो।", temp = 0.7, maxTok = 500)
  fun todo(c: Context, s: String): String {
    val f = File(c.filesDir, "todo.txt"); val l = if (f.exists()) f.readLines().filter { it.isNotBlank() }.toMutableList() else mutableListOf()
    return when {
      "add" in s || "jodo" in s || "likho" in s || "जोड़" in s -> { val x = (Regex("todo (?:me|mein|में) (.*?) (?:add|jodo|likho)").find(s)?.groupValues?.get(1) ?: s.substringAfter("todo").replace(Regex("\\b(me|mein|add|likho|karo|jodo)\\b"), "").trim()); l.add(x); f.writeText(l.joinToString("\n")); "todo में जोड़ दिया" }
      "done" in s || "hatao" in s || "हटा" in s -> { val w = s.substringAfter("todo").replace(Regex("\\b(done|hatao|karo|se|me)\\b"), "").trim(); val i = l.indexOfFirst { w.isNotEmpty() && w in it.lowercase() }; if (i >= 0) l.removeAt(i) else if (l.isNotEmpty()) l.removeAt(l.lastIndex); f.writeText(l.joinToString("\n")); "ठीक है, हटा दिया" }
      else -> if (l.isEmpty()) "todo खाली है" else l.joinToString(". ")
    }
  }
  fun wake(c: Context, s: String): String {
    val w = Regex("(?:badlo|change)\\s+(.*)").find(s)?.groupValues?.get(1)?.trim()?.lowercase() ?: ""
    if (!Regex("[a-z]{3,}").matches(w)) return "wake word English letters में बोलो, जैसे: wake word badlo friday"
    pr(c).edit().putString("wake", w).apply(); return "ठीक है, अब '$w' बोलना"
  }
  fun ring(c: Context) {
    val am = c.getSystemService(AudioManager::class.java); am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
    val r = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)); r.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(); r.play()
    Handler(Looper.getMainLooper()).postDelayed({ r.stop() }, 30000)
  }
}

object Free {
  fun check(c: Context) {
    val p = c.getSharedPreferences("j", 0); val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); if (hr < 9 || hr >= 22) return
    val day = java.time.LocalDate.now().toString(); if (p.getString("free_day", "") != day) p.edit().putString("free_day", day).putInt("free_n", 0).apply()
    if (p.getInt("free_n", 0) >= 3 || System.currentTimeMillis() - JarvisService.lastUse < 1800000) return
    val q = Net.chat(p, listOf("user" to "यूज़र से उसकी पसंद, काम, routine या परिवार के बारे में एक छोटा नया सवाल पूछो। ये बातें पहले से पता हैं: " + p.getString("mem", "")), system = "तुम यूज़र के करीबी दोस्त हो, बोलचाल की Hinglish में सिर्फ़ एक छोटा सवाल।", temp = 0.9, maxTok = 80)
    p.edit().putInt("free_n", p.getInt("free_n", 0) + 1).apply(); JarvisService.lastUse = System.currentTimeMillis(); JarvisService.announce?.invoke(q)
  }
}
