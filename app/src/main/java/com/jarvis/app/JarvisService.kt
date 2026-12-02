package com.jarvis.app
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.usage.UsageStatsManager
import android.provider.Telephony
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.*
import android.view.View
import android.view.WindowManager
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

class JarvisService : Service() {
  companion object {
    @Volatile var running = false
    var ui: ((String, String) -> Unit)? = null
    @Volatile var announce: ((String) -> Unit)? = null
    @Volatile var wakeReq = false
    @Volatile var lastUse = System.currentTimeMillis()
    var appCtx: Context? = null
    fun post(k: String, t: String) {
      if (k == "user" || k == "bot" || k == "err") appCtx?.let { try { File(it.filesDir, "activity.txt").appendText(SimpleDateFormat("d MMM HH:mm:ss", Locale.US).format(Date()) + " [" + k + "] " + t.replace("\n", " ").take(300) + "\n") } catch (e: Exception) {} }
      Handler(Looper.getMainLooper()).post { ui?.invoke(k, t) }
    }
  }
  private val h = Handler(Looper.getMainLooper())
  @Volatile private var alive = false
  private var sr: SpeechRecognizer? = null
  private var ov: View? = null
  @Volatile private var busy = false
  private val lastAlert = HashMap<String, Long>()
  @Volatile private var followUntil = 0L
  private fun dingMute(on: Boolean) {
    try { val am = getSystemService(AudioManager::class.java); for (s in intArrayOf(AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)) am.adjustStreamVolume(s, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0) } catch (e: Exception) {}
  }
  private val recvs = ArrayList<BroadcastReceiver>()
  private val tick = object : Runnable { override fun run() { Thread { try { usage() } catch (e: Exception) {}; try { Brief.check(this@JarvisService) } catch (e: Exception) {}; try { Triggers.tick(this@JarvisService) } catch (e: Exception) {}; try { Free.check(this@JarvisService) } catch (e: Exception) {} }.start(); if (alive) h.postDelayed(this, 60000) } }

