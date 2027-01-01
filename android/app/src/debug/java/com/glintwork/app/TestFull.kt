package com.glintwork.app
import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
/** A full screen page, like a video. Only in test builds. */
class TestFull : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); setContentView(View(this).apply { setBackgroundColor(0xFF203040.toInt()) }); window.insetsController?.hide(WindowInsets.Type.systemBars()) }
}
