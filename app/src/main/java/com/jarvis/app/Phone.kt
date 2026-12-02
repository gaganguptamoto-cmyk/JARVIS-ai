package com.jarvis.app
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo

object Phone {
  private val alias = mapOf("व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "यूट्यूब" to "youtube", "इंस्टाग्राम" to "instagram", "क्रोम" to "chrome", "कैमरा" to "camera", "सेटिंग" to "settings", "गैलरी" to "gallery", "फोन" to "phone", "जीमेल" to "gmail", "टेलीग्राम" to "telegram", "स्पॉटिफाई" to "spotify")
  fun label(c: Context, pkg: String) = try { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }

  fun run(c: Context, t: String): String? {
    var s = t.lowercase(); alias.forEach { (k, v) -> s = s.replace(k, v) }
    fun has(vararg k: String) = k.any { it in s }
    val a = JarvisAccess.inst; val need = "पहले Accessibility चालू करो, settings में बटन है"
    JarvisService.post("emoji", listOf("youtube" to "▶️", "github" to "🐙", "feature jod" to "🐙", "code" to "💻", "mausam" to "🌦️", "khabar" to "📰", "notification" to "🔔", "call" to "📞", "message" to "💬", "whatsapp" to "💬", "alarm" to "⏰", "timer" to "⏰", "gaana" to "🎵", "kholo" to "🚀", "phone me" to "🤖", "battery" to "🔋", "sos" to "🚨", "kahan" to "📍", "orb" to "🎨").firstOrNull { it.first in s }?.second ?: "")
    return try { when {
      Agent.pending != null && has("haan", "हाँ", "हां", "kar do", "कर दो", "yes") -> {
        val pin = c.getSharedPreferences("j", 0).getString("pin", "") ?: ""
        if (pin.isNotBlank() && pin !in s.replace(" ", "")) "पहले PIN बोलो, फिर हाँ" else { val f = Agent.pending!!; Agent.pending = null; f() }
      }
      has("instagram") && has("stats", "report", "followers") -> Social.report(c, false)
      has("facebook") && has("stats", "report", "page") -> Social.report(c, true)
      has("youtube") && has("quota") -> YouTube.quota(c)
      has("youtube") && has("thumbnail") -> YouTube.thumbnail(c)
      has("camera se", "photo se batao", "camera vision") -> Vision.camera(c, t)
      has("wallpaper") -> { val k = Tools.COLORS.keys.firstOrNull { it in s }; if (k == null) "कौन सा रंग?" else Tools.wallpaper(c, Tools.COLORS[k]!!.toInt()) }
      has("shortcut banao", "shortcut bana") -> Tools.shortcut(c, s)
      has("files dikhao", "file dikhao") -> Tools.ls(s)
      has("folder banao") -> Tools.mkdir(s)
      has("file delete", "file hatao") -> Tools.rm(s)
      has("chat band", "chat hide") -> { JarvisService.post("ui", "chat:off"); "chat छिपा दी" }
      has("chat chalu", "chat dikhao") -> { JarvisService.post("ui", "chat:on"); "chat वापस" }
      has("yaad dila", "याद दिला", "remind") && has("baje", "बजे") && nums(s).isNotEmpty() -> {
        val x = nums(s); var hr = x[0]; val mn = if (x.size > 1) x[1] else 0
        if (has("shaam", "शाम", "raat", "रात", "dopahar", "pm") && hr < 12) hr += 12
        Rem.add(c, hr % 24, mn, t.take(80), has("roz", "रोज़", "har din", "daily"))
      }
      has("reminders dikhao", "kya yaad dilana") -> Rem.list(c)
      has("search karo", "search kar", "dhundo", "ढूंढो") -> Net.search(c.getSharedPreferences("j", 0), t)
      has("gemini se pucho", "groq se pucho", "openrouter se pucho") -> Net.chat(c.getSharedPreferences("j", 0), listOf("user" to t.substringAfter("pucho").ifBlank { t }), only = if ("gemini" in s) "g" else if ("groq" in s) "q" else "o")
      has("reply karo", "reply bhejo", "jawab do") && !has("youtube") -> JarvisNotif.reply(c, Regex("(?:reply karo|reply bhejo|jawab do)\\s*(.*)").find(s)?.groupValues?.get(1)?.ifBlank { null } ?: return "क्या reply भेजूँ?")
      has("screen dekho", "screen padho", "ye kya hai", "screen me kya") -> Vision.screen(c, t)
      has("font bada", "फॉन्ट बड़ा") -> Tools.fontScale(c, 1.3f)
      has("font chhota", "font chota", "फॉन्ट छोटा") -> Tools.fontScale(c, 0.9f)
      has("font normal") -> Tools.fontScale(c, 1.0f)
      has("screen timeout") && nums(s).isNotEmpty() -> Tools.timeout(c, nums(s)[0])
      has("youtube") && has("playlist") -> YouTube.playlist(c, s.substringAfter("playlist").replace(Regex("\\b(banao|bana|do|karo|ka naam|naam)\\b"), "").trim().ifBlank { "Jarvis" })
      has("brightness", "ब्राइटनेस") && nums(s).isNotEmpty() -> Tools.brightness(c, nums(s)[0])
      has("rotation lock", "rotation band") -> Tools.rotation(c, true)
      has("rotation on", "auto rotate") -> Tools.rotation(c, false)
      has("dnd on", "disturb mat karo", "do not disturb on") -> Tools.dnd(c, true)
      has("dnd off", "disturb band", "do not disturb off") -> Tools.dnd(c, false)
      has("main kahan", "mai kahan", "meri location", "where am i") -> Tools.where(c)
      has("gaana chalao", "gana chalao", "play music", "गाना चलाओ") -> Tools.music(c, s.substringAfter("chalao").trim())
      has("code likho", "code write", "कोड लिखो") -> Tools.code(c, t, false)
      has("code edit", "code me badlo") -> Tools.code(c, t, true)
      has("video edit", "editing tips", "edit tips", "viral edit") -> Tools.coach(c, t)
      has("todo", "to-do", "टू डू") -> Tools.todo(c, s)
      has("calendar me", "event add") -> { c.startActivity(Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.Events.TITLE, t.take(60)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "calendar में event खोल दिया, Save दबा दो" }
      has("wake word badlo", "wake word change") -> Tools.wake(c, s)
      has("title badlo", "title change") -> { JarvisService.post("ui", "title:" + t.substringAfter("badlo").substringAfter("change").trim()); "ठीक है, title बदल दिया" }
      has("youtube") && has("reply") -> YouTube.reply(c, Regex("reply (?:karo|do|likho)\\s*(.*)").find(s)?.groupValues?.get(1) ?: "")
      has("youtube") && has("upload") -> YouTube.upload(c, t)
      has("ui wapas", "rang wapas", "रंग वापस") -> { JarvisService.post("ui", "undo"); "ठीक है, पुराना रंग वापस" }
      has("orb") && has("rang", "color", "colour") -> {
        val m = mapOf("laal" to 0xFFFF3B30, "red" to 0xFFFF3B30, "neela" to 0xFF2F80FF, "blue" to 0xFF2F80FF, "hara" to 0xFF30D158, "green" to 0xFF30D158, "peela" to 0xFFFFD60A, "yellow" to 0xFFFFD60A, "gulabi" to 0xFFFF5FA2, "pink" to 0xFFFF5FA2, "safed" to 0xFFFFFFFF, "white" to 0xFFFFFFFF, "orange" to 0xFFFF8C1A, "purple" to 0xFFA855F7, "baingani" to 0xFFA855F7)
        val k = m.keys.firstOrNull { it in s }
        if (k == null) "कौन सा रंग?" else { JarvisService.post("ui", "color:" + m[k]!!.toInt()); "ठीक है, orb का रंग बदल दिया" }
      }
      has("calendar", "schedule", "कैलेंडर") -> Brief.events(c).ifBlank { "calendar permission दो" }
      has("ruko", "रुको") && Sos.active -> { Sos.cancel = true; "ठीक है, रोक दिया" }
      has("sos", "bachao", "बचाओ") -> Sos.start(c)
      has("jab ") && has(" to ") && has("bolo", "bolna", "batana", "bol dena") -> Triggers.create(c, s)
      has("triggers hatao", "trigger hatao") -> { c.getSharedPreferences("j", 0).edit().putString("trg", "[]").apply(); "सारे triggers हटा दिए" }
      has("morning brief", "brief do") -> Brief.text(c)
      has("diary likho", "डायरी लिखो") -> { Diary.add(c, t); "डायरी में लिख लिया" }
      has("diary padho", "डायरी पढ़ो") -> Diary.last(c)
      has("kharcha likho", "खर्चा लिखो") && nums(s).isNotEmpty() -> { Money.add(c, nums(s)[0].toDouble(), t.take(40)); "खर्चा लिख लिया" }
      has("kharcha", "खर्चा", "kharch") -> Money.total(c, has("mahine", "महीने", "month"))
      has("diagnostic", "check karo", "सब ठीक") -> Diag.spoken(c)
      has("skill banao", "skill bana", "स्किल बना") -> Skills.create(c, t)
      has("youtube") && has("login", "लॉगिन") -> YouTube.login(c)
      has("youtube") && has("comment", "कमेंट") -> YouTube.comments(c)
      has("youtube") && has("idea", "title", "सुझाव", "growth") -> YouTube.report(c, 28, true)
      (has("youtube", "channel") && has("report", "रिपोर्ट", "analytics", "views", "kaisa chal")) || (has("report", "रिपोर्ट") && has("hafte", "हफ्ते")) -> YouTube.report(c, if (has("mahine", "महीने", "month")) 28 else 7, false)
      has("feature jod", "code badal", "badlav karo", "बदलाव करो", "फीचर जोड़") -> GitHub.change(c, t)
      has("wapas karo", "pichla badlav", "revert") && !has("phone") -> GitHub.undo(c)
      has("app update", "update karo") -> GitHub.updateNow(c)
      has("phone me", "phone par", "फोन में", "फोन पर", "screen par", "स्क्रीन पर", "karke do", "करके दो") -> Agent.run(c, t)
      has("timer", "टाइमर", "yaad dila", "याद दिला") && nums(s).isNotEmpty() -> {
        val n = nums(s)[0]
        c.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, n * 60).putExtra(AlarmClock.EXTRA_MESSAGE, if (has("yaad", "याद")) t.take(40) else "Jarvis").putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "ठीक है, $n मिनट बाद बताऊँगा"
      }
      has("alarm", "अलार्म") && nums(s).isNotEmpty() -> {
        val x = nums(s); var hr = x[0]; val mn = if (x.size > 1) x[1] else 0
        if (has("shaam", "शाम", "raat", "रात", "pm") && hr < 12) hr += 12
        c.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hr).putExtra(AlarmClock.EXTRA_MINUTES, mn).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "अलार्म " + hr + ":" + "%02d".format(mn) + " पर लगा दिया"
      }
      has("call karo", "कॉल करो", "call lagao", "फोन लगाओ") -> {
        val nm = Regex("(.+?) (?:ko|को) ").find(s)?.groupValues?.get(1) ?: return "किसे call करूँ?"
        val no = number(c, nm.trim()) ?: return "$nm का नंबर नहीं मिला"
        c.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$no")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "$nm को call लगा रहा हूँ"
      }
      has("sms", "message", "msg", "whatsapp") && has(" ko ", " को ") && has("bhejo", "भेजो", "send") -> {
        val g = Regex("(.+?) (?:ko|को) (?:whatsapp |sms |message |msg )*(?:bhejo|भेजो|send)\\s*(?:ki |ke |कि )?(.*)").find(s) ?: return "किसे और क्या भेजूँ?"
        val nm = g.groupValues[1].trim(); val msg = g.groupValues[2].trim(); val wa = has("whatsapp")
        val no = number(c, nm) ?: return "$nm का नंबर नहीं मिला"
        Agent.pending = {
          Agent.pending = null
          if (wa) {
            val d = no.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
            c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d?text=" + Uri.encode(msg))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(2500)
            Agent.run(c, "WhatsApp में message भरा हुआ है। यूज़र ने confirm कर दिया, सीधे Send बटन दबाओ और done करो")
          } else { SmsManager.getDefault().sendTextMessage(no, null, msg, null, null); "SMS भेज दिया" }
        }
        "$nm को भेजूँ: $msg ? हाँ बोलो"
      }
      has("mausam", "मौसम", "weather") -> {
        val city = (c.getSharedPreferences("j", 0).getString("city", "") ?: "").ifBlank { "Delhi" }
        val g = org.json.JSONObject(Net.get("https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(city) + "&count=1")).getJSONArray("results").getJSONObject(0)
        val w = org.json.JSONObject(Net.get("https://api.open-meteo.com/v1/forecast?latitude=" + g.getDouble("latitude") + "&longitude=" + g.getDouble("longitude") + "&current=temperature_2m,precipitation&timezone=auto")).getJSONObject("current")
        city + " में अभी " + w.getDouble("temperature_2m").toInt() + " डिग्री है" + (if (w.getDouble("precipitation") > 0) ", बारिश हो रही है" else "")
      }
      has("khabar", "खबर", "news", "समाचार") -> {
        val x = Net.get("https://news.google.com/rss?hl=hi&gl=IN&ceid=IN:hi")
        val ts = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>").findAll(x).map { it.groupValues[1].substringBeforeLast(" - ") }.drop(1).take(3).toList()
        if (ts.isEmpty()) "अभी खबरें नहीं मिलीं" else "सुनो. " + ts.joinToString(". ")
      }
      has("yaad rakho", "याद रखो") -> {
        val p = c.getSharedPreferences("j", 0); val f = Regex("(?:ki|कि) (.*)").find(t)?.groupValues?.get(1) ?: t
        p.edit().putString("mem", ((p.getString("mem", "") ?: "") + "\n" + f).takeLast(1500)).apply(); "ठीक है, याद रख लिया"
      }
      has("bhool jao", "भूल जाओ") -> { c.getSharedPreferences("j", 0).edit().putString("mem", "").apply(); "ठीक है, सब भूल गया" }
      has("torch", "टॉर्च", "flashlight") -> {
        val on = !has("band", "बंद", " off"); val cm = c.getSystemService(CameraManager::class.java); cm.setTorchMode(cm.cameraIdList[0], on)
        if (on) "टॉर्च जला दी" else "टॉर्च बंद"
      }
      has("volume") && has("badha", "बढ़ा", " up") -> { c.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); "आवाज़ बढ़ा दी" }
      has("volume") && has("kam", "कम", "down") -> { c.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); "आवाज़ कम कर दी" }
      has("next song", "next gana", "अगला गाना") -> { media(c, KeyEvent.KEYCODE_MEDIA_NEXT); "अगला गाना" }
      has("pause", "gana roko", "gaana roko", "गाना रोको") -> { media(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); "ठीक है" }
      has("peeche jao", "पीछे जाओ", "go back") -> if (a == null) need else { a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); "पीछे आ गया" }
      has("home jao", "होम जाओ", "go home") -> if (a == null) need else { a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); "होम पर हूँ" }
      has("notification padho", "notifications padho", "notification padh", "नोटिफिकेशन पढ़ो") ->
        if (JarvisNotif.list.isEmpty()) "अभी कोई नई notification नहीं है, या Notification access बंद है" else JarvisNotif.list.takeLast(5).joinToString(". ")
      has("kaun si app", "कौन सी ऐप", "konsi app", "which app") -> {
        if (a == null) need else {
          val home = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
          if (JarvisAccess.pkg == home) "तुम होम स्क्रीन पर हो" else "अभी " + label(c, JarvisAccess.pkg) + " खुला है"
        }
      }
      has("kholo", "खोलो", "khol do", "खोल दो", "open ") -> openApp(c, s, a)
      else -> Skills.run(t)
    } } catch (e: Exception) { "वो नहीं हो पाया: " + (e.message ?: "").take(60) }
  }

  private fun nums(s: String) = Regex("\\d+").findAll(s).map { it.value.toInt() }.toList()
  private fun number(c: Context, name: String): String? = c.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%$name%"), null)?.use { if (it.moveToFirst()) it.getString(0) else null }

  private fun media(c: Context, k: Int) {
    val am = c.getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k))
  }

  private fun openApp(c: Context, s: String, a: JarvisAccess?): String? {
    val pm = c.packageManager
    val m = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
      .firstOrNull { val l = it.loadLabel(pm).toString().lowercase(); l.isNotEmpty() && l in s } ?: return null
    val pkg = m.activityInfo.packageName; val lab = m.loadLabel(pm).toString()
    c.startActivity(pm.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    Thread.sleep(900)
    if (a == null || JarvisAccess.pkg == pkg) return "ठीक है, $lab खोल रहा हूँ"
    a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); Thread.sleep(800)
    var n: AccessibilityNodeInfo? = a.rootInActiveWindow?.findAccessibilityNodeInfosByText(lab)?.firstOrNull()
    while (n != null && !n.isClickable) n = n.parent
    if (n != null) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return "ठीक है, $lab खोल दिया" }
    return "$lab नहीं खुल पाया, Display over apps permission दो"
  }
}
