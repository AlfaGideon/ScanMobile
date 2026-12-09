package dev.scanmobile

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Minimal launch screen used to isolate startup crashes before enabling package scanning. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply {
            text = "ScanMobile 0.1.2\n\nПриложение запущено.\n\nСканирование временно отключено для диагностики вылета."
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(view)
    }
}
