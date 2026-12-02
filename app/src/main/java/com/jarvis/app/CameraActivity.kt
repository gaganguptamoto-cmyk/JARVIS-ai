package com.jarvis.app
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore

class CameraActivity : Activity() {
  companion object { var question = "ये क्या है?" }
  private var uri: Uri? = null
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val v = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_" + System.currentTimeMillis() + ".jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg") }
    uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
    startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri), 1)
  }
  override fun onActivityResult(r: Int, res: Int, d: Intent?) {
    super.onActivityResult(r, res, d)
    val u = uri
    if (res == RESULT_OK && u != null) Thread {
      try { val bytes = contentResolver.openInputStream(u)!!.use { it.readBytes() }; JarvisService.announce?.invoke(Vision.describe(this, bytes, question)) }
      catch (e: Exception) { JarvisService.post("err", "Camera vision: " + (e.message ?: "").take(120)) }
    }.start()
    finish()
  }
}
