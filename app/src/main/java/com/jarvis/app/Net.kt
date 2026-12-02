package com.jarvis.app
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaPlayer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object Net {
  private const val PERSONA = "तुम Jarvis हो, यूज़र के करीबी दोस्त जैसे, फोन पर बात कर रहे हो। बोलचाल की Hinglish बोलो (हिंदी शब्द देवनागरी में, English शब्द Roman में): अरे, हाँ यार, ओह, अच्छा, हम्म, चलो। 'कृपया', 'आपका स्वागत है', 'मैं आपकी सहायता कर सकता हूँ' कभी मत बोलो। पहले यूज़र की बात पर reaction दो, फिर जवाब। 1-2 छोटे वाक्य। emoji, markdown, list मत लिखो। जवाब सवाल पर खत्म करो मत। खुद को AI मत बताओ जब तक पूछा न जाए। समय बोलचाल में बोलो (साढ़े तीन बजे)।\nउदाहरण:\nयूज़र: आज बहुत थक गया\nJarvis: ओह यार, दिन भारी रहा लगता है। थोड़ा आराम कर लो, बाकी कल देखेंगे।\nयूज़र: भारत की राजधानी?\nJarvis: अरे दिल्ली है भाई, नई दिल्ली।\nयूज़र: मैंने नई bike ली\nJarvis: वाह यार, मुबारक हो! कौन सी ली, मज़ा आएगा चलाने में।"
  fun sys(p: SharedPreferences) = PERSONA + "\nअभी का समय: " + SimpleDateFormat("EEEE d MMMM h:mm a", Locale.US).format(Date()) + "\nयूज़र का नाम: " + p.getString("name", "") + "\nयाद रखे तथ्य:\n" + p.getString("mem", "")

  fun get(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection; c.connectTimeout = 8000; c.readTimeout = 15000
    return c.inputStream.use { String(it.readBytes()) }
  }

  fun http(url: String, body: String, h: Map<String, String>): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = 25000; c.doOutput = true
    c.setRequestProperty("Content-Type", "application/json")
    h.forEach { (k, v) -> c.setRequestProperty(k, v) }
    c.outputStream.use { it.write(body.toByteArray()) }
    val ok = c.responseCode < 400
    val data = (if (ok) c.inputStream else c.errorStream).use { it.readBytes() }
    if (!ok) throw Exception(String(data))
    return data
  }

  fun reason(m: String): String = when {
    "voice_not_found" in m -> "ये ID तुम्हारे account में नहीं मिली, पहले My Voices में add करो"
    "paid_plan_required" in m || "payment_required" in m -> "free plan में library voices API से नहीं चलतीं"
    "invalid_api_key" in m || "unauthorized" in m -> "ElevenLabs key गलत है"
    "quota" in m -> "ElevenLabs quota खत्म हो गया"
    else -> m.take(140)
  }

  fun eleven(ctx: Context, p: SharedPreferences, text: String): File {
    val key = p.getString("eleven", "") ?: ""; val voice = p.getString("voice", "") ?: ""
    if (key.isBlank() || voice.isBlank()) throw Exception("ElevenLabs key और Voice ID डालो")
    val b = JSONObject().put("text", text).put("model_id", "eleven_flash_v2_5").put("language_code", "hi")
      .put("voice_settings", JSONObject().put("stability", 0.4).put("style", 0.3).put("use_speaker_boost", true).put("speed", 1.1))
    val d = try { http("https://api.elevenlabs.io/v1/text-to-speech/$voice?output_format=mp3_22050_32", b.toString(), mapOf("xi-api-key" to key)) }
      catch (e: Exception) { throw Exception(reason(e.message ?: "network error")) }
    val f = File.createTempFile("tts", ".mp3", ctx.cacheDir); f.writeBytes(d); return f
  }

  @Volatile var mute = false; @Volatile private var curL: CountDownLatch? = null
  fun stopPlay() { mute = true; curL?.countDown() }
  fun play(f: File) {
    if (mute) { f.delete(); return }
    val l = CountDownLatch(1); curL = l; val m = MediaPlayer()
    try {
      m.setDataSource(f.path); m.setOnCompletionListener { l.countDown() }
      m.setOnErrorListener { _, _, _ -> l.countDown(); true }
      m.prepare(); m.start(); l.await(60, TimeUnit.SECONDS)
    } finally { m.release(); f.delete() }
  }

  fun api(m: String, url: String, body: String?, h: Map<String, String>): String {
    val c = URL(url).openConnection() as HttpURLConnection; c.requestMethod = m; c.connectTimeout = 10000; c.readTimeout = 30000
    h.forEach { (k, v) -> c.setRequestProperty(k, v) }
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    val ok = c.responseCode < 400; val d = (if (ok) c.inputStream else c.errorStream).use { it.readBytes() }
    if (!ok) throw Exception(String(d)); return String(d)
  }

  fun getH(url: String, h: Map<String, String> = emptyMap()): String {
    val c = URL(url).openConnection() as HttpURLConnection; c.connectTimeout = 8000; c.readTimeout = 15000
    h.forEach { (k, v) -> c.setRequestProperty(k, v) }
    return c.inputStream.use { String(it.readBytes()) }
  }

  fun stream(url: String, body: String, on: (String) -> Unit) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = 30000; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
    c.outputStream.use { it.write(body.toByteArray()) }
    if (c.responseCode >= 400) throw Exception(String(c.errorStream.readBytes()))
    c.inputStream.bufferedReader().forEachLine(on)
  }

  private val bad = Regex("image|tts|live|embed|audio|vision|aqa|robot|computer|guard|whisper|playai|orpheus|moderation|imagen|veo|safeguard")
  private val dead = HashMap<String, Long>()
  private val keyOf = mapOf("g" to "gemini", "q" to "groq", "o" to "openrouter")

  fun discover(p: SharedPreferences, prov: String) {
    val e = p.edit()
    when (prov) {
      "g" -> {
        val a = JSONObject(getH("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200&key=" + p.getString("gemini", ""))).getJSONArray("models"); val n = ArrayList<String>()
        for (i in 0 until a.length()) {
          val o = a.getJSONObject(i)
          if (o.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true) {
            val nm = o.getString("name").removePrefix("models/")
            if (nm.startsWith("gemini") && !bad.containsMatchIn(nm) && "exp" !in nm && "preview" !in nm) n.add(nm)
          }
        }
        val s = n.sortedDescending(); val best = s.firstOrNull { "flash-lite" in it } ?: s.firstOrNull { "flash" in it }
        if (best != null) e.putString("gm", best)
        val pro = s.firstOrNull { "pro" in it }; if (pro != null) e.putString("gm_code", pro)
      }
      "q" -> {
        val a = JSONObject(getH("https://api.groq.com/openai/v1/models", mapOf("Authorization" to "Bearer " + p.getString("groq", "")))).getJSONArray("data")
        val n = (0 until a.length()).map { a.getJSONObject(it).getString("id") }.filter { !bad.containsMatchIn(it) }
        val best = n.firstOrNull { "8b" in it && "instant" in it } ?: n.firstOrNull { "8b" in it } ?: n.firstOrNull()
        if (best != null) e.putString("qm", best)
      }
      else -> {
        val a = JSONObject(getH("https://openrouter.ai/api/v1/models")).getJSONArray("data")
        val n = (0 until a.length()).map { a.getJSONObject(it).getString("id") }.filter { it.endsWith(":free") && !bad.containsMatchIn(it) }
        val best = n.firstOrNull { "llama" in it } ?: n.firstOrNull { "gemma" in it } ?: n.firstOrNull()
        if (best != null) e.putString("om", best)
      }
    }
    e.apply()
  }

  private fun call(prov: String, p: SharedPreferences, hist: List<Pair<String, String>>, system: String, temp: Double, on: ((String) -> Unit)?, maxTok: Int, role: String): String {
    if (prov == "g") {
      val g = p.getString("gemini", "") ?: ""; val m = (if (role.isNotEmpty()) p.getString("gm_$role", "")?.ifBlank { null } else null) ?: p.getString("gm", "")?.ifBlank { null } ?: "gemini-flash-latest"
      val cs = JSONArray()
      hist.forEach { cs.put(JSONObject().put("role", if (it.first == "user") "user" else "model").put("parts", JSONArray().put(JSONObject().put("text", it.second)))) }
      val b = JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))).put("contents", cs)
        .put("generationConfig", JSONObject().put("temperature", temp).put("maxOutputTokens", maxTok).put("thinkingConfig", JSONObject().put("thinkingBudget", 0))).toString()
      if (on == null) {
        val r = JSONObject(String(http("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$g", b, emptyMap())))
        return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
      }
      val full = StringBuilder(); var buf = ""
      stream("https://generativelanguage.googleapis.com/v1beta/models/$m:streamGenerateContent?alt=sse&key=$g", b) { l ->
        if (l.startsWith("data:")) {
          val t = try { JSONObject(l.substring(5)).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text") } catch (e: Exception) { "" }
          full.append(t); buf += t
          while (true) {
            val mm = Regex("[।.!?]").find(buf, 6) ?: break
            val cut = mm.range.last + 1; on(buf.substring(0, cut).trim()); buf = buf.substring(cut)
          }
        }
      }
      if (buf.isNotBlank()) on(buf.trim())
      return full.toString().trim()
    }
    val groq = prov == "q"
    val url = if (groq) "https://api.groq.com/openai/v1/chat/completions" else "https://openrouter.ai/api/v1/chat/completions"
    val key = p.getString(keyOf[prov]!!, "") ?: ""
    val model = (if (groq) p.getString("qm", "") else p.getString("om", ""))?.ifBlank { null } ?: (if (groq) "llama-3.1-8b-instant" else "meta-llama/llama-3.3-70b-instruct:free")
    val ms = JSONArray().put(JSONObject().put("role", "system").put("content", system))
    hist.forEach { ms.put(JSONObject().put("role", it.first).put("content", it.second)) }
    val b = JSONObject().put("model", model).put("messages", ms).put("temperature", temp).put("max_tokens", maxTok)
    val r = JSONObject(String(http(url, b.toString(), mapOf("Authorization" to "Bearer $key"))))
    return r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
  }

  fun search(p: SharedPreferences, q: String): String {
    val g = p.getString("gemini", "") ?: ""
    if (g.isNotBlank()) try {
      val b = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", q + "\nHinglish में 2 छोटे वाक्य में बताओ, बिना markdown।")))))
        .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject()))).put("generationConfig", JSONObject().put("maxOutputTokens", 300))
      val r = JSONObject(String(http("https://generativelanguage.googleapis.com/v1beta/models/" + (p.getString("gm", "")?.ifBlank { null } ?: "gemini-flash-latest") + ":generateContent?key=$g", b.toString(), emptyMap())))
      return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
    } catch (e: Exception) { }
    val t = java.net.URLEncoder.encode(q, "UTF-8")
    val s = JSONObject(getH("https://hi.wikipedia.org/w/api.php?action=query&list=search&srsearch=$t&format=json&srlimit=1")).getJSONObject("query").getJSONArray("search")
    if (s.length() == 0) return "कुछ नहीं मिला"
    return JSONObject(getH("https://hi.wikipedia.org/api/rest_v1/page/summary/" + java.net.URLEncoder.encode(s.getJSONObject(0).getString("title"), "UTF-8"))).optString("extract", "कुछ नहीं मिला").take(300)
  }

  fun chat(p: SharedPreferences, hist: List<Pair<String, String>>, system: String = sys(p), temp: Double = 0.9, on: ((String) -> Unit)? = null, maxTok: Int = 300, only: String? = null, role: String = ""): String {
    val errs = ArrayList<String>()
    for (prov in listOf("g", "q", "o")) {
      if (only != null && prov != only) continue
      if ((p.getString(keyOf[prov]!!, "") ?: "").isBlank()) continue
      if (System.currentTimeMillis() - (dead[prov] ?: 0L) < 60000) continue
      var tries = 0
      while (tries < 2) {
        tries++
        try { return call(prov, p, hist, system, temp, on, maxTok, role) }
        catch (e: Exception) {
          val m = e.message ?: ""
          if (tries == 1 && Regex("404|410|not found|decommission|deprecat|no longer|does not exist|not supported", RegexOption.IGNORE_CASE).containsMatchIn(m)) {
            try { discover(p, prov) } catch (x: Exception) {}
            continue
          }
          errs.add(prov + ": " + m.take(80)); dead[prov] = System.currentTimeMillis(); break
        }
      }
    }
    throw Exception(if (errs.isEmpty()) "कोई LLM key नहीं मिली (Gemini, Groq या OpenRouter डालो)" else errs.joinToString(" | "))
  }
}
