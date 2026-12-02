package com.jarvis.app
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GitHub {
  private fun hd(p: SharedPreferences) = mapOf("Authorization" to "Bearer " + (p.getString("gh_token", "") ?: ""), "Accept" to "application/vnd.github+json")
  private fun api(p: SharedPreferences, m: String, path: String, body: JSONObject? = null) = JSONObject(Net.api(m, "https://api.github.com/repos/" + p.getString("gh_repo", "") + path, body?.toString(), hd(p)))
  private fun say(t: String) { JarvisService.announce?.invoke(t) }
  private fun err(e: Exception) { JarvisService.post("err", "GitHub: " + (e.message ?: "").take(200)) }

  fun change(c: Context, req: String): String {
    val p = c.getSharedPreferences("j", 0)
    if ((p.getString("gh_token", "") ?: "").isBlank() || (p.getString("gh_repo", "") ?: "").isBlank()) return "settings में GitHub token और owner/repo डालो"
    Thread { try { plan(c, p, req) } catch (e: Exception) { err(e) } }.start()
    return "ठीक है, code देख रहा हूँ, थोड़ा टाइम लगेगा"
  }

  private fun plan(c: Context, p: SharedPreferences, req: String, brIn: String? = null, attempt: Int = 0) {
    val br = brIn ?: (p.getString("gh_branch", "") ?: "").ifBlank { "main" }
    val head = api(p, "GET", "/git/ref/heads/$br").getJSONObject("object").getString("sha")
    val tree = api(p, "GET", "/git/trees/$head?recursive=1").getJSONArray("tree")
    val paths = (0 until tree.length()).map { tree.getJSONObject(it).getString("path") }.filter { (it.startsWith("app/") && Regex("\\.(kt|xml|gradle)$").containsMatchIn(it)) || it == ".github/workflows/build.yml" }
    val pick = Net.chat(p, listOf("user" to "काम: $req\nफाइलें:\n" + paths.joinToString("\n") + "\nजो फाइलें पढ़नी या बदलनी हैं (max 5) उनकी JSON array दो, सिर्फ़ JSON।"), system = "तुम Android Kotlin engineer हो।", temp = 0.1, maxTok = 1000)
    val files = JSONArray(Regex("\\[[\\s\\S]*\\]").find(pick)!!.value)
    val src = StringBuilder()
    for (i in 0 until minOf(5, files.length())) {
      val f = files.getString(i)
      if (f in paths) src.append("=== $f ===\n").append(Net.api("GET", "https://api.github.com/repos/" + p.getString("gh_repo", "") + "/contents/$f?ref=$br", null, hd(p) + ("Accept" to "application/vnd.github.raw"))).append("\n")
    }
    val out = Net.chat(p, listOf("user" to "काम: $req\n\nमौजूदा फाइलें:\n$src\nजवाब सिर्फ़ JSON: {\"say\":\"एक छोटा Hinglish वाक्य: क्या बदलोगे\",\"slug\":\"short-name\",\"files\":[{\"path\":\"...\",\"content\":\"पूरी फाइल\"}]}। सिर्फ़ बदली हुई फाइलें दो, हर फाइल पूरी compilable हो, snippet नहीं। secrets या keys कभी मत लिखो।"),
      system = "तुम Kotlin Android engineer हो। सिर्फ़ valid JSON दो।", temp = 0.2, maxTok = 8000, role = "code")
    val j = JSONObject(Regex("\\{[\\s\\S]*\\}").find(out)!!.value)
    val fs = j.getJSONArray("files"); val sy = j.optString("say", "बदलाव तैयार है")
    val target = if (brIn != null || p.getString("gh_main", "") == "yes") br else "jarvis/" + j.optString("slug", "change").replace(Regex("[^a-z0-9-]"), "-")
    if (attempt > 0) { commit(c, p, br, head, fs, sy, target, attempt); return }
    Agent.pending = { Agent.pending = null; Thread { try { commit(c, p, br, head, fs, sy, target) } catch (e: Exception) { err(e) } }.start(); "ठीक है, commit कर रहा हूँ" }
    say("$sy। कर दूँ? हाँ बोलो")
  }

  private fun commit(c: Context, p: SharedPreferences, br: String, head: String, fs: JSONArray, msg: String, target: String, attempt: Int = 0) {
    val base = api(p, "GET", "/git/commits/$head").getJSONObject("tree").getString("sha")
    val items = JSONArray()
    for (i in 0 until fs.length()) { val f = fs.getJSONObject(i); items.put(JSONObject().put("path", f.getString("path")).put("mode", "100644").put("type", "blob").put("content", f.getString("content"))) }
    val tr = api(p, "POST", "/git/trees", JSONObject().put("base_tree", base).put("tree", items)).getString("sha")
    val cm = api(p, "POST", "/git/commits", JSONObject().put("message", "Jarvis: $msg").put("tree", tr).put("parents", JSONArray().put(head))).getString("sha")
    if (target == br) api(p, "PATCH", "/git/refs/heads/$br", JSONObject().put("sha", cm)) else api(p, "POST", "/git/refs", JSONObject().put("ref", "refs/heads/$target").put("sha", cm))
    p.edit().putString("gh_last", cm).putString("gh_lastbr", target).apply()
    say("commit हो गया, build देख रहा हूँ"); watch(c, p, cm, attempt)
  }

  private fun watch(c: Context, p: SharedPreferences, sha: String, attempt: Int = 0) {
    val t0 = System.currentTimeMillis(); var said = false
    while (System.currentTimeMillis() - t0 < 900000) {
      Thread.sleep(15000)
      try {
        val runs = api(p, "GET", "/actions/runs?head_sha=$sha").getJSONArray("workflow_runs"); if (runs.length() == 0) continue
        val r = runs.getJSONObject(0)
        if (!said) { said = true; say("build चल रही है") }
        if (r.getString("status") == "completed") {
          if (r.getString("conclusion") == "success") {
            say("APK ready है, update कर दूँ? हाँ बोलो")
            Agent.pending = { Agent.pending = null; Thread { try { install(c, p) } catch (e: Exception) { err(e) } }.start(); "डाउनलोड कर रहा हूँ" }
          } else {
            val jobs = api(p, "GET", "/actions/runs/" + r.getLong("id") + "/jobs").getJSONArray("jobs"); var why = "log देखो"; var jid = 0L
            for (i in 0 until jobs.length()) { if (jobs.getJSONObject(i).optString("conclusion") == "failure") jid = jobs.getJSONObject(i).getLong("id"); val st = jobs.getJSONObject(i).optJSONArray("steps") ?: continue; for (k in 0 until st.length()) if (st.getJSONObject(k).optString("conclusion") == "failure") why = st.getJSONObject(k).getString("name") }
            val errs = try { if (jid != 0L) buildLog(p, jid) else "" } catch (e: Exception) { "" }
            if (attempt < 3 && errs.isNotBlank()) { say("build फेल हुई, खुद ठीक करने की कोशिश " + (attempt + 1)); plan(c, p, "build फेल हुई। इन errors को ठीक करो:\n" + errs, p.getString("gh_lastbr", "main"), attempt + 1) } else say("build फेल हुई: $why")
          }
          return
        }
      } catch (e: Exception) { }
    }
    say("build का इंतज़ार बहुत लंबा हो गया")
  }

  private fun buildLog(p: SharedPreferences, jid: Long): String {
    val cn = URL("https://api.github.com/repos/" + p.getString("gh_repo", "") + "/actions/jobs/$jid/logs").openConnection() as HttpURLConnection
    cn.instanceFollowRedirects = false; cn.setRequestProperty("Authorization", "Bearer " + p.getString("gh_token", ""))
    val loc = if (cn.responseCode in 300..399) cn.getHeaderField("Location") else null
    val txt = String((if (loc != null) URL(loc).openStream() else cn.inputStream).use { it.readBytes() })
    return txt.lines().filter { it.contains("e: ") || it.contains("error:") || it.contains("What went wrong") }.takeLast(15).joinToString("\n").take(3000)
  }

  fun updateNow(c: Context): String {
    val p = c.getSharedPreferences("j", 0)
    Thread { try { install(c, p) } catch (e: Exception) { err(e) } }.start(); return "ठीक है, नया APK डाउनलोड कर रहा हूँ"
  }

  private fun install(c: Context, p: SharedPreferences) {
    val id = api(p, "GET", "/releases/latest").getJSONArray("assets").getJSONObject(0).getLong("id")
    val cn = URL("https://api.github.com/repos/" + p.getString("gh_repo", "") + "/releases/assets/$id").openConnection() as HttpURLConnection
    cn.instanceFollowRedirects = false; cn.setRequestProperty("Authorization", "Bearer " + p.getString("gh_token", "")); cn.setRequestProperty("Accept", "application/octet-stream")
    val loc = if (cn.responseCode in 300..399) cn.getHeaderField("Location") else null
    val ins = if (loc != null) URL(loc).openStream() else cn.inputStream
    val pi = c.packageManager.packageInstaller; val sid = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)); val s = pi.openSession(sid)
    s.openWrite("app", 0, -1).use { o -> ins.use { it.copyTo(o) }; s.fsync(o) }
    val act = "com.jarvis.app.INSTALL"
    val rcv = object : BroadcastReceiver() {
      override fun onReceive(x: Context, i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
          @Suppress("DEPRECATION") val it2 = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT); if (it2 != null) x.startActivity(it2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
      }
    }
    if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(rcv, IntentFilter(act), 2) else c.registerReceiver(rcv, IntentFilter(act))
    s.commit(PendingIntent.getBroadcast(c, sid, Intent(act).setPackage(c.packageName), PendingIntent.FLAG_MUTABLE).intentSender)
    say("Install दबा दो, update हो जाएगा")
  }

  fun undo(c: Context): String {
    val p = c.getSharedPreferences("j", 0); val last = p.getString("gh_last", "") ?: ""; val br = p.getString("gh_lastbr", "") ?: ""
    if (last.isBlank()) return "वापस करने लायक कोई Jarvis बदलाव नहीं मिला"
    Thread {
      try {
        val cur = api(p, "GET", "/git/ref/heads/$br").getJSONObject("object").getString("sha")
        val par = api(p, "GET", "/git/commits/$last").getJSONArray("parents").getJSONObject(0).getString("sha")
        val tr = api(p, "GET", "/git/commits/$par").getJSONObject("tree").getString("sha")
        val cm = api(p, "POST", "/git/commits", JSONObject().put("message", "Jarvis: revert " + last.take(7)).put("tree", tr).put("parents", JSONArray().put(cur))).getString("sha")
        api(p, "PATCH", "/git/refs/heads/$br", JSONObject().put("sha", cm)); p.edit().putString("gh_last", "").apply()
        say("पिछला बदलाव वापस कर दिया, build देख रहा हूँ"); watch(c, p, cm)
      } catch (e: Exception) { err(e) }
    }.start()
    return "ठीक है, revert कर रहा हूँ"
  }
}
