package com.example.temporaptor.data

import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager

object EnergyPolicy {
    enum class Mode(val label: String) {
        NORMAL("Normal"),
        CHARGING("Cargando"),
        SAVING("Ahorro (batería < 30 %)"),
        CRITICAL("Crítico (ahorro del sistema o < 15 %)")
    }

    data class Plan(
        val mode: Mode,
        val batteryPercent: Int,
        val pollIntervalMs: Long,
        val historyIntervalMs: Long,
        val subnetScanIntervalMs: Long,
        val cloudSyncIntervalMs: Long,
        val cloudSyncMinBatch: Int
    )

    fun current(context: Context): Plan {
        val battery = batteryPercent(context)
        val charging = (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.isCharging == true
        val powerSave = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

        val mode = when {
            charging -> Mode.CHARGING
            powerSave || battery in 0..14 -> Mode.CRITICAL
            battery in 15..29 -> Mode.SAVING
            else -> Mode.NORMAL
        }
        return when (mode) {
            Mode.CHARGING, Mode.NORMAL -> Plan(mode, battery, 2_000, 30_000, 60_000, 60_000, 1)
            Mode.SAVING -> Plan(mode, battery, 5_000, 60_000, 180_000, 5 * 60_000, 20)
            Mode.CRITICAL -> Plan(mode, battery, 10_000, 120_000, 0, 15 * 60_000, 60)
        }
    }

    private fun batteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val value = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        return if (value in 0..100) value else -1
    }
}
