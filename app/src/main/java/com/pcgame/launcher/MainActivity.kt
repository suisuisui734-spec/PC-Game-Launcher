package com.pcgame.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : Activity() {
    private external fun nativeDeviceReport(): String
    private external fun nativeRuntimeReport(rootPath: String): String
    private external fun nativeRuntimeChainReport(appRootPath: String): String
    private external fun nativeSubmitInput(type: Int, code: Int, value: Float, x: Float, y: Float)
    private external fun nativeInputReport(): String
    private external fun nativeDrainInput(maximum: Int): String
    private lateinit var output: TextView
    private lateinit var library: GameLibrary
    private lateinit var runtime: RuntimeLayout
    private lateinit var installer: RuntimePayloadInstaller
    private lateinit var linuxRuntime: LinuxRuntime
    private lateinit var wineRuntime: WineRuntime
    private lateinit var inputRouter: InputRouter
    private val audioOutput = AudioOutput()

    companion object {
        init { System.loadLibrary("pcgame") }
        private const val PICK_RUNTIME_ARCHIVE = 1002
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtime = RuntimeLayout(this)
        library = GameLibrary(this)
        installer = RuntimePayloadInstaller(this, runtime)
        linuxRuntime = LinuxRuntime(runtime)
        wineRuntime = WineRuntime(runtime)
        inputRouter = InputRouter { type, code, value, x, y ->
            nativeSubmitInput(type, code, value, x, y)
        }
        val status = try {
            runtime.prepare()
            "Direktori PRoot, Linux rootfs, runtime, prefix, game, cache dan staging siap."
        } catch (e: Exception) { "Gagal menyiapkan direktori: " + e.message }

        output = TextView(this).apply {
            text = "PC Game Launcher\nMediaTek compatibility foundation\n\n" + status
            textSize = 15f
            setPadding(24, 28, 24, 24)
        }
        val device = Button(this).apply {
            text = "Periksa hardware"
            setOnClickListener { output.text = nativeDeviceReport() }
        }
        val components = Button(this).apply {
            text = "Periksa komponen runtime"
            setOnClickListener { output.text = nativeRuntimeReport(runtime.root.absolutePath) }
        }
        val chain = Button(this).apply {
            text = "Diagnosa Android → PRoot → Box64 → Wine"
            setOnClickListener { output.text = nativeRuntimeChainReport(runtime.root.absolutePath) }
        }
        val inputReport = Button(this).apply {
            text = "Diagnosa keyboard / mouse / gamepad"
            setOnClickListener { output.text = nativeInputReport() }
        }
        val audioTest = Button(this).apply {
            text = "Uji output audio Android"
            setOnClickListener {
                val started = audioOutput.start(48000, 1)
                if (!started) {
                    output.text = "AudioTrack gagal diinisialisasi."
                } else {
                    val samples = ShortArray(4800) { index ->
                        (sin(2.0 * PI * 440.0 * index / 48000.0) * 5000.0).toInt().toShort()
                    }
                    val pcm = ByteArray(samples.size * 2)
                    samples.forEachIndexed { index, sample ->
                        pcm[index * 2] = (sample.toInt() and 0xff).toByte()
                        pcm[index * 2 + 1] = ((sample.toInt() shr 8) and 0xff).toByte()
                    }
                    val written = audioOutput.writePcm16(pcm)
                    audioOutput.stop()
                    output.text = "Android AudioTrack: " + if (written == pcm.size) "BERHASIL" else "GAGAL" +
                        "\nPCM 48 kHz mono, 16-bit; 0.1 detik test tone.\nIni menguji output Android, bukan audio dari Wine."
                }
            }
        }
        val linuxShell = Button(this).apply {
            text = "Uji Linux ARM64 melalui PRoot"
            setOnClickListener {
                output.text = "Menjalankan pemeriksaan Linux shell..."
                Thread {
                    val result = linuxRuntime.checkAndRunShell()
                    runOnUiThread {
                        output.text = (if (result.ok) "LINUX SHELL BERHASIL" else "LINUX SHELL GAGAL") +
                            "\n" + result.output
                    }
                }.start()
            }
        }
        val box64Smoke = Button(this).apply {
            text = "Uji Box64 + ELF x86_64"
            setOnClickListener {
                output.text = "Menjalankan ELF x86_64 melalui Box64..."
                Thread {
                    val result = linuxRuntime.checkBox64X86Smoke()
                    runOnUiThread {
                        output.text = (if (result.ok) "BOX64 X86_64 BERHASIL" else "BOX64 X86_64 GAGAL") +
                            "\n" + result.output
                    }
                }.start()
            }
        }
        val wineTest = Button(this).apply {
            text = "Uji Wine 11 + Prefix + DLL"
            setOnClickListener {
                output.text = "Memeriksa Wine 11 melalui Box64..."
                Thread {
                    val version = wineRuntime.checkVersion()
                    if (!version.ok) {
                        runOnUiThread { output.text = "WINE VERSION GAGAL\n" + version.output }
                    } else {
                        val prefixResult = wineRuntime.initializePrefix()
                        if (!prefixResult.ok) {
                            runOnUiThread { output.text = "WINE PREFIX GAGAL\n" + version.output + "\n" + prefixResult.output }
                        } else {
                            val dllResult = wineRuntime.checkWindowsBaseAndDlls()
                            runOnUiThread {
                                output.text = (if (dllResult.ok) "WINE 11 + PREFIX + DLL BERHASIL" else "WINE DLL TEST GAGAL") +
                                    "\n" + version.output + "\n" + prefixResult.output + "\n" + dllResult.output
                            }
                        }
                    }
                }.start()
            }
        }
        val winePeTest = Button(this).apply {
            text = "Uji aplikasi Windows PE + DLL"
            setOnClickListener {
                output.text = "Menjalankan aplikasi uji Windows melalui Wine..."
                Thread {
                    val result = wineRuntime.checkWindowsPeSmoke()
                    runOnUiThread { output.text = (if (result.ok) "WINDOWS PE BERHASIL" else "WINDOWS PE GAGAL") + "\n" + result.output }
                }.start()
            }
        }
        val install = Button(this).apply {
            text = "Impor payload runtime ZIP"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/zip"
                }
                startActivityForResult(intent, PICK_RUNTIME_ARCHIVE)
            }
        }
        val pick = Button(this).apply {
            text = "Pilih file game Windows"
            setOnClickListener { startActivityForResult(GameLibrary.pickerIntent(), GameLibrary.PICK_GAME_REQUEST) }
        }
        val prefix = Button(this).apply {
            text = "Siapkan struktur prefix"
            setOnClickListener {
                val dir = File(runtime.prefixes, "default")
                val ok = listOf("drive_c", "dosdevices", "user").all {
                    File(dir, it).mkdirs() || File(dir, it).isDirectory
                }
                output.text = if (ok) "Struktur direktori dibuat. Wine masih harus menginisialisasi prefix."
                    else "Gagal membuat struktur prefix."
            }
        }
        val touchControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Kontrol sentuh (mengirim event key ke antrean native)"
                textSize = 16f
            })
            val row1 = LinearLayout(this@MainActivity)
            listOf("W" to KeyEvent.KEYCODE_W, "A" to KeyEvent.KEYCODE_A,
                "S" to KeyEvent.KEYCODE_S, "D" to KeyEvent.KEYCODE_D).forEach { item ->
                row1.addView(makeTouchButton(item.first, item.second), LinearLayout.LayoutParams(0, 54, 1f))
            }
            val row2 = LinearLayout(this@MainActivity)
            listOf("SPACE" to KeyEvent.KEYCODE_SPACE, "ENTER" to KeyEvent.KEYCODE_ENTER,
                "J" to KeyEvent.KEYCODE_J, "K" to KeyEvent.KEYCODE_K).forEach { item ->
                row2.addView(makeTouchButton(item.first, item.second), LinearLayout.LayoutParams(0, 54, 1f))
            }
            addView(row1); addView(row2)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            addView(TextView(this@MainActivity).apply {
                text = "PC GAME"; textSize = 24f; setPadding(4, 8, 4, 16)
            })
            addView(device); addView(components); addView(chain)
            addView(inputReport); addView(touchControls); addView(audioTest)
            addView(install); addView(pick); addView(prefix)
            addView(linuxShell); addView(box64Smoke); addView(wineTest); addView(winePeTest); addView(output)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        refreshSelection()
    }

    private fun makeTouchButton(label: String, keyCode: Int): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> inputRouter.touchKey(keyCode, true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> inputRouter.touchKey(keyCode, false)
                }
                true
            }
        }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)
            inputRouter.key(event)
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (inputRouter.motion(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onDestroy() {
        audioOutput.stop()
        super.onDestroy()
    }

    private fun askPayloadMetadata(uri: Uri) {
        val component = EditText(this).apply { hint = "ID: proot, linux-rootfs, box64, wine-11, dxvk" }
        val hash = EditText(this).apply {
            hint = "SHA-256 64 karakter"
            setSingleLine(true)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 12, 36, 0)
            addView(component); addView(hash)
        }
        AlertDialog.Builder(this)
            .setTitle("Verifikasi payload ZIP")
            .setMessage("Masukkan ID komponen dan SHA-256 dari sumber rilis tepercaya. Jangan gunakan hash contoh.")
            .setView(panel)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Verifikasi & pasang") { _, _ ->
                val id = component.text.toString().trim()
                val sha = hash.text.toString().trim()
                output.text = "Memverifikasi checksum dan mengekstrak payload..."
                Thread {
                    val result = installer.installZip(uri, id, sha)
                    runOnUiThread { output.text = result.message }
                }.start()
            }
            .show()
    }

    @Deprecated("Deprecated callback retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == PICK_RUNTIME_ARCHIVE) {
            askPayloadMetadata(uri)
            return
        }
        if (requestCode == GameLibrary.PICK_GAME_REQUEST) {
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: SecurityException) { }
            library.remember(uri, uri.lastPathSegment ?: "Selected Windows executable")
            output.text = "File dipilih: " + library.selectedName() + "\nFile belum diimpor ke direktori game."
        }
    }

    private fun refreshSelection() {
        if (library.selectedUri() != null)
            output.text = "Game tersimpan: " + library.selectedName() + "\nBelum diimpor atau dijalankan."
    }
}
