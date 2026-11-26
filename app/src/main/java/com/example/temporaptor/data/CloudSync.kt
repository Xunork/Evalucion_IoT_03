package com.example.temporaptor.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.temporaptor.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object CloudSync {
    enum class Result { OK, NOTHING_TO_SEND, NOT_CONFIGURED, NO_INTERNET, FAILED }

    private const val BATCH = 200
    private const val MAX_BACKOFF_MS = 30 * 60_000L

    val isConfigured: Boolean
        get() = BuildConfig.SYNC_SCRIPT_URL.startsWith("https://") && IotSecurity.isSyncKeyConfigured

    @Volatile private var lastAttemptAt = 0L
    @Volatile private var failures = 0

    fun hasValidatedInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun maybeSync(context: Context, plan: EnergyPolicy.Plan, force: Boolean = false): Result? {
        val store = ReadingStore.get(context)
        val pending = withContext(Dispatchers.IO) { store.countUnsynced() }
        if (pending == 0) return null
        val now = System.currentTimeMillis()
        val backoff = if (failures == 0) 0L else minOf(MAX_BACKOFF_MS, 30_000L shl minOf(failures, 6))
        val due = now - lastAttemptAt >= maxOf(plan.cloudSyncIntervalMs, backoff)
        if (!force && (!due || pending < plan.cloudSyncMinBatch)) return null
        return syncNow(context)
    }

    suspend fun syncNow(context: Context): Result = withContext(Dispatchers.IO) {
        lastAttemptAt = System.currentTimeMillis()
        val result = doSync(context)
        failures = if (result == Result.FAILED || result == Result.NO_INTERNET) failures + 1 else 0
        val store = ReadingStore.get(context)
        IotStatus.update {
            it.copy(
                localUnsynced = store.countUnsynced(),
                localTotal = store.countAll(),
                cloudConfigured = isConfigured,
                lastCloudSyncAt = if (result == Result.OK) System.currentTimeMillis() else it.lastCloudSyncAt,
                lastCloudResult = when (result) {
                    Result.OK, Result.NOTHING_TO_SEND -> "Al día"
                    Result.NOT_CONFIGURED -> "Sin destino configurado (datos guardados en el teléfono)"
                    Result.NO_INTERNET -> "Sin Internet: se reintentará"
                    Result.FAILED -> "Error al subir: se reintentará"
                }
            )
        }
        result
    }

    private fun doSync(context: Context): Result {
        if (!isConfigured) return Result.NOT_CONFIGURED
        if (!hasValidatedInternet(context)) return Result.NO_INTERNET
        val store = ReadingStore.get(context)
        var sentAny = false
        repeat(10) {
            val rows = store.unsynced(BATCH)
            if (rows.isEmpty()) return if (sentAny) Result.OK else Result.NOTHING_TO_SEND
            val data = JSONObject()
                .put("lote", UUID.randomUUID().toString())
                .put("dispositivo", "temporaptor-android")
                .put("filas", JSONArray().apply {
                    rows.forEach { r ->
                        put(JSONArray().apply {
                            put(r.timestamp); put(r.boot); put(r.seq)
                            put(r.temp.toDouble()); put(r.airHumidity.toDouble()); put(r.soilHumidity.toDouble())
                            put(if (r.alarm) 1 else 0)
                        })
                    }
                })
                .toString()
            val body = JSONObject().put("datos", data).put("sig", IotSecurity.signForCloud(data)).toString()
            if (!post(body)) return Result.FAILED
            store.markSynced(rows.map { it.id })
            sentAny = true
        }
        return Result.OK
    }

    private fun post(body: String): Boolean = try {
        val conn = (URL(BuildConfig.SYNC_SCRIPT_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
        conn.disconnect()
        (try { JSONObject(text) } catch (_: Exception) { null })?.optBoolean("ok") == true
    } catch (_: Exception) {
        false
    }
}
