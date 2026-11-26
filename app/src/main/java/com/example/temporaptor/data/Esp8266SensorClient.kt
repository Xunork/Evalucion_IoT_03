package com.example.temporaptor.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.net.URLEncoder

enum class LinkTransport { USB, WIFI }

data class Esp8266Reading(
    val temperatura: Float,
    val humedadAire: Float,
    val humedadTierra: Float,
    val adc: Int = 0,
    val alarma: Boolean = false,
    val sourceHost: String = "",
    val boardThresholds: List<Float>? = null,
    val transport: LinkTransport = LinkTransport.WIFI,
    val boot: String = "",
    val uptimeMs: Long = 0L,
    val manual: Boolean = false,
    val reason: String = "",
    val sensorOk: Boolean = true,
    val wifiMode: String = "",
    val rssi: Int = 0,
    val energyMode: String = "",
    val sampleMs: Long = 0L,
    val txDbm: Float = 0f,
    val historySeq: Long = 0L,
    val historyCount: Int = 0,
    val nonce: String = ""
) {
    val transportLabel: String
        get() = if (transport == LinkTransport.USB) "USB serie (CH340)" else "Wi-Fi ($sourceHost)"

    fun thresholdsMatch(t: Terrarium): Boolean {
        val b = boardThresholds ?: return true
        val expected = listOf(
            t.minTemp, t.maxTemp, t.minAirHumidity, t.maxAirHumidity,
            t.minSoilHumidity.toInt().toFloat(), t.maxSoilHumidity.toInt().toFloat()
        )
        return b.zip(expected).all { (board, app) -> kotlin.math.abs(board - app) < 0.15f }
    }
}

data class HistoryPage(val boot: String, val first: Long, val last: Long, val rows: List<StoredReading>)

enum class CommandResult { OK, UNREACHABLE, REJECTED, NOT_CONFIGURED }

object Esp8266SensorClient {
    private const val UDP_PORT = 4210
    private const val BOARD_AP_IP = "192.168.4.1"
    private const val REPLAY_TOLERANCE_MS = 10_000L

    @Volatile
    var lastConnectedHost: String = ""
        private set

    @Volatile
    var lastTransport: LinkTransport? = null
        private set

    @Volatile
    var subnetScanIntervalMs: Long = 60_000L

    @Volatile private var lastScanAt = 0L
    @Volatile private var lastNonce = ""
    @Volatile private var lastBoot = ""
    @Volatile private var lastUptime = 0L

    suspend fun fetchReading(preferredIp: String = ""): Esp8266Reading? = withContext(Dispatchers.IO) {
        UsbSerialLink.request("DATOS")?.let { raw ->
            accept(raw, "usb", LinkTransport.USB)?.let { return@withContext it }
        }

        val known = listOf(preferredIp.trim(), lastConnectedHost)
            .filter { it.isNotBlank() && it != "usb" }
            .distinct()
        for (host in known) {
            tryHttpHost(host)?.let { return@withContext it }
        }

        tryUdpDiscovery()?.let { return@withContext it }

        val now = System.currentTimeMillis()
        if (subnetScanIntervalMs > 0 && now - lastScanAt > subnetScanIntervalMs) {
            lastScanAt = now
            scanLocalSubnets()?.let { return@withContext it }
        }

        if (BOARD_AP_IP !in known) {
            tryHttpHost(BOARD_AP_IP)?.let { return@withContext it }
        }

        null
    }

    private fun accept(raw: String, host: String, transport: LinkTransport): Esp8266Reading? {
        val body = IotSecurity.verifySignedJson(raw)
        if (body == null) {
            IotStatus.onRejected()
            return null
        }
        val reading = parseJsonReading(body, host, transport) ?: return null
        if (reading.boot == lastBoot && reading.uptimeMs + REPLAY_TOLERANCE_MS < lastUptime) {
            IotStatus.onRejected()
            return null
        }
        IotStatus.onVerified()
        lastUptime = if (reading.boot == lastBoot) maxOf(lastUptime, reading.uptimeMs) else reading.uptimeMs
        lastBoot = reading.boot
        lastNonce = reading.nonce
        lastTransport = transport
        if (transport == LinkTransport.WIFI && host.isNotBlank()) lastConnectedHost = host
        return reading
    }

