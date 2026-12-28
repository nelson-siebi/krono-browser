package com.krono.browser.core.runtime

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RuntimeMetrics(
    val isServiceRunning: Boolean = false,
    val isWakeLockHeld: Boolean = false,
    val pinnedTaskCount: Int = 0,
    val uptimeSeconds: Long = 0L,
    val totalPssMb: Int = 0,
    val javaHeapMb: Int = 0,
    val batteryPercent: Int = -1,
    val initialBatteryPercent: Int? = null,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false,
) {
    val batteryDrainPercent: Int
        get() = if (initialBatteryPercent != null && batteryPercent >= 0) {
            (initialBatteryPercent - batteryPercent).coerceAtLeast(0)
        } else {
            0
        }
}

object RuntimeTelemetry {

    private val _metrics = MutableStateFlow(RuntimeMetrics())
    val metrics: StateFlow<RuntimeMetrics> = _metrics.asStateFlow()

    fun update(transform: (RuntimeMetrics) -> RuntimeMetrics) {
        _metrics.value = transform(_metrics.value)
    }

    fun sampleSystemMetrics(
        context: Context,
        isServiceRunning: Boolean,
        isWakeLockHeld: Boolean,
        pinnedTaskCount: Int = _metrics.value.pinnedTaskCount,
        uptimeSeconds: Long,
        initialBatteryPercent: Int?,
    ): RuntimeMetrics {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = am.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()
        val totalPssMb = (memInfo?.totalPss ?: 0) / 1024

        val rt = Runtime.getRuntime()
        val javaHeapMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()

        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val resolvedInitial = initialBatteryPercent ?: batteryPct.takeIf { it >= 0 }

        return RuntimeMetrics(
            isServiceRunning = isServiceRunning,
            isWakeLockHeld = isWakeLockHeld,
            pinnedTaskCount = pinnedTaskCount,
            uptimeSeconds = uptimeSeconds,
            totalPssMb = totalPssMb,
            javaHeapMb = javaHeapMb,
            batteryPercent = batteryPct,
            initialBatteryPercent = resolvedInitial,
            batteryTempC = tempTenths / 10f,
            isCharging = isCharging,
        ).also { _metrics.value = it }
    }
}
