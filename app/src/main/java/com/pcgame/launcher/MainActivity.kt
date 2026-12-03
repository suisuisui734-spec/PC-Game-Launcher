package com.pcgame.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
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
    private lateinit var profiles: GameProfiles
    private lateinit var sessions: GameSessionManager
    private lateinit var desktopSessions: DesktopSessionManager
    private lateinit var containers: ContainerStore

    companion object {
        init { System.loadLibrary("pcgame") }
        private const val PICK_RUNTIME_ARCHIVE = 1002
        private const val PICK_RUNTIME_MANIFEST = 1003
        private const val PICK_RUNTIME_COMPONENT = 1004
    }

    private data class ManifestComponent(val id: String, val archive: String, val format: String, val sha256: String)
    private var manifestComponents: List<ManifestComponent> = emptyList()
    private var manifestInstallIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtime = RuntimeLayout(this)
        library = GameLibrary(this)
        installer = RuntimePayloadInstaller(this, runtime)
        linuxRuntime = LinuxRuntime(runtime)
        wineRuntime = WineRuntime(runtime)
        profiles = GameProfiles(this)
        sessions = GameSessionManager(runtime)
        desktopSessions = DesktopSessionManager(runtime)
        inputRouter = InputRouter { type, code, value, x, y ->
            nativeSubmitInput(type, code, value, x, y)
        }
        val status = try {
            runtime.prepare()
            "Direktori PRoot, Linux rootfs, runtime, prefix, game, cache dan staging siap."
        } catch (e: Exception) { "Gagal menyiapkan direktori: " + e.message }
        containers = ContainerStore(this, runtime)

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
        val mediatekOptimization = Button(this).apply {
            text = "Diagnosa optimasi MediaTek / Mali"
            setOnClickListener { output.text = MediaTekOptimizer(this@MainActivity).report() }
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
            text = "Impor satu payload (manual)"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, PICK_RUNTIME_ARCHIVE)
            }
        }
        val installManifest = Button(this).apply {
            text = "Pasang paket runtime dari manifest"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }
                startActivityForResult(intent, PICK_RUNTIME_MANIFEST)
            }
        }
        val installEmbedded = Button(this).apply {
            text = "Pasang runtime bawaan APK"
            setOnClickListener { installEmbeddedRuntime() }
        }
        val pick = Button(this).apply {
            text = "Import satu .exe (portable)"
            setOnClickListener { startActivityForResult(GameLibrary.pickerIntent(), GameLibrary.PICK_GAME_REQUEST) }
        }
        val pickFolder = Button(this).apply {
            text = "Import folder game lengkap"
            setOnClickListener {
                startActivityForResult(GameLibrary.folderPickerIntent(), GameLibrary.PICK_GAME_FOLDER_REQUEST)
            }
        }
        val libraryButton = Button(this).apply {
            text = "Tampilkan game library"
            setOnClickListener {
                val entries = library.games()
                if (entries.isEmpty()) output.text = "Library masih kosong."
                else AlertDialog.Builder(this@MainActivity)
                    .setTitle("Pilih game")
                    .setItems(entries.map { it.name + if (sessions.isRunning(it.id)) " — RUNNING" else "" }.toTypedArray()) { _, which ->
                        library.select(entries[which].id)
                        output.text = "Container terpilih: " + entries[which].name + "\nID: " + entries[which].id
                    }.show()
            }
        }
        val profileButton = Button(this).apply {
            text = "Profil game: resolusi / grafis / kontrol"
            setOnClickListener { configureSelectedProfile() }
        }
        val containerManagerButton = Button(this).apply {
            text = "Kelola container Windows"
            setOnClickListener {
                val currentName = containers.selected()?.name ?: "Belum dipilih"
                val actions = arrayOf("Buat container baru", "Pilih container aktif", "Pengaturan grafis container")
                AlertDialog.Builder(this@MainActivity).setTitle("Container Windows • " + currentName)
                    .setItems(actions) { _, which ->
                        when (which) {
                            0 -> {
                                val nameInput = EditText(this@MainActivity).apply { hint = "Nama container"; setSingleLine(true) }
                                AlertDialog.Builder(this@MainActivity).setTitle("Container baru").setView(nameInput)
                                    .setNegativeButton("Batal", null).setPositiveButton("Buat") { _, _ ->
                                        val item = containers.create(nameInput.text.toString())
                                        output.text = "Container " + item.name + " dibuat. Prefix Wine dibuat saat disiapkan."
                                    }.show()
                            }
                            1 -> {
                                val items = containers.all()
                                AlertDialog.Builder(this@MainActivity).setTitle("Pilih container")
                                    .setItems(items.map { it.name + if (it.id == containers.selected()?.id) " • AKTIF" else "" }.toTypedArray()) { _, index ->
                                        val item = containers.select(items[index].id)
                                        output.text = "Container aktif: " + item.name + "\nSatu container dapat menjalankan banyak game."
                                    }.show()
                            }
                            2 -> {
                                val current = containers.selected() ?: return@setItems
                                val graphics = arrayOf("Auto", "DXVK", "VKD3D-Proton", "DXVK + VKD3D", "WineD3D")
                                val values = arrayOf("auto", "dxvk", "vkd3d", "dxvk-vkd3d", "wined3d")
                                AlertDialog.Builder(this@MainActivity).setTitle("Grafis • " + current.name)
                                    .setItems(graphics) { _, index ->
                                        val updated = containers.update(current.copy(graphics = values[index]))
                                        output.text = "Pengaturan " + updated.name + " disimpan. Grafis: " + updated.graphics
                                    }.show()
                            }
                        }
                    }.setNegativeButton("Tutup", null).show()
            }
        }

        val createGamePrefix = Button(this).apply {
            text = "Siapkan prefix container aktif"
            setOnClickListener {
                val game = library.selectedGame()
                if (game == null) output.text = "Import atau pilih game terlebih dahulu."
                else {
                    val container = containers.selected()
                    if (container == null) { output.text = "Buat container terlebih dahulu."; return@setOnClickListener }
                    output.text = "Menyiapkan Wine prefix " + container.name + "..."
                    Thread {
                        val result = wineRuntime.initializePrefix(container.id)
                        runOnUiThread { output.text = (if (result.ok) "CONTAINER SIAP" else "CONTAINER GAGAL") + "\n" + result.output }
                    }.start()
                }
            }
        }
        val launchGame = Button(this).apply {
            text = "Jalankan container / game terpilih"
            setOnClickListener {
                val game = library.selectedGame()
                if (game == null) output.text = "Pilih game dari library terlebih dahulu."
                else {
                    output.text = "Memeriksa prefix game..."
                    Thread {
                        val container = containers.selected()
                        if (container == null) { runOnUiThread { output.text = "Buat container terlebih dahulu." }; return@Thread }
                        val prefixDir = File(runtime.prefixes, container.id)
                        val prefixReady = File(prefixDir, "system.reg").isFile
                        val prefixResult = if (prefixReady) null else wineRuntime.initializePrefix(container.id)
                        if (prefixResult != null && !prefixResult.ok) {
                            runOnUiThread {
                                output.text = "Pembuatan prefix otomatis gagal.\\n" + prefixResult.output
                            }
                        } else {
                            val result = sessions.launch(game, profiles.load(game.id), container)
                            runOnUiThread { output.text = result.message }
                        }
                    }.start()
                }
            }
        }
        val startDesktop = Button(this).apply {
            text = "Buka desktop Windows (X11 / VNC)"
            setOnClickListener {
                val container = containers.selected()
                if (container == null) {
                    output.text = "Buat atau pilih container terlebih dahulu."
                } else {
                    output.text = "Menyiapkan prefix dan server desktop X11..."
                    Thread {
                        val prefix = wineRuntime.initializePrefix(container.id)
                        if (!prefix.ok) {
                            runOnUiThread { output.text = "PREFIX DESKTOP GAGAL\\n" + prefix.output }
                        } else {
                            val result = desktopSessions.start(container)
                            runOnUiThread {
                                output.text = result.message
                                if (result.ok) startActivity(Intent(this@MainActivity, DesktopActivity::class.java))
                            }
                        }
                    }.start()
                }
            }
        }
        val stopGame = Button(this).apply {
            text = "Hentikan game terpilih"
            setOnClickListener {
                val id = library.selectedId()
                output.text = if (id == null) "Tidak ada game terpilih." else sessions.stop(id).message
            }
        }
        val removeGame = Button(this).apply {
            text = "Hapus game terpilih dari library"
            setOnClickListener {
                val id = library.selectedId()
                output.text = if (id == null) "Tidak ada game terpilih."
                    else if (sessions.isRunning(id)) "Hentikan game sebelum menghapusnya."
                    else if (library.remove(id)) "Game dihapus dari penyimpanan aplikasi." else "Gagal menghapus game."
            }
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
        fun sectionHeader(label: String) = TextView(this).apply {
            text = label
            textSize = 12f
            letterSpacing = 0.12f
            setTextColor(android.graphics.Color.rgb(133, 153, 184))
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 20, 4, 10)
        }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 16)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.rgb(20, 29, 48))
                cornerRadius = 22f
                setStroke(1, android.graphics.Color.rgb(39, 54, 79))
            }
            elevation = 2f
        }
        fun styleAction(button: Button, primary: Boolean = false) {
            button.isAllCaps = false
            button.textSize = 14f
            button.setTypeface(null, android.graphics.Typeface.BOLD)
            button.setTextColor(if (primary) android.graphics.Color.rgb(7, 20, 34) else android.graphics.Color.rgb(222, 233, 247))
            button.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (primary) android.graphics.Color.rgb(70, 211, 190) else android.graphics.Color.rgb(31, 44, 66))
                cornerRadius = 15f
                if (!primary) setStroke(1, android.graphics.Color.rgb(52, 70, 99))
            }
            button.minHeight = 50
            button.setPadding(16, 10, 16, 10)
            button.stateListAnimator = null
        }
        val allActions = listOf(
            pickFolder, pick, libraryButton, profileButton, containerManagerButton, createGamePrefix, launchGame, startDesktop,
            stopGame, removeGame, installEmbedded, device, components, chain,
            mediatekOptimization, linuxShell, box64Smoke, wineTest, winePeTest,
            inputReport, audioTest
        )
        allActions.forEach { styleAction(it, it === launchGame || it === pickFolder) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 22, 18, 28)
            setBackgroundColor(android.graphics.Color.rgb(10, 15, 27))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(6, 8, 6, 18)
                addView(TextView(this@MainActivity).apply {
                    text = "PC GAME"
                    textSize = 30f
                    letterSpacing = 0.08f
                    setTextColor(android.graphics.Color.rgb(238, 245, 255))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "MEDIATEK EDITION  •  ARM64 WINDOWS GAMING"
                    textSize = 10f
                    letterSpacing = 0.12f
                    setTextColor(android.graphics.Color.rgb(76, 215, 195))
                    setPadding(2, 5, 2, 8)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Jalankan koleksi game PC dalam lingkungan Wine + Box64 yang dirancang untuk Android MediaTek."
                    textSize = 14f
                    setTextColor(android.graphics.Color.rgb(164, 180, 203))
                    setLineSpacing(3f, 1f)
                })
            })
            addView(sectionHeader("LIBRARY GAME"))
            addView(card().apply {
                addView(TextView(this@MainActivity).apply {
                    text = "Kelola koleksi"
                    textSize = 17f
                    setTextColor(android.graphics.Color.WHITE)
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setPadding(2, 0, 2, 4)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Gunakan impor folder lengkap agar data game, DLL, dan file pendukung ikut tersalin. Impor .exe tunggal hanya cocok untuk aplikasi portable."
                    textSize = 12f
                    setTextColor(android.graphics.Color.rgb(150, 169, 194))
                    setPadding(2, 0, 2, 12)
                })
                addView(pickFolder)
                addView(pick)
                addView(libraryButton)
                addView(profileButton)
            })
            addView(sectionHeader("CONTAINER & SESSION"))
            addView(card().apply {
                addView(TextView(this@MainActivity).apply {
                    text = "Container Windows • multi-game"
                    textSize = 17f
                    setTextColor(android.graphics.Color.WHITE)
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setPadding(2, 0, 2, 10)
                })
                addView(containerManagerButton)
                addView(createGamePrefix)
                addView(launchGame)
                addView(startDesktop)
                addView(stopGame)
                addView(removeGame)
            })
            addView(sectionHeader("RUNTIME ENGINE"))
            addView(card().apply {
                addView(TextView(this@MainActivity).apply {
                    text = "PRoot  •  Linux ARM64  •  Box64  •  Wine 11"
                    textSize = 13f
                    setTextColor(android.graphics.Color.rgb(180, 198, 221))
                    setPadding(2, 2, 2, 12)
                })
                addView(installEmbedded)
            })
            addView(sectionHeader("DIAGNOSTIK"))
            addView(card().apply {
                addView(device)
                addView(components)
                addView(chain)
                addView(mediatekOptimization)
                addView(linuxShell)
                addView(box64Smoke)
                addView(wineTest)
                addView(winePeTest)
            })
            addView(sectionHeader("INPUT & AUDIO"))
            addView(card().apply {
                addView(inputReport)
                addView(touchControls)
                addView(audioTest)
            })
            addView(sectionHeader("STATUS & LOG"))
            addView(card().apply {
                output.textSize = 13f
                output.setTextColor(android.graphics.Color.rgb(188, 205, 228))
                output.setPadding(4, 4, 4, 4)
                output.setMinHeight(88)
                addView(output)
            })
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(10, 15, 27))
            isFillViewport = true
            addView(content)
        })
        refreshSelection()
        // The APK is self-contained: install its embedded runtime automatically
        // on first launch instead of requiring users to discover a setup button.
        if (!runtimeComponentsReady() && assets.list("runtime")?.contains("components.json") == true) {
            installEmbeddedRuntime()
        }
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
        sessions.stopAll()
        if (isFinishing) desktopSessions.stop()
        audioOutput.stop()
        super.onDestroy()
    }

    private fun askPayloadMetadata(uri: Uri) {
        val format = EditText(this).apply { hint = "Format: zip, tar.xz, tar.zst, tar.gz"; setSingleLine(true) }
        val component = EditText(this).apply { hint = "ID: proot, linux-rootfs, box64, wine-11, dxvk" }
        val hash = EditText(this).apply {
            hint = "SHA-256 64 karakter"
            setSingleLine(true)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 12, 36, 0)
            addView(format); addView(component); addView(hash)
        }
        AlertDialog.Builder(this@MainActivity)
            .setTitle("Verifikasi payload runtime")
            .setMessage("Masukkan format arsip, ID komponen, dan SHA-256 dari sumber rilis tepercaya. Format: zip, tar.xz, tar.zst, tar.gz.")
            .setView(panel)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Verifikasi & pasang") { _, _ ->
                val archiveFormat = format.text.toString().trim().lowercase()
                val id = component.text.toString().trim()
                val sha = hash.text.toString().trim()
                output.text = "Memverifikasi checksum dan mengekstrak payload..."
                Thread {
                    val result = installer.installArchive(uri, id, sha, archiveFormat)
                    runOnUiThread { output.text = result.message }
                }.start()
            }
            .show()
    }

    private fun readManifest(uri: Uri): List<ManifestComponent> {
        val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Manifest tidak dapat dibaca.")
        return readManifestText(json)
    }

    private fun readManifestText(json: String): List<ManifestComponent> {
        val root = JSONObject(json)
        require(root.optInt("schema_version", -1) == 1) { "Versi schema manifest tidak didukung." }
        require(root.optString("host_abi") == "arm64-v8a") { "Manifest bukan untuk Android ARM64." }
        val array = root.optJSONArray("components") ?: error("Daftar komponen tidak ditemukan.")
        val expected = mapOf(
            "proot" to "proot-arm64-android.tar.zst",
            "linux-rootfs" to "linux-rootfs-arm64.tar.zst",
            "box64" to "box64-arm64.tar.zst",
            "wine-11" to "wine-11-x86_64.tar.zst",
            "dxvk" to "dxvk-3.2.tar.zst",
            "vkd3d-proton" to "vkd3d-proton-3.1.tar.zst"
        )
        val result = ArrayList<ManifestComponent>()
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val id = item.optString("id").trim().lowercase()
            val archive = item.optString("archive").trim()
            val format = item.optString("format").trim().lowercase()
            val sha = item.optString("sha256").trim()
            require(expected[id] == archive) { "Komponen atau nama arsip tidak dikenal: $id / $archive" }
            require(seen.add(id)) { "Komponen duplikat dalam manifest: $id" }
            require(format == "tar.zst") { "Format $id tidak sesuai dengan paket resmi: $format" }
            require(sha.matches(Regex("[0-9a-fA-F]{64}"))) { "Checksum $id tidak valid." }
            result.add(ManifestComponent(id, archive, format, sha))
        }
        require(seen == expected.keys) {
            "Manifest harus berisi tepat enam komponen: PRoot, Linux rootfs, Box64, Wine 11, DXVK, dan VKD3D-Proton."
        }
        return result
    }

    private fun runtimeComponentsReady(): Boolean {
        return File(runtime.bin, "proot").canExecute() &&
            File(runtime.rootfs, "bin/sh").isFile &&
            File(runtime.rootfs, "usr/bin/box64-runtime/box64").isFile &&
            File(runtime.rootfs, "opt/wine/bin/wine").isFile &&
            File(runtime.runtimes, "dxvk/x64/d3d11.dll").isFile &&
            File(runtime.runtimes, "dxvk/x64/dxgi.dll").isFile &&
            File(runtime.runtimes, "vkd3d-proton/x64/d3d12.dll").isFile
    }

    private fun embeddedComponentReady(id: String): Boolean = when (id) {
        "proot" -> File(runtime.bin, "proot").canExecute()
        "linux-rootfs" -> File(runtime.rootfs, "bin/sh").isFile && File(runtime.rootfs, "etc/os-release").isFile
        "box64" -> File(runtime.rootfs, "usr/bin/box64-runtime/box64").isFile
        "wine-11" -> File(runtime.rootfs, "opt/wine/bin/wine").isFile
        "dxvk" -> File(runtime.runtimes, "dxvk/x64/d3d11.dll").isFile &&
            File(runtime.runtimes, "dxvk/x64/dxgi.dll").isFile
        "vkd3d-proton" -> File(runtime.runtimes, "vkd3d-proton/x64/d3d12.dll").isFile
        else -> false
    }

    private fun installEmbeddedRuntime() {
        output.text = "Memeriksa enam payload runtime yang tertanam di APK..."
        Thread {
            try {
                val manifestJson = assets.open("runtime/components.json").bufferedReader().use { it.readText() }
                val components = readManifestText(manifestJson)
                val names = assets.list("runtime")?.toSet() ?: emptySet()
                components.forEach { component ->
                    check(component.archive in names) { "Payload tertanam tidak lengkap: ${component.archive}" }
                }
                var installedCount = 0
                for ((index, component) in components.withIndex()) {
                    if (embeddedComponentReady(component.id)) continue
                    runOnUiThread { output.text = "Memasang runtime bawaan APK ${index + 1}/${components.size}: ${component.id}..." }
                    val result = assets.open("runtime/${component.archive}").use { input ->
                        installer.installArchive(input, component.id, component.sha256, component.format)
                    }
                    if (!result.installed) error("${component.id}: ${result.message}")
                    installedCount++
                }
                check(runtimeComponentsReady()) { "Pemeriksaan akhir runtime belum lengkap." }
                runOnUiThread {
                    output.text = if (installedCount == 0)
                        "RUNTIME SUDAH TERPASANG DAN LULUS PEMERIKSAAN FILE."
                    else "ENAM KOMPONEN RUNTIME SIAP. PRoot, Box64, Wine 11, DXVK, dan VKD3D terdeteksi."
                }
            } catch (e: Exception) {
                runOnUiThread { output.text = "PEMASANGAN RUNTIME BAWAAN APK GAGAL: ${e.message ?: e.javaClass.simpleName}" }
            }
        }.start()
    }

    private fun startManifestInstall() {
        if (manifestInstallIndex >= manifestComponents.size) {
            output.text = "SEMUA PAYLOAD BERHASIL DIPASANG. Jalankan diagnosa runtime untuk menguji rantainya."
            manifestComponents = emptyList()
            manifestInstallIndex = 0
            return
        }
        val component = manifestComponents[manifestInstallIndex]
        output.text = "Pilih arsip ${manifestInstallIndex + 1}/${manifestComponents.size}: ${component.archive}"
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, PICK_RUNTIME_COMPONENT)
    }

    private fun selectedDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return null
    }

    @Deprecated("Deprecated callback retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) {
            if (requestCode == PICK_RUNTIME_MANIFEST || requestCode == PICK_RUNTIME_COMPONENT) {
                output.text = "Impor paket runtime dibatalkan."
                manifestComponents = emptyList()
                manifestInstallIndex = 0
            }
            return
        }
        val uri = data?.data ?: return
        if (requestCode == PICK_RUNTIME_MANIFEST) {
            try {
                manifestComponents = readManifest(uri)
                manifestInstallIndex = 0
                output.text = "Manifest valid: enam komponen ARM64 terdaftar. Pilih arsip sesuai nama yang diminta."
                startManifestInstall()
            } catch (e: Exception) {
                manifestComponents = emptyList()
                output.text = "MANIFEST DITOLAK: ${e.message ?: "format tidak valid"}"
            }
            return
        }
        if (requestCode == PICK_RUNTIME_COMPONENT) {
            if (manifestInstallIndex !in manifestComponents.indices) {
                output.text = "Status impor manifest tidak valid. Mulai kembali dari manifest."
                manifestComponents = emptyList()
                return
            }
            val component = manifestComponents[manifestInstallIndex]
            val selectedName = selectedDisplayName(uri)
            if (selectedName != component.archive) {
                output.text = "Arsip salah. Dibutuhkan ${component.archive}, tetapi dipilih ${selectedName ?: "nama file tidak diketahui"}. Pilih ulang komponen ini."
                startManifestInstall()
                return
            }
            output.text = "Memverifikasi SHA-256 dan memasang ${component.id}..."
            Thread {
                val result = installer.installArchive(uri, component.id, component.sha256, component.format)
                runOnUiThread {
                    output.text = result.message
                    if (result.installed) {
                        manifestInstallIndex++
                        startManifestInstall()
                    } else {
                        output.text = output.text.toString() + "\nPemasangan paket dihentikan. Komponen sebelumnya tetap terpasang; mulai ulang manifest setelah memperbaiki arsip."
                        manifestComponents = emptyList()
                        manifestInstallIndex = 0
                    }
                }
            }.start()
            return
        }
        if (requestCode == PICK_RUNTIME_ARCHIVE) {
            askPayloadMetadata(uri)
            return
        }
        if (requestCode == GameLibrary.PICK_GAME_FOLDER_REQUEST) {
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: SecurityException) { }
            output.text = "Menyalin seluruh folder game dan subfolder..."
            Thread {
                try {
                    val game = library.importGameFolder(uri)
                    runOnUiThread {
                        val executables = library.executables(game.id)
                        if (executables.isEmpty()) {
                            output.text = "Folder tersalin, tetapi tidak ditemukan executable .exe."
                        } else {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Pilih executable utama")
                                .setMessage("Pilih file .exe yang benar-benar menjalankan game. Jangan pilih setup.exe jika game sudah terpasang.")
                                .setItems(executables.map {
                                    it.relativeTo(File(runtime.games, game.id)).invariantSeparatorsPath
                                }.toTypedArray()) { _, which ->
                                    try {
                                        val selected = library.setExecutable(game.id, executables[which])
                                        library.select(selected.id)
                                        output.text = "GAME SIAP DIKONFIGURASI\n" + selected.name +
                                            "\nExecutable: " + selected.executable.name +
                                            "\nContainer Wine per-game akan dibuat saat tombol container ditekan."
                                    } catch (e: Exception) {
                                        output.text = "Gagal memilih executable: " + (e.message ?: "unknown")
                                    }
                                }
                                .setCancelable(false)
                                .show()
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread { output.text = "IMPORT FOLDER GAGAL\n" + (e.message ?: "Kesalahan tidak diketahui") }
                }
            }.start()
            return
        }
        if (requestCode == GameLibrary.PICK_GAME_REQUEST) {
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: SecurityException) { }
            output.text = "Menyalin executable ke penyimpanan internal..."
            Thread {
                try {
                    val game = library.importGame(uri)
                    runOnUiThread { output.text = "GAME BERHASIL DIIMPOR\n" + game.name + "\nID: " + game.id + "\nBuat prefix sebelum menjalankan." }
                } catch (e: Exception) {
                    runOnUiThread { output.text = "IMPORT GAGAL\n" + (e.message ?: "Kesalahan tidak diketahui") }
                }
            }.start()
        }
    }

    private fun configureSelectedProfile() {
        val game = library.selectedGame()
        if (game == null) { output.text = "Pilih game dari library terlebih dahulu."; return }
        val current = profiles.load(game.id)
        val resolution = EditText(this).apply {
            setSingleLine(true)
            setText(current.width.toString() + "x" + current.height)
            hint = "Contoh: 1280x720"
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 8, 32, 0)
            addView(TextView(this@MainActivity).apply { text = "Resolusi desktop virtual" })
            addView(resolution)
        }
        AlertDialog.Builder(this@MainActivity)
            .setTitle("Profil: " + game.name)
            .setView(panel)
            .setNeutralButton("Grafis") { _, _ ->
                val choices = arrayOf("Auto", "DXVK (Direct3D 9/10/11)", "VKD3D-Proton (Direct3D 12)", "DXVK + VKD3D-Proton", "WineD3D (OpenGL fallback)")
                AlertDialog.Builder(this@MainActivity).setTitle("Preferensi grafis")
                    .setItems(choices) { _, which ->
                        val value = listOf("auto", "dxvk", "vkd3d", "dxvk-vkd3d", "wined3d")[which]
                        profiles.save(game.id, current.copy(graphics = value))
                        output.text = "Profil grafis tersimpan: " + value + ". DLL akan dipasang ke prefix saat game dijalankan."
                    }.show()
            }
            .setNegativeButton("Batal", null)
            .setPositiveButton("Kontrol") { _, _ ->
                val raw = resolution.text.toString().lowercase().split("x")
                val w = raw.getOrNull(0)?.toIntOrNull()
                val h = raw.getOrNull(1)?.toIntOrNull()
                if (w == null || h == null || w !in 640..3840 || h !in 480..2160) {
                    output.text = "Format resolusi tidak valid. Gunakan lebar x tinggi, misalnya 1280x720."
                } else {
                    profiles.save(game.id, current.copy(width = w, height = h))
                    val choices = arrayOf("Touch default", "Keyboard + mouse", "Gamepad")
                    AlertDialog.Builder(this@MainActivity).setTitle("Preset kontrol")
                        .setItems(choices) { _, which ->
                            val value = listOf("touch-default", "keyboard-mouse", "gamepad")[which]
                            profiles.save(game.id, profiles.load(game.id).copy(controls = value))
                            output.text = "Profil tersimpan: " + w + "x" + h + ", kontrol " + value +
                                ". Pemetaan kontrol ke Wine belum terhubung."
                        }.show()
                }
            }
            .show()
    }

    private fun refreshSelection() {
        val game = library.selectedGame()
        if (game != null) output.text = "Game terpilih: " + game.name + "\nGame sudah diimpor. Prefix perlu dibuat sebelum launch."
    }
}
