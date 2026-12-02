package com.jarvis.app
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
  private val acc = 0xFFFF8C1A.toInt(); private val dim = 0xFFA06A2C.toInt(); private val bg = 0xFF05060A.toInt(); private val card = 0xFF0E1018.toInt()
  private lateinit var ttl: TextView; private lateinit var orb: OrbView; private lateinit var st: TextView; private lateinit var tr: TextView
  private lateinit var chat: LinearLayout; private lateinit var sc: ScrollView; private lateinit var btn: Button; private lateinit var panel: ScrollView

  private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
  private fun tv(s: String, sz: Float = 14f, c: Int = acc) = TextView(this).apply { text = s; textSize = sz; setTextColor(c); typeface = Typeface.MONOSPACE }
  private fun box(border: Int) = GradientDrawable().apply { setColor(card); cornerRadius = dp(12).toFloat(); setStroke(dp(1), border) }

  private fun bubble(s: String, border: Int) {
    val t = tv(s, 14f, 0xFFEEEEEE.toInt()); t.setPadding(dp(12), dp(8), dp(12), dp(8)); t.background = box(border)
    val lp = LinearLayout.LayoutParams(-2, -2); lp.setMargins(0, dp(4), 0, dp(4)); chat.addView(t, lp); sc.post { sc.fullScroll(View.FOCUS_DOWN) }
  }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALENDAR, "android.permission.READ_MEDIA_VIDEO", Manifest.permission.READ_EXTERNAL_STORAGE, "android.permission.BLUETOOTH_CONNECT", Manifest.permission.READ_CALL_LOG, "android.permission.READ_MEDIA_IMAGES"), 1)
    val p = getSharedPreferences("j", 0)
    val root = FrameLayout(this); root.setBackgroundColor(bg)
    val main = LinearLayout(this); main.orientation = LinearLayout.VERTICAL; main.setPadding(dp(12), dp(36), dp(12), dp(12))
    val bar = LinearLayout(this); val title = tv(getSharedPreferences("j", 0).getString("title", "J.A.R.V.I.S") ?: "J.A.R.V.I.S", 20f); ttl = title; val gear = tv("⚙", 24f)
    bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f)); bar.addView(gear)
    orb = OrbView(this); st = tv("IDLE", 14f, dim); tr = tv("", 13f, 0xFFCCCCCC.toInt())
    st.gravity = Gravity.CENTER; tr.gravity = Gravity.CENTER
    chat = LinearLayout(this); chat.orientation = LinearLayout.VERTICAL; sc = ScrollView(this); sc.addView(chat)
    btn = Button(this).apply { setTextColor(bg); setBackgroundColor(acc); typeface = Typeface.MONOSPACE }
    main.addView(bar); main.addView(orb, LinearLayout.LayoutParams(-1, 0, 3f)); main.addView(st); main.addView(tr)
    main.addView(sc, LinearLayout.LayoutParams(-1, 0, 2f)); main.addView(btn, LinearLayout.LayoutParams(-1, dp(56)))
    panel = ScrollView(this); panel.setBackgroundColor(bg); panel.visibility = View.GONE
    val form = LinearLayout(this); form.orientation = LinearLayout.VERTICAL; form.setPadding(dp(16), dp(40), dp(16), dp(16)); panel.addView(form)
    form.addView(tv("SETTINGS", 20f))
    val fields = linkedMapOf("name" to "तुम्हारा नाम", "wake" to "Wake word (Latin letters)", "gemini" to "Gemini API key", "groq" to "Groq API key", "eleven" to "ElevenLabs API key", "voice" to "ElevenLabs Voice ID", "openrouter" to "OpenRouter API key (optional)", "sos_nums" to "SOS नंबर (comma से अलग)", "brief" to "Morning brief समय HH:MM", "mem" to "Memory (याद रखे तथ्य)", "gm_code" to "Code/GitHub model (auto)", "ig_id" to "Instagram business ID", "ig_token" to "Instagram token", "fb_page" to "Facebook page ID", "fb_token" to "Facebook token", "pin" to "Risky actions का PIN (optional)", "trusted" to "Find-my-phone भरोसेमंद नंबर", "yt_cid" to "YouTube Client ID", "yt_secret" to "YouTube Client Secret", "gh_token" to "GitHub token", "gh_repo" to "GitHub owner/repo", "gh_main" to "Commit सीधे main पर? yes/no", "city" to "शहर (मौसम के लिए)", "limits" to "Limits: instagram=45,youtube=60")
    val ed = HashMap<String, EditText>()
    for ((k, hint) in fields) {
      val e = EditText(this); e.hint = hint; e.setText(p.getString(k, if (k == "wake") "jarvis" else "")); e.setTextColor(0xFFEEEEEE.toInt()); e.setHintTextColor(dim); e.typeface = Typeface.MONOSPACE; e.setSingleLine()
      form.addView(e); ed[k] = e
    }
    val paste = Button(this).apply { text = "Paste Voice ID from clipboard" }
    paste.setOnClickListener { val c = getSystemService(android.content.ClipboardManager::class.java).primaryClip; ed["voice"]!!.setText(c?.getItemAt(0)?.text?.toString()?.trim() ?: "") }
    val save = Button(this).apply { text = "SAVE + TEST VOICE" }
    save.setOnClickListener {
      val snap = org.json.JSONObject(); p.all.forEach { (k, v) -> if (v is String && k != "undo") snap.put(k, v) }
      val st0 = org.json.JSONArray(p.getString("undo", "[]")); st0.put(snap); val tr0 = org.json.JSONArray(); for (i in maxOf(0, st0.length() - 10) until st0.length()) tr0.put(st0.get(i)); p.edit().putString("undo", tr0.toString()).apply()
      val e = p.edit(); ed.forEach { (k, v) -> e.putString(k, v.text.toString().trim()) }; e.apply()
      bubble("⚙ सेव हुआ, voice test चल रहा है…", dim)
      Thread {
        try { Net.play(Net.eleven(this, p, "हाँ यार, ये मेरी आवाज़ है")); runOnUiThread { bubble("✅ Voice OK", acc) } }
        catch (x: Exception) { runOnUiThread { bubble("⚠️ Voice: " + x.message, 0xFFFF4444.toInt()) } }
      }.start()
      panel.visibility = View.GONE
    }
    val undo = Button(this).apply { text = "UNDO LAST SAVE" }
    undo.setOnClickListener {
      val st = org.json.JSONArray(p.getString("undo", "[]"))
      if (st.length() == 0) { bubble("⚙ undo खाली है", dim) } else {
        val o = st.getJSONObject(st.length() - 1); val e = p.edit(); val keys = o.keys()
        while (keys.hasNext()) { val k = keys.next(); e.putString(k, o.getString(k)); ed[k]?.setText(o.getString(k)) }
        val ns = org.json.JSONArray(); for (i in 0 until st.length() - 1) ns.put(st.get(i)); e.putString("undo", ns.toString()); e.apply(); bubble("⚙ पिछली settings वापस आ गईं", acc)
      }
    }
    val chk = Button(this).apply { text = "CHECK (diagnostics)" }
    chk.setOnClickListener { android.app.AlertDialog.Builder(this).setMessage(Diag.report(this)).setPositiveButton("OK", null).show() }
    val rst = Button(this).apply { text = "RESET UI" }
    rst.setOnClickListener { getSharedPreferences("j", 0).edit().remove("orb_color").remove("orb_prev").remove("title").apply(); orb.color = 0xFFFF8C1A.toInt(); ttl.text = "J.A.R.V.I.S" }
    val lg = Button(this).apply { text = "ACTIVITY LOG" }
    lg.setOnClickListener { val f = java.io.File(filesDir, "activity.txt"); android.app.AlertDialog.Builder(this).setMessage(if (f.exists()) f.readLines().takeLast(60).joinToString("\n") else "खाली").setPositiveButton("OK", null).show() }
    form.addView(paste); form.addView(save); form.addView(undo); form.addView(chk); form.addView(rst); form.addView(lg)
    form.addView(tv("PERMISSIONS", 16f))
    for ((lbl, act) in listOf("1. Accessibility (phone control)" to android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, "2. Notification access" to "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", "3. Display over apps" to android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "4. Usage access" to android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS, "5. Install unknown apps" to android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "6. Write settings" to android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, "7. All files access" to android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "8. DND access" to android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "9. Battery unrestricted" to android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, "10. App info (Restricted settings: ⋮ menu → Allow restricted settings)" to android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)) {
      val bt = Button(this).apply { text = lbl }
      bt.setOnClickListener { startActivity(Intent(act).apply { if (act.contains("OVERLAY") || act.contains("UNKNOWN_APP") || act.contains("WRITE_SETTINGS") || act.contains("ALL_FILES") || act.contains("DETAILS")) data = android.net.Uri.parse("package:$packageName") }) }
      form.addView(bt)
    }
    root.addView(main, FrameLayout.LayoutParams(-1, -1)); root.addView(panel, FrameLayout.LayoutParams(-1, -1)); setContentView(root)
    gear.setOnClickListener { panel.visibility = if (panel.visibility == View.GONE) View.VISIBLE else View.GONE }
    orb.setOnClickListener { if (!JarvisService.running) toggle() else if (orb.state == "SPEAKING") Net.stopPlay() else JarvisService.wakeReq = true }
    btn.setOnClickListener { toggle() }
    refreshBtn()
  }

  private fun toggle() {
    val i = Intent(this, JarvisService::class.java)
    if (JarvisService.running) { stopService(i); JarvisService.running = false } else { startForegroundService(i); JarvisService.running = true }
    refreshBtn()
  }
  private fun refreshBtn() { btn.text = if (JarvisService.running) "STOP" else "START" }

  override fun onResume() {
    super.onResume(); refreshBtn(); orb.color = getSharedPreferences("j", 0).getInt("orb_color", orb.color)
    JarvisService.ui = { k, t ->
      when (k) {
        "state" -> { orb.state = t; st.text = t; if (t == "IDLE" || t == "LISTENING") orb.emoji = "" }
        "emoji" -> orb.emoji = t
        "lvl" -> orb.level = t.toFloatOrNull() ?: 0f
        "tr" -> tr.text = t
        "user" -> bubble(t, dim)
        "bot" -> bubble(t, acc)
        "ui" -> {
          val q = getSharedPreferences("j", 0)
          if (t.startsWith("chat:")) { sc.visibility = if (t == "chat:on") View.VISIBLE else View.GONE } else if (t.startsWith("title:")) { ttl.text = t.substring(6); q.edit().putString("title", t.substring(6)).apply() } else if (t == "undo") orb.color = q.getInt("orb_prev", orb.color) else { q.edit().putInt("orb_prev", orb.color).apply(); orb.color = t.removePrefix("color:").toInt() }
          q.edit().putInt("orb_color", orb.color).apply()
        }
        "err" -> { getSharedPreferences("j", 0).edit().putString("last_err", t.take(150)).apply(); orb.state = "ERROR"; st.text = "⚠️ ERROR"; bubble("⚠️ $t", 0xFFFF4444.toInt()); refreshBtn() }
      }
    }
  }
  override fun onPause() { JarvisService.ui = null; super.onPause() }
}
