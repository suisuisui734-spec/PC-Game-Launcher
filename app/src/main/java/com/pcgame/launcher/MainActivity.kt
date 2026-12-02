package com.pcgame.launcher

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    private external fun nativeDeviceReport(): String
    private external fun nativeRuntimeReport(rootPath: String): String

    companion object {
        init { System.loadLibrary("pcgame") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val output = TextView(this).apply {
            text = "PC Game Launcher\nMediaTek compatibility engine\n\nPilih pemeriksaan."
            textSize = 15f
            setPadding(24, 28, 24, 24)
        }
        val deviceButton = Button(this).apply {
            text = "Periksa hardware"
            setOnClickListener { output.text = nativeDeviceReport() }
        }
        val runtimeButton = Button(this).apply {
            text = "Periksa komponen runtime"
            setOnClickListener {
                val runtimeRoot = File(filesDir, "runtime")
                runtimeRoot.mkdirs()
                output.text = nativeRuntimeReport(runtimeRoot.absolutePath)
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            addView(TextView(this@MainActivity).apply {
                text = "PC GAME"
                textSize = 24f
                setPadding(4, 8, 4, 16)
            })
            addView(deviceButton)
            addView(runtimeButton)
            addView(output)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }
}
