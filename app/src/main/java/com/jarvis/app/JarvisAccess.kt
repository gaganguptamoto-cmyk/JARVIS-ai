package com.jarvis.app
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class JarvisAccess : AccessibilityService() {
  companion object { @Volatile var inst: JarvisAccess? = null; @Volatile var pkg = ""; @Volatile var since = 0L }
  override fun onServiceConnected() { inst = this }
  override fun onAccessibilityEvent(e: AccessibilityEvent) {
    if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) e.packageName?.let { val n = it.toString(); if (n != pkg) { pkg = n; since = System.currentTimeMillis(); Triggers.fire(this, "app", Phone.label(this, n)) } }
  }
  override fun onInterrupt() {}
  fun dragXY(x1: Float, y1: Float, x2: Float, y2: Float) { val pa = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }; dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(pa, 0, 400)).build(), null, null) }
  fun tapXY(x: Float, y: Float) { val pa = Path().apply { moveTo(x, y) }; dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(pa, 0, 60)).build(), null, null) }
  override fun onDestroy() { inst = null; super.onDestroy() }
}
