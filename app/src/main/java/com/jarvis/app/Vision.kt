package com.jarvis.app
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.view.Display
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object Vision {
  fun screen(c: Context, q: String): String {
    val a = JarvisAccess.inst ?: return "पहले Accessibility चालू करो"
    if (Build.VERSION.SDK_INT < 30) return "ये Android 11+ पर चलता है"
    val p = c.getSharedPreferences("j", 0); val g = p.getString("gemini", "") ?: ""; if (g.isBlank()) return "Gemini key चाहिए"
    val l = CountDownLatch(1); var bmp: Bitmap? = null
    a.takeScreenshot(Display.DEFAULT_DISPLAY, c.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
      override fun onSuccess(r: AccessibilityService.ScreenshotResult) { bmp = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false); r.hardwareBuffer.close(); l.countDown() }
      override fun onFailure(e: Int) { l.countDown() }
    })
    l.await(5, TimeUnit.SECONDS); val b = bmp ?: return "screenshot नहीं ले पाया (secure screen हो सकती है)"
    val o = ByteArrayOutputStream(); Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true).compress(Bitmap.CompressFormat.JPEG, 70, o)
    val parts = JSONArray().put(JSONObject().put("text", q + "\nHinglish में 2 छोटे वाक्य, बिना markdown।")).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP))))
    val m = p.getString("gm", "")?.ifBlank { null } ?: "gemini-flash-latest"
    val r = JSONObject(String(Net.http("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$g", JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString(), emptyMap())))
    return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
  }

  fun camera(c: Context, q: String): String {
    CameraActivity.question = q.ifBlank { "ये क्या है?" }
    c.startActivity(android.content.Intent(c, CameraActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return "camera खुल रहा है, फोटो खींच दो"
  }

  fun describe(c: Context, jpeg: ByteArray, q: String): String {
    val p = c.getSharedPreferences("j", 0); val g = p.getString("gemini", "") ?: ""; if (g.isBlank()) return "Gemini key चाहिए"
    val bm = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
    val o = ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.JPEG, 70, o)
    val parts = JSONArray().put(JSONObject().put("text", q + "\nHinglish में 2 छोटे वाक्य, बिना markdown।")).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP))))
    val m = p.getString("gm", "")?.ifBlank { null } ?: "gemini-flash-latest"
    val r = JSONObject(String(Net.http("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$g", JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString(), emptyMap())))
    return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
  }
}
