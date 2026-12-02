package com.jarvis.app
import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

class OrbView(c: Context) : View(c) {
  var state = "IDLE"; var level = 0f; var color = 0xFFFF8C1A.toInt(); var emoji = ""
  private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
  private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
  private var t = 0f; private var sm = 0f; private var shown = ""; private var fade = 1f
  private val ico = Array(64) { i -> val y = 1f - 2f * (i + 0.5f) / 64; val rr = sqrt(1f - y * y); val th = i * 2.3999632f; floatArrayOf(cos(th) * rr, y, sin(th) * rr) }
  private val edges = ArrayList<IntArray>().also { l -> for (i in 0 until 64) for (j in i + 1 until 64) { if (ico[i][0] * ico[j][0] + ico[i][1] * ico[j][1] + ico[i][2] * ico[j][2] > 0.83f) l.add(intArrayOf(i, j)) } }
  private val pts = Array(500) { floatArrayOf((Math.random() * 6.283).toFloat(), 0.6f + Math.random().toFloat() * 0.9f, 0.2f + Math.random().toFloat()) }

  override fun onDraw(cv: Canvas) {
    t += 0.016f; sm += (level - sm) * 0.2f
    cv.drawColor(0xFF05060A.toInt())
    val cx = width / 2f; val cy = height / 2f; val r = min(width, height) * 0.30f
    val k = when (state) { "THINKING" -> 0.6f + 0.4f * sin(t * 9f); "SPEAKING" -> 0.6f + sm * 0.4f; "LISTENING" -> 0.5f; else -> 0.4f + 0.1f * sin(t * 1.5f) }
    p.style = Paint.Style.FILL
    p.shader = RadialGradient(cx, cy, r * (0.5f + 0.3f * k), intArrayOf(0xFFFFF4C0.toInt(), 0x88FF8C1A.toInt(), 0), null, Shader.TileMode.CLAMP)
    cv.drawCircle(cx, cy, r * 1.2f, p); p.shader = null
    p.color = color
    for (q in pts) { val a = q[0] + t * 0.3f * q[2]; cv.drawCircle(cx + cos(a) * r * q[1] * 1.3f, cy + sin(a) * r * q[1] * 1.3f, 1.5f, p) }
    p.style = Paint.Style.STROKE; p.strokeWidth = 2f
    for (i in 0 until 34) {
      val a = i * 6.2831855f / 34 + t * 0.2f; val r2 = r * (1.05f + 0.35f * (sm + 0.15f * k))
      cv.drawLine(cx + cos(a) * r * 0.95f, cy + sin(a) * r * 0.95f, cx + cos(a) * r2, cy + sin(a) * r2, p)
    }
    p.strokeWidth = 1.2f; p.alpha = 150
    val cax = cos(t * 0.4f); val sax = sin(t * 0.4f); val cay = cos(t * 0.27f); val say = sin(t * 0.27f)
    val pr = Array(64) { val q = ico[it]; val y1 = q[1] * cax - q[2] * sax; val z1 = q[1] * sax + q[2] * cax; floatArrayOf(cx + (q[0] * cay + z1 * say) * r * 0.75f, cy + y1 * r * 0.75f) }
    for (e in edges) cv.drawLine(pr[e[0]][0], pr[e[0]][1], pr[e[1]][0], pr[e[1]][1], p)
    p.alpha = 255
    for (i in 0 until 5) {
      val rr = r * (0.8f + 0.12f * i); p.strokeWidth = if (i % 2 == 0) 10f else 4f
      cv.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), t * 40f * (i + 1) * (if (i % 2 == 0) 1 else -1), 50f + 10f * i, false, p)
    }
    val e = if (emoji.isNotEmpty() && (state == "THINKING" || state == "SPEAKING")) emoji else when (state) { "LISTENING" -> "👂"; "THINKING" -> if ((t * 1.4f).toInt() % 2 == 0) "⏳" else "🧠"; "SPEAKING" -> "🗣️"; "WAKE" -> "✨"; "ERROR" -> "⚠️"; else -> "" }
    if (e != shown) { fade -= 0.12f; if (fade <= 0f) { shown = e; fade = 0f } } else if (fade < 1f) fade = min(1f, fade + 0.12f)
    if (shown.isNotEmpty()) { tp.textSize = r * 0.3f * (1f + 0.05f * sin(t * 4f)); tp.alpha = (255 * fade).toInt().coerceIn(0, 255); cv.drawText(shown, cx, cy + tp.textSize / 3f, tp) }
    postInvalidateOnAnimation()
  }
}
