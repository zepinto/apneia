package com.zepinto.apneia

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager

class MainActivity : Activity() {
    private lateinit var audio: Audio
    private lateinit var view: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        audio = Audio(this)
        view = GameView(this, audio)
        setContentView(view)
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { if (!view.onBack()) finish() }
        // Debug builds can start anywhere: adb shell am start -n .../.MainActivity --ei cp 3 --ez demo true
        if (BuildConfig.DEBUG && intent.hasExtra("cp")) view.debugStart(intent.getIntExtra("ch", 0), intent.getIntExtra("cp", 0), intent.getBooleanExtra("demo", false))
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    @Deprecated("Used below Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!view.onBack()) super.onBackPressed() }

    override fun onResume() { super.onResume(); audio.start(); view.resume() }
    override fun onPause() { super.onPause(); view.pause(); audio.stop() }
    override fun onDestroy() { audio.release(); super.onDestroy() }
}