    private fun parseJsonReading(jsonStr: String, host: String, transport: LinkTransport): Esp8266Reading? {
        return try {
            val obj = JSONObject(jsonStr)
            val temp = obj.optDouble("temperatura", Double.NaN).toFloat()
            val humAire = obj.optDouble("humedadAire", Double.NaN).toFloat()
            val humTierra = obj.optDouble("humedadTierra", Double.NaN).toFloat()
            if (temp.isNaN() || humAire.isNaN() || humTierra.isNaN()) return null
            if (temp !in -20f..80f || humAire !in 0f..100f || humTierra !in 0f..100f) return null
            val thresholds = listOf("tMin", "tMax", "aMin", "aMax", "sMin", "sMax")
                .map { obj.optDouble(it, Double.NaN).toFloat() }
                .takeIf { list -> list.none { it.isNaN() } }
            Esp8266Reading(
                temperatura = temp,
                humedadAire = humAire,
                humedadTierra = humTierra,
                adc = obj.optInt("adc", 0),
                alarma = obj.optBoolean("alarma", false),
                sourceHost = if (transport == LinkTransport.USB) "USB" else host,
                boardThresholds = thresholds,
                transport = transport,
                boot = obj.optString("boot"),
                uptimeMs = obj.optLong("up"),
                manual = obj.optBoolean("manual"),
                reason = obj.optString("motivo"),
                sensorOk = obj.optBoolean("sensorOk", true),
                wifiMode = obj.optString("wifi"),
                rssi = obj.optInt("rssi"),
                energyMode = obj.optString("energia"),
                sampleMs = obj.optLong("muestreoMs"),
                txDbm = obj.optDouble("txDbm", 0.0).toFloat(),
                historySeq = obj.optLong("histSeq"),
                historyCount = obj.optInt("histCant"),
                nonce = obj.optString("nonce")
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchHistory(preferredIp: String, since: Long): HistoryPage? = withContext(Dispatchers.IO) {
        val raw = when (lastTransport) {
            LinkTransport.USB -> UsbSerialLink.request("HIST $since 40", 2500)
            LinkTransport.WIFI -> writeHost(preferredIp)?.let { httpGet("http://$it/historial?desde=$since&max=40", 2500).second }
            null -> null
        } ?: return@withContext null
        val body = IotSecurity.verifySignedJson(raw) ?: run { IotStatus.onRejected(); return@withContext null }
        try {
            val obj = JSONObject(body)
            val boot = obj.getString("boot")
            val items = obj.getJSONArray("items")
            val now = System.currentTimeMillis()
            val rows = (0 until items.length()).map { i ->
                val a = items.getJSONArray(i)
                StoredReading(
                    id = 0,
                    timestamp = now - a.getLong(1),
                    boot = boot,
                    seq = a.getLong(0),
                    temp = a.getDouble(2).toFloat(),
                    airHumidity = a.getDouble(3).toFloat(),
                    soilHumidity = a.getDouble(4).toFloat(),
                    alarm = a.getInt(5) == 1
                )
            }
            HistoryPage(boot, obj.optLong("primero"), obj.optLong("ultimo"), rows)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun sendThresholds(host: String, terrarium: Terrarium): Boolean =
        sendCommand(host, thresholdsPayload(terrarium)) == CommandResult.OK

    suspend fun sendControlCommand(host: String, activar: Boolean): Boolean =
        sendCommand(host, controlPayload(activar)) == CommandResult.OK

    fun thresholdsPayload(t: Terrarium): String =
        "umbrales;tMin:${t.minTemp};tMax:${t.maxTemp};aMin:${t.minAirHumidity};aMax:${t.maxAirHumidity}" +
                ";sMin:${t.minSoilHumidity.toInt()};sMax:${t.maxSoilHumidity.toInt()}"

    fun controlPayload(activar: Boolean): String = "control;accion:${if (activar) "activar" else "apagar"}"

    suspend fun sendCommand(host: String, payloadWithoutNonce: String): CommandResult = withContext(Dispatchers.IO) {
        if (!IotSecurity.isConfigured) return@withContext CommandResult.NOT_CONFIGURED
        if (lastNonce.isBlank() || lastTransport == null) fetchReading(host)
        if (lastTransport == null) return@withContext CommandResult.UNREACHABLE

        var rediscovered = false
        repeat(3) {
            val payload = "$payloadWithoutNonce;n:$lastNonce"
            val sig = IotSecurity.sign(payload)
            val raw = when (lastTransport) {
                LinkTransport.USB -> UsbSerialLink.request("CMD $payload $sig", 2000)
                else -> writeHost(host)?.let {
                    val p = URLEncoder.encode(payload, "UTF-8")
                    httpGet("http://$it/cmd?p=$p&s=$sig", 2000).second
                }
            }
            if (raw == null) {
                if (rediscovered || fetchReading(host) == null) return@withContext CommandResult.UNREACHABLE
                rediscovered = true
                return@repeat
            }

            val body = IotSecurity.verifySignedJson(raw)
                ?: run { IotStatus.onRejected(); return@withContext CommandResult.REJECTED }
            val obj = JSONObject(body)
            obj.optString("nonce").takeIf { it.isNotBlank() }?.let { lastNonce = it }
            when (obj.optString("error")) {
                "" -> return@withContext CommandResult.OK
                "nonce" -> Unit
                "bloqueado" -> return@withContext CommandResult.UNREACHABLE
                else -> return@withContext CommandResult.REJECTED
            }
        }
        CommandResult.REJECTED
    }

    private fun writeHost(configuredHost: String): String? {
        val target = lastConnectedHost.ifBlank { configuredHost.trim() }
        if (target.isBlank()) return null
        return target.removePrefix("http://").removePrefix("https://").trimEnd('/')
    }

    private fun httpGet(urlStr: String, timeoutMs: Int): Pair<Int, String?> {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                useCaches = false
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                code to stream?.bufferedReader()?.use { it.readText() }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            -1 to null
        }
    }

    private fun tryHttpHost(rawHost: String, timeoutMs: Int = 1200): Esp8266Reading? {
        val cleanHost = rawHost.removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (cleanHost.isBlank()) return null
        val (code, body) = httpGet("http://$cleanHost/datos", timeoutMs)
        if (code != 200 || body == null) return null
        return accept(body, cleanHost, LinkTransport.WIFI)
    }

    private fun localWifiAddresses(): List<Pair<Inet4Address, InetAddress?>> {
        val mobilePrefixes = listOf("rmnet", "ccmni", "pdp", "v4-", "tun", "dummy", "lo")
        return try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback && mobilePrefixes.none { p -> it.name.startsWith(p) } }
                .flatMap { it.interfaceAddresses }
                .mapNotNull { ia ->
                    val addr = ia.address as? Inet4Address ?: return@mapNotNull null
                    if (!addr.isSiteLocalAddress) return@mapNotNull null
                    addr to ia.broadcast
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun tryUdpDiscovery(): Esp8266Reading? {
        val targets = (localWifiAddresses().mapNotNull { it.second } +
                InetAddress.getByName("255.255.255.255")).distinct()
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket().apply {
                broadcast = true
                soTimeout = 1000
            }
            val msg = "TEMPORAPTOR_DISCOVER".toByteArray()
            for (addr in targets) {
                try {
                    socket.send(DatagramPacket(msg, msg.size, addr, UDP_PORT))
                } catch (_: Exception) {
                }
            }
            val buf = ByteArray(1024)
            val recv = DatagramPacket(buf, buf.size)
            socket.receive(recv)
            val response = String(recv.data, 0, recv.length)
            accept(response, recv.address?.hostAddress ?: "", LinkTransport.WIFI)
        } catch (_: Exception) {
            null
        } finally {
            socket?.close()
        }
    }

    private suspend fun scanLocalSubnets(): Esp8266Reading? = coroutineScope {
        val own = localWifiAddresses().map { it.first }
        val ownIps = own.map { it.hostAddress }.toSet()
        val candidates = own
            .map { it.address.let { b -> "${b[0].toInt() and 0xff}.${b[1].toInt() and 0xff}.${b[2].toInt() and 0xff}" } }
            .distinct()
            .flatMap { prefix -> (1..254).map { "$prefix.$it" } }
            .filter { it !in ownIps }

        candidates.map { ip ->
            async(Dispatchers.IO) {
                val open = try {
                    Socket().use { it.connect(InetSocketAddress(ip, 80), 400); true }
                } catch (_: Exception) {
                    false
                }
                if (open) tryHttpHost(ip) else null
            }
        }.awaitAll().firstOrNull { it != null }
    }
}