  private fun reg(r: BroadcastReceiver, f: IntentFilter) { recvs.add(r); if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_EXPORTED) else registerReceiver(r, f) }

  private fun alert(key: String, text: String, gap: Long = 600000) {
    val now = System.currentTimeMillis(); if (now - (lastAlert[key] ?: 0L) < gap) return; lastAlert[key] = now
    post("bot", "🚨 $text")
    val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); if (busy || hr >= 23 || hr < 7) return
    Thread { busy = true; say(text); busy = false; post("state", "IDLE") }.start()
  }

  private fun startMonitor() {
    reg(object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
      val lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / maxOf(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
      val tmp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10; val plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
      if (lv <= 15 && !plug) alert("bat", "बैटरी सिर्फ़ $lv परसेंट है, चार्जर लगा दो")
      if (lv >= 100 && plug) alert("full", "बैटरी फुल हो गई, चार्जर हटा दो", 3600000)
      if (tmp >= 42) alert("hot", "फोन $tmp डिग्री पर गर्म है, थोड़ा आराम दो")
    } }, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    reg(object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
      for (m in Telephony.Sms.Intents.getMessagesFromIntent(i)) {
        val b = m.messageBody ?: ""; alert("sms" + System.nanoTime(), "नया SMS आया: " + b.take(120), 0); Triggers.fire(c, "sms", b); Money.sms(c, b)
        if (b.lowercase().contains("jarvis ring") && (p.getString("trusted", "") ?: "").split(",").any { it.isNotBlank() && (m.originatingAddress ?: "").endsWith(it.trim().takeLast(10)) }) Tools.ring(c)
      }
    } }, IntentFilter("android.provider.Telephony.SMS_RECEIVED"))
    reg(object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
      when (i.action) {
        Intent.ACTION_POWER_CONNECTED -> Triggers.fire(c, "power_on"); Intent.ACTION_POWER_DISCONNECTED -> Triggers.fire(c, "power_off")
        Intent.ACTION_AIRPLANE_MODE_CHANGED -> Triggers.fire(c, "airplane"); Intent.ACTION_HEADSET_PLUG -> Triggers.fire(c, "headset"); "android.bluetooth.device.action.ACL_CONNECTED" -> Triggers.fire(c, "bluetooth")
        Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> Triggers.fire(c, "screen_on")
        "android.intent.action.PHONE_STATE" -> if (i.getStringExtra("state") == "RINGING") { alert("call", "कोई call आ रही है", 20000); Triggers.fire(c, "call") }
      }
    } }, IntentFilter().apply { addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED); addAction(Intent.ACTION_HEADSET_PLUG); addAction("android.bluetooth.device.action.ACL_CONNECTED"); addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT); addAction("android.intent.action.PHONE_STATE") })
    h.postDelayed(tick, 15000)
  }

  private fun usage() {
    val lim = p.getString("limits", "") ?: ""; if (lim.isBlank()) return
    val um = getSystemService(UsageStatsManager::class.java); val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0)
    val st = um.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, System.currentTimeMillis()) ?: return
    val lm = lim.split(",").mapNotNull { val x = it.split("="); val m = x.getOrNull(1)?.trim()?.toIntOrNull(); if (m != null) x[0].trim().lowercase() to m else null }
    for (u in st) {
      val mins = (u.totalTimeInForeground / 60000).toInt(); if (mins == 0) continue; val lab = Phone.label(this, u.packageName).lowercase()
      for ((k, m) in lm) if (k.isNotEmpty() && k in lab && mins >= m) alert("lim$k", "आज $lab पर $mins मिनट हो गए, लिमिट $m मिनट की थी", 3600000)
    }
  }
  private var model: Model? = null
  private lateinit var p: SharedPreferences
  private val hist = ArrayList<Pair<String, String>>()

  override fun onBind(i: Intent?): IBinder? = null
  override fun onCreate() { super.onCreate(); p = getSharedPreferences("j", 0); appCtx = applicationContext; Skills.init(this) }

  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
    if (alive) return START_STICKY
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("j", "Jarvis", NotificationManager.IMPORTANCE_LOW))
    val stop = PendingIntent.getService(this, 0, Intent(this, JarvisService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
    val n = Notification.Builder(this, "j").setContentTitle("Jarvis").setContentText("सुन रहा हूँ").setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .addAction(android.R.drawable.ic_delete, "STOP", stop).build()
    if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1, n)
    alive = true; running = true; startMonitor(); announce = { t -> alert("gh" + System.nanoTime(), t, 0) }
    if (android.provider.Settings.canDrawOverlays(this)) try {
      ov = View(this); getSystemService(WindowManager::class.java).addView(ov, WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT))
    } catch (e: Exception) {}
    Thread { try { model = loadModel(); wake() } catch (e: Exception) { post("err", "Wake word: " + e.message) } }.start()
    return START_STICKY
  }

  override fun onDestroy() { dingMute(false); h.removeCallbacks(tick); recvs.forEach { try { unregisterReceiver(it) } catch (e: Exception) {} }; try { ov?.let { getSystemService(WindowManager::class.java).removeView(it) } } catch (e: Exception) {}; alive = false; running = false; sr?.destroy(); post("state", "IDLE"); super.onDestroy() }

  private fun loadModel(): Model {
    val dir = File(filesDir, "vosk"); val m = File(dir, "vosk-model-small-en-us-0.15")
    if (!File(m, "am").exists()) {
      dir.mkdirs(); var bytes = 0L
      ZipInputStream(URL("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip").openStream()).use { z ->
        var e = z.nextEntry
        while (e != null) {
          val out = File(dir, e.name)
          if (!out.canonicalPath.startsWith(dir.canonicalPath)) throw Exception("bad zip")
          if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); out.outputStream().use { o -> bytes += z.copyTo(o); post("state", "MODEL ${bytes / 1048576} MB") } }
          e = z.nextEntry
        }
      }
    }
    return Model(m.path)
  }

  private fun startWake() { Thread { try { wake() } catch (e: Exception) { post("err", "Wake word: " + e.message) } }.start() }

  private fun wake() {
    val m = model ?: return
    val w = (p.getString("wake", "jarvis") ?: "jarvis").lowercase().trim()
    val rec = Recognizer(m, 16000f, "[\"$w\", \"[unk]\"]")
    val mb = maxOf(AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 8000)
    val ar = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, mb)
    if (ar.state != AudioRecord.STATE_INITIALIZED) { post("err", "MIC नहीं मिला, mic permission दो"); rec.close(); return }
    post("state", "IDLE"); ar.startRecording()
    val b = ByteArray(4000); var hit = false
    while (alive && !hit) {
      if (wakeReq) { wakeReq = false; hit = true; break }
      val n = ar.read(b, 0, b.size); if (n < 0) break; if (n == 0) continue
      val s = if (rec.acceptWaveForm(b, n)) rec.result else rec.partialResult
      if (s.contains(w)) hit = true
    }
    ar.stop(); ar.release(); rec.close()
    if (hit && alive) {
      getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
      post("state", "WAKE"); h.post { listen() }
    }
  }

  private fun listen() {
    if (!alive) return
    busy = true; dingMute(true); post("state", "LISTENING"); post("tr", "")
    sr?.destroy(); val s = SpeechRecognizer.createSpeechRecognizer(this); sr = s
    var done = false; var last = ""
    val commit = Runnable { if (!done && last.isNotBlank()) { done = true; s.stopListening(); handle(last) } }
    s.setRecognitionListener(object : RecognitionListener {
      override fun onPartialResults(b: Bundle) {
        val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
        if (t != last) { last = t; post("tr", t); h.removeCallbacks(commit); h.postDelayed(commit, 900) }
      }
      override fun onResults(b: Bundle) {
        h.removeCallbacks(commit); if (done) return; done = true
        val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
        if (t.isBlank()) idle() else handle(t)
      }
      override fun onError(e: Int) { h.removeCallbacks(commit); if (done) return; done = true; if (System.currentTimeMillis() < followUntil && (e == 6 || e == 7)) h.postDelayed({ listen() }, 300) else idle() }
      override fun onRmsChanged(v: Float) { post("lvl", (v.coerceIn(0f, 10f) / 10f).toString()) }
      override fun onReadyForSpeech(b: Bundle?) {}
      override fun onBeginningOfSpeech() {}
      override fun onBufferReceived(b: ByteArray?) {}
      override fun onEndOfSpeech() {}
      override fun onEvent(t: Int, b: Bundle?) {}
    })
    s.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300))
  }

  private fun idle() { busy = false; dingMute(false); post("state", "IDLE"); post("lvl", "0"); if (alive) startWake() }

  private fun handle(t: String) {
    Thread {
      dingMute(false); Net.mute = false; wakeReq = false; lastUse = System.currentTimeMillis()
      post("user", t); post("state", "THINKING"); hist.add("user" to t)
      var ok = true; var any = false
      val ex = Executors.newFixedThreadPool(3); val q = LinkedBlockingQueue<Future<File>>(); val end = CompletableFuture<File>()
      val player = Thread {
        while (true) {
          val f = q.take(); if (f === end) break
          try { val file = f.get(); post("state", "SPEAKING"); post("lvl", "0.5"); Net.play(file); post("lvl", "0") }
          catch (e: Exception) { post("err", "आवाज़: " + ((e.cause ?: e).message ?: "unknown")) }
        }
      }
      player.start()
      val enq: (String) -> Unit = { s -> if (s.isNotBlank()) { any = true; q.put(ex.submit(Callable { Net.eleven(this, p, s) })) } }
      var finished = false
      Thread { Thread.sleep(1500); if (!any && !finished) try { q.put(ex.submit(Callable { Net.eleven(this, p, "हम्म, देखता हूँ") })) } catch (e: Exception) {} }.start()
      try {
        val fr = fast(t)
        val r = if (fr != null) { enq(fr); fr } else {
          val full = Net.chat(p, hist, system = Net.sys(p) + prefetch(t), on = enq)
          if (!any) full.split(Regex("(?<=[।.!?])\\s*")).forEach { enq(it) }
          full
        }
        hist.add("assistant" to r); while (hist.size > 10) hist.removeAt(0)
        post("bot", r)
      } catch (e: Exception) { ok = false; post("err", "LLM: " + e.message) }
      finished = true; q.put(end); player.join(); ex.shutdown()
      if (alive) { if (ok) { followUntil = System.currentTimeMillis() + 25000; h.post { listen() } } else idle() }
    }.start()
  }

  private fun prefetch(t: String): String {
    val s = t.lowercase(); var x = ""
    try {
      if (Regex("barish|chhata|umbrella|garmi|thand|pehnu|kapde|baahar|बारिश|छाता").containsMatchIn(s)) x += "\nअभी का मौसम: " + Phone.run(this, "mausam")
      if (Regex("headline|kya hua|duniya|समाचार").containsMatchIn(s)) x += "\nताज़ा खबरें: " + Phone.run(this, "khabar")
    } catch (e: Exception) {}
    return x
  }

  private fun say(t: String) {
    post("state", "SPEAKING"); post("lvl", "0.5")
    val ex = Executors.newFixedThreadPool(3)
    try {
      val fs = t.split(Regex("(?<=[।.!?])\\s*")).filter { it.isNotBlank() }.map { s -> ex.submit(Callable { Net.eleven(this, p, s) }) }
      for (f in fs) Net.play(f.get())
    } catch (e: Exception) { post("err", "आवाज़: " + ((e.cause ?: e).message ?: "unknown")) } finally { ex.shutdown(); post("lvl", "0") }
  }

  private fun fast(t: String): String? {
    Phone.run(this, t)?.let { return it }
    val s = t.lowercase(); val now = Date()
    return when {
      "kitne baje" in s || "कितने बजे" in s || "टाइम" in s -> "अभी " + SimpleDateFormat("h:mm a", Locale.US).format(now) + " हुए हैं"
      "battery" in s || "बैटरी" in s -> "बैटरी " + getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + " परसेंट है"
      "kaun sa din" in s || "कौन सा दिन" in s || "तारीख" in s -> "आज " + SimpleDateFormat("EEEE, d MMMM", Locale.US).format(now) + " है"
      else -> null
    }
  }
}
