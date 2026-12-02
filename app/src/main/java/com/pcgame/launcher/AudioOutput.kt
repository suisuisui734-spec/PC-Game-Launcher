package com.pcgame.launcher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android PCM output endpoint. PCM must be supplied by a future Wine audio IPC bridge;
 * this class does not itself capture Wine/ALSA/PulseAudio output.
 */
class AudioOutput {
    private val running = AtomicBoolean(false)
    private var track: AudioTrack? = null

    @Synchronized
    fun start(sampleRate: Int = 48000, channels: Int = 2): Boolean {
        if (running.get()) return true
        val channelMask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false
        return try {
            val output = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minBuffer * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (output.state != AudioTrack.STATE_INITIALIZED) {
                output.release()
                return false
            }
            output.play()
            track = output
            running.set(true)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Submit interleaved signed 16-bit PCM; caller must use the configured sample rate/channels. */
    fun writePcm16(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        if (!running.get() || offset < 0 || length < 0 || offset + length > data.size) return -1
        return try {
            track?.write(data, offset, length, AudioTrack.WRITE_BLOCKING) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        try { track?.pause(); track?.flush(); track?.stop() } catch (_: Exception) { }
        track?.release()
        track = null
    }

    fun isRunning(): Boolean = running.get()
}
