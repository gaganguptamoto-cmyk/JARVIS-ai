package com.jarvis.app
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object Skills {
  private var wv: WebView? = null
  private const val PRE = "var jarvis={list:[],add:function(r,f){this.list.push([r,f])},run:function(t){for(var i=0;i<this.list.length;i++){try{if(this.list[i][0].test(t))return String(this.list[i][1](t));}catch(e){}}return null;}};"

  fun init(c: Context) {
    Handler(Looper.getMainLooper()).post {
      val w = WebView(c.applicationContext); w.settings.javaScriptEnabled = true
      w.webViewClient = object : WebViewClient() {
        override fun onPageFinished(v: WebView, u: String) { File(c.filesDir, "skills").listFiles()?.forEach { v.evaluateJavascript("try{" + it.readText() + "}catch(e){}", null) } }
      }
      wv = w; w.loadDataWithBaseURL(null, "<html><script>$PRE</script></html>", "text/html", "utf-8", null)
    }
  }

  private fun ev(js: String): String? {
    val l = CountDownLatch(1); var out: String? = null
    Handler(Looper.getMainLooper()).post { val w = wv; if (w == null) l.countDown() else w.evaluateJavascript(js) { out = it; l.countDown() } }
    l.await(3, TimeUnit.SECONDS); return out
  }

  fun run(t: String): String? {
    val r = ev("jarvis.run(" + JSONObject.quote(t) + ")") ?: return null
    return if (r == "null") null else try { JSONArray("[$r]").getString(0) } catch (e: Exception) { null }
  }

  fun create(c: Context, req: String): String {
    Thread {
      try {
        val p = c.getSharedPreferences("j", 0)
        val code = Net.chat(p, listOf("user" to "JavaScript skill लिखो: $req\nformat: jarvis.add(/regex/i, function(text){ return \"जवाब\"; }); सिर्फ़ pure JS, कोई network या DOM नहीं, return एक Hinglish string। सिर्फ़ code दो।"),
          system = "तुम JS engineer हो। सिर्फ़ code दो, markdown fence नहीं।", temp = 0.2, maxTok = 1500).replace(Regex("```[a-z]*"), "").trim()
        val chk = ev("(function(){try{new Function('jarvis'," + JSONObject.quote(code) + ");return 'ok'}catch(e){return 'err '+e}})()") ?: ""
        if (!chk.contains("ok")) { JarvisService.announce?.invoke("skill में गलती थी, फिर से बोलो"); return@Thread }
        val d = File(c.filesDir, "skills"); d.mkdirs(); File(d, "s" + System.currentTimeMillis() + ".js").writeText(code)
        ev("try{" + code + "}catch(e){}"); JarvisService.announce?.invoke("skill बन गई, अभी से चलेगी")
      } catch (e: Exception) { JarvisService.post("err", "Skill: " + (e.message ?: "").take(150)) }
    }.start()
    return "ठीक है, skill बना रहा हूँ"
  }
}
