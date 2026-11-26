package com.example.temporaptor.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object IotSyncEngine {
    private const val PREFS = "temporaptor_iot_sync"
    private const val KEY_BOOT = "hist_boot"
    private const val KEY_SEQ = "hist_seq"
    private const val MAX_PAGES_PER_CYCLE = 10

    @Volatile private var lastHistoryPullAt = 0L

    suspend fun onReading(context: Context, espIp: String, reading: Esp8266Reading, plan: EnergyPolicy.Plan) {
        IotStatus.onContact(reading)
        pullHistory(context, espIp, reading, plan)
        flushPendingCommands(context, espIp)
        CloudSync.maybeSync(context, plan)
        refreshCounters(context)
    }

    suspend fun onNoReading(context: Context, plan: EnergyPolicy.Plan) {
        IotStatus.onNoContact()
        CloudSync.maybeSync(context, plan)
        refreshCounters(context)
    }

    suspend fun queueCommand(context: Context, type: String, payload: String) = withContext(Dispatchers.IO) {
        ReadingStore.get(context).putPendingCommand(type, payload)
        refreshCounters(context)
    }

    suspend fun clearQueuedCommand(context: Context, type: String) = withContext(Dispatchers.IO) {
        ReadingStore.get(context).removePendingCommand(type)
        refreshCounters(context)
    }

    private suspend fun pullHistory(context: Context, espIp: String, reading: Esp8266Reading, plan: EnergyPolicy.Plan) {
        if (reading.boot.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var since = if (prefs.getString(KEY_BOOT, "") == reading.boot) prefs.getLong(KEY_SEQ, 0L) else 0L
        if (reading.historySeq <= since) return

        val now = System.currentTimeMillis()
        val missing = reading.historySeq - since
        if (missing <= 1 && now - lastHistoryPullAt < plan.historyIntervalMs) return
        lastHistoryPullAt = now

        val store = ReadingStore.get(context)
        for (page in 0 until MAX_PAGES_PER_CYCLE) {
            val result = Esp8266SensorClient.fetchHistory(espIp, since) ?: break
            if (result.boot != reading.boot) break
            withContext(Dispatchers.IO) { store.insertReadings(result.rows) }
            val newest = result.rows.maxOfOrNull { it.seq } ?: result.last
            since = maxOf(since, newest)
            prefs.edit {
                putString(KEY_BOOT, reading.boot)
                putLong(KEY_SEQ, since)
            }
            if (since >= result.last || result.rows.isEmpty()) break
        }
    }

    private suspend fun flushPendingCommands(context: Context, espIp: String) {
        val store = ReadingStore.get(context)
        val pending = withContext(Dispatchers.IO) { store.pendingCommands() }
        for (cmd in pending) {
            when (Esp8266SensorClient.sendCommand(espIp, cmd.payload)) {
                CommandResult.OK, CommandResult.REJECTED, CommandResult.NOT_CONFIGURED ->
                    withContext(Dispatchers.IO) { store.removePendingCommand(cmd.type) }
                CommandResult.UNREACHABLE -> return
            }
        }
    }

    suspend fun refreshCounters(context: Context) = withContext(Dispatchers.IO) {
        val store = ReadingStore.get(context)
        val total = store.countAll()
        val unsynced = store.countUnsynced()
        val pending = store.pendingCommands().size
        IotStatus.update {
            it.copy(
                localTotal = total,
                localUnsynced = unsynced,
                pendingCommands = pending,
                keyConfigured = IotSecurity.isConfigured,
                cloudConfigured = CloudSync.isConfigured,
                usbState = UsbSerialLink.state.label
            )
        }
    }
}
