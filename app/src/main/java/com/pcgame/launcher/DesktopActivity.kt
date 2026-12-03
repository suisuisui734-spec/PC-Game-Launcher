package com.pcgame.launcher

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Minimal local-only RFB 3.8 viewer. Supports uncompressed true-colour framebuffer updates. */
class DesktopActivity : Activity() {
    private lateinit var viewer: RfbViewerView
    private lateinit var status: TextView
    private var client: RfbClient? = null
    private lateinit var keyboardInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply {
            text = "Menghubungkan ke desktop PC Game..."
            setTextColor(Color.WHITE)
            setPadding(12, 8, 12, 8)
        }
        viewer = RfbViewerView(this) { x, y, pressed ->
            client?.sendPointer(if (pressed) 1 else 0, x, y)
        }
        keyboardInput = EditText(this).apply {
            hint = "Ketik di sini untuk keyboard desktop"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            addTextChangedListener(object : TextWatcher {
                private var previousLength = 0
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                    previousLength = s?.length ?: 0
                }
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (count <= 0 || s == null) return
                    for (index in start until (start + count).coerceAtMost(s.length)) {
                        val code = s[index].code
                        if (code in 32..126) {
                            client?.sendKey(code, true)
                            client?.sendKey(code, false)
                        }
                    }
                }
                override fun afterTextChanged(s: Editable?) {
                    s?.let { if (it.length > 128) it.delete(0, it.length - 128) }
                }
            })
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 12, 20))
            addView(status, LinearLayout.LayoutParams(-1, -2))
            addView(keyboardInput, LinearLayout.LayoutParams(-1, -2))
            addView(viewer, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(LinearLayout(this@DesktopActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                val keyboard = Button(this@DesktopActivity).apply {
                    text = "Keyboard"
                    setOnClickListener {
                        keyboardInput.requestFocus()
                        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                            .showSoftInput(keyboardInput, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
                val stop = Button(this@DesktopActivity).apply {
                    text = "Tutup desktop"
                    setOnClickListener {
                        client?.close()
                        DesktopSessionManager(RuntimeLayout(this@DesktopActivity)).stop()
                        finish()
                    }
                }
                addView(keyboard, LinearLayout.LayoutParams(0, 52, 1f))
                addView(stop, LinearLayout.LayoutParams(0, 52, 1f))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(root)
        client = RfbClient(
            onFrame = { bitmap -> runOnUiThread { viewer.setFrame(bitmap) } },
            onStatus = { message -> runOnUiThread { status.text = message } }
        ).also { it.connect() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        val keysym = when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER -> 0xff0d
            KeyEvent.KEYCODE_ESCAPE -> 0xff1b
            KeyEvent.KEYCODE_TAB -> 0xff09
            KeyEvent.KEYCODE_DEL -> 0xff08
            KeyEvent.KEYCODE_SPACE -> 0x20
            KeyEvent.KEYCODE_DPAD_UP -> 0xff52
            KeyEvent.KEYCODE_DPAD_DOWN -> 0xff54
            KeyEvent.KEYCODE_DPAD_LEFT -> 0xff51
            KeyEvent.KEYCODE_DPAD_RIGHT -> 0xff53
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 'a'.code + (event.keyCode - KeyEvent.KEYCODE_A)
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0'.code + (event.keyCode - KeyEvent.KEYCODE_0)
            else -> return super.dispatchKeyEvent(event)
        }
        client?.sendKey(keysym, event.action == KeyEvent.ACTION_DOWN)
        return true
    }

    @Deprecated("Deprecated callback retained for broad Android compatibility")
    override fun onBackPressed() {
        client?.close()
        DesktopSessionManager(RuntimeLayout(this)).stop()
        super.onBackPressed()
    }

    override fun onDestroy() {
        client?.close()
        super.onDestroy()
    }
}

private class RfbViewerView(activity: Activity, private val pointer: (Int, Int, Boolean) -> Unit) : View(activity) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    @Volatile private var frame: Bitmap? = null
    fun setFrame(bitmap: Bitmap) { frame = bitmap; invalidate() }
    private var imageLeft = 0f
    private var imageTop = 0f
    private var imageScale = 1f
    private var pressed = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val image = frame ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val x = ((event.x - imageLeft) / imageScale).toInt().coerceIn(0, image.width - 1)
                val y = ((event.y - imageTop) / imageScale).toInt().coerceIn(0, image.height - 1)
                val down = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
                pointer(x, y, down)
                pressed = down
                return true
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(16, 21, 32))
        val image = frame ?: return
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val w = image.width * scale
        val h = image.height * scale
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        imageLeft = left; imageTop = top; imageScale = scale
        canvas.drawBitmap(image, null, android.graphics.RectF(left, top, left + w, top + h), paint)
    }
}

private class RfbClient(
    private val onFrame: (Bitmap) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    @Volatile private var socket: Socket? = null
    @Volatile private var output: DataOutputStream? = null
    @Volatile private var fbWidth = 0
    @Volatile private var fbHeight = 0
    private val sendLock = Any()

    fun connect() {
        if (!running.compareAndSet(false, true)) return
        Thread({
            try {
                val s = Socket()
                socket = s
                s.tcpNoDelay = true
                s.connect(InetSocketAddress("127.0.0.1", DesktopSessionManager.PORT), 5000)
                val input = DataInputStream(s.getInputStream())
                val out = DataOutputStream(s.getOutputStream())
                output = out
                val version = ByteArray(12); input.readFully(version)
                out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII)); out.flush()
                val securityCount = input.readUnsignedByte()
                require(securityCount > 0) { "Xvnc menolak koneksi." }
                val security = ByteArray(securityCount); input.readFully(security)
                require(security.contains(1.toByte())) { "Xvnc tidak menawarkan keamanan lokal None." }
                out.writeByte(1); out.flush()
                require(input.readInt() == 0) { "Negosiasi keamanan VNC gagal." }
                out.writeByte(1); out.flush()
                fbWidth = input.readUnsignedShort()
                fbHeight = input.readUnsignedShort()
                require(fbWidth in 1..4096 && fbHeight in 1..4096) { "Ukuran framebuffer tidak valid." }
                val serverPixelFormat = ByteArray(16); input.readFully(serverPixelFormat)
                val nameLength = input.readInt()
                require(nameLength in 0..4096) { "Nama desktop tidak valid." }
                val name = ByteArray(nameLength); input.readFully(name)
                val bitmap = Bitmap.createBitmap(fbWidth, fbHeight, Bitmap.Config.ARGB_8888)

                synchronized(sendLock) {
                    out.writeByte(0); out.write(ByteArray(3))
                    out.writeByte(32); out.writeByte(24); out.writeByte(0); out.writeByte(1)
                    out.writeShort(255); out.writeShort(255); out.writeShort(255)
                    out.writeByte(16); out.writeByte(8); out.writeByte(0); out.write(ByteArray(3))
                    out.writeByte(2); out.writeByte(0); out.writeShort(1); out.writeInt(0)
                    out.writeByte(3); out.writeByte(0); out.writeShort(0); out.writeShort(0)
                    out.writeShort(fbWidth); out.writeShort(fbHeight); out.flush()
                }
                onStatus("Desktop tersambung: ${fbWidth}×${fbHeight}. Ketuk layar untuk klik dan gunakan keyboard perangkat.")
                val row = ByteArray(fbWidth * 4)
                while (running.get()) {
                    when (input.readUnsignedByte()) {
                        0 -> {
                            input.readUnsignedByte()
                            val rects = input.readUnsignedShort()
                            repeat(rects) {
                                val x = input.readUnsignedShort()
                                val y = input.readUnsignedShort()
                                val w = input.readUnsignedShort()
                                val h = input.readUnsignedShort()
                                val encoding = input.readInt()
                                require(encoding == 0) { "Encoding VNC belum didukung: $encoding (dibutuhkan Raw)." }
                                require(x + w <= fbWidth && y + h <= fbHeight) { "Rect framebuffer di luar batas." }
                                repeat(h) { line ->
                                    input.readFully(row, 0, w * 4)
                                    val pixels = IntArray(w)
                                    for (i in 0 until w) {
                                        val b = row[i * 4].toInt() and 255
                                        val g = row[i * 4 + 1].toInt() and 255
                                        val r = row[i * 4 + 2].toInt() and 255
                                        pixels[i] = -0x1000000 or (r shl 16) or (g shl 8) or b
                                    }
                                    bitmap.setPixels(pixels, 0, w, x, y + line, w, 1)
                                }
                            }
                            onFrame(bitmap)
                            synchronized(sendLock) {
                                out.writeByte(3); out.writeByte(1); out.writeShort(0); out.writeShort(0)
                                out.writeShort(fbWidth); out.writeShort(fbHeight); out.flush()
                            }
                        }
                        2 -> { onStatus("X11 mengirim bell.") }
                        1 -> {
                            input.readUnsignedByte()
                            val count = input.readUnsignedShort()
                            input.skipBytes(count * 6)
                        }
                        3 -> {
                            input.skipBytes(3)
                            val length = input.readInt()
                            require(length in 0..65536)
                            input.skipBytes(length)
                        }
                        else -> error("Pesan RFB server tidak dikenal.")
                    }
                }
            } catch (e: Exception) {
                if (running.get()) onStatus("Koneksi desktop terputus: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                close()
            }
        }, "pcgame-rfb-viewer").apply { isDaemon = true; start() }
    }

    fun sendPointer(mask: Int, x: Int, y: Int) = synchronized(sendLock) {
        val out = output ?: return
        try {
            out.writeByte(5); out.writeByte(mask); out.writeShort(x.coerceIn(0, fbWidth - 1))
            out.writeShort(y.coerceIn(0, fbHeight - 1)); out.flush()
        } catch (_: Exception) { }
    }

    fun sendKey(keysym: Int, down: Boolean) = synchronized(sendLock) {
        val out = output ?: return
        try { out.writeByte(4); out.writeByte(if (down) 1 else 0); out.writeShort(0); out.writeInt(keysym); out.flush() }
        catch (_: Exception) { }
    }

    fun close() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) { }
        socket = null
        output = null
    }
}
