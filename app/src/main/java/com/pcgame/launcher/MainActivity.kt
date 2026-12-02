package com.pcgame.launcher
import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private external fun nativeDeviceReport(): String
    companion object { init { System.loadLibrary("pcgame") } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val output = TextView(this).apply {
            text = "PC Game Launcher\nMediaTek-focused compatibility foundation\n\nPress the button to inspect this device."
            textSize = 18f
            setPadding(28, 40, 28, 24)
        }
        val inspect = Button(this).apply {
            text = "Periksa perangkat"
            setOnClickListener { output.text = nativeDeviceReport() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24,24,24,24)
            addView(output)
            addView(inspect)
        })
    }
}
