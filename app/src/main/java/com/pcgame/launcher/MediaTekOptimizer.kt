package com.pcgame.launcher

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.util.Locale

/**
 * Conservative MediaTek/Mali diagnostics. This class reports Android-visible
 * capabilities; it deliberately does not attempt unsupported CPU/GPU overclocking.
 */
class MediaTekOptimizer(private val context: Context) {
    data class Snapshot(
        val hardware: String,
        val board: String,
        val device: String,
        val totalRamBytes: Long,
        val availableRamBytes: Long,
        val lowMemory: Boolean,
        val thermalStatus: Int?,
        val thermalLabel: String,
        val recommendedProfile: String
    )

    fun snapshot(): Snapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power.currentThermalStatus else null
        val totalRam = memory.totalMem.coerceAtLeast(0L)
        val profile = when {
            memory.lowMemory || totalRam < 4L * 1024 * 1024 * 1024 -> "compatibility"
            thermal != null && thermal >= PowerManager.THERMAL_STATUS_SEVERE -> "cooldown"
            totalRam < 6L * 1024 * 1024 * 1024 -> "balanced"
            else -> "balanced"
        }
        return Snapshot(
            hardware = Build.HARDWARE.ifBlank { "unknown" },
            board = Build.BOARD.ifBlank { "unknown" },
            device = Build.DEVICE.ifBlank { "unknown" },
            totalRamBytes = totalRam,
            availableRamBytes = memory.availMem.coerceAtLeast(0L),
            lowMemory = memory.lowMemory,
            thermalStatus = thermal,
            thermalLabel = thermalLabel(thermal),
            recommendedProfile = profile
        )
    }

    fun report(): String {
        val s = snapshot()
        val total = s.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        val available = s.availableRamBytes / (1024.0 * 1024.0 * 1024.0)
        return buildString {
            append("MediaTek / Mali optimization diagnostics\n")
            append("Hardware: ").append(s.hardware).append('\n')
            append("Board: ").append(s.board).append('\n')
            append("Device: ").append(s.device).append('\n')
            append(String.format(Locale.US, "RAM total: %.2f GiB\nRAM available: %.2f GiB\n", total, available))
            append("Android low-memory signal: ").append(s.lowMemory).append('\n')
            append("Thermal status: ").append(s.thermalLabel).append('\n')
            append("Recommended policy: ").append(s.recommendedProfile).append("\n\n")
            append("Box64 baseline: DYNAREC=1, DYNACACHE=1 (existing project defaults).\n")
            append("GPU: use hardware/Vulkan report to identify Mali renderer and driver; no clock control is exposed.\n")
            append("Frame pacing: not measured by this diagnostic.\n")
            append("No CPU/GPU overclock, voltage, governor or thermal-limit changes are applied.")
        }
    }

    private fun thermalLabel(status: Int?): String {
        if (status == null) return "unavailable (Android API below 29)"
        return when (status) {
            PowerManager.THERMAL_STATUS_NONE -> "none"
            PowerManager.THERMAL_STATUS_LIGHT -> "light"
            PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "shutdown"
            else -> "unknown ($status)"
        }
    }
}
