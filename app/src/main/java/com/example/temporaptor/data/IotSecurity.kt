package com.example.temporaptor.data

import com.example.temporaptor.BuildConfig
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object IotSecurity {
    private val deviceKey: ByteArray by lazy { hexToBytes(BuildConfig.IOT_HMAC_KEY) }
    private val syncKey: ByteArray by lazy { hexToBytes(BuildConfig.SYNC_HMAC_KEY) }

    val isConfigured: Boolean
        get() = deviceKey.size == 32

    val isSyncKeyConfigured: Boolean
        get() = syncKey.size == 32

    fun sign(message: String): String = hmacHex(deviceKey, message)

    fun signForCloud(message: String): String = hmacHex(syncKey, message)

    fun verifySignedJson(raw: String): String? = verifySignedJson(deviceKey, raw)

    fun hmacHex(key: ByteArray, message: String): String {
        if (key.isEmpty()) return ""
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun verifySignedJson(key: ByteArray, raw: String): String? {
        if (key.isEmpty()) return null
        val text = raw.trim()
        val marker = ",\"sig\":\""
        val i = text.lastIndexOf(marker)
        if (i < 0 || !text.endsWith("\"}")) return null
        val body = text.substring(0, i) + "}"
        val sig = text.substring(i + marker.length, text.length - 2)
        val expected = hmacHex(key, body)
        val ok = MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            sig.lowercase().toByteArray(Charsets.US_ASCII)
        )
        return if (ok) body else null
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0 || clean.any { it.digitToIntOrNull(16) == null }) return ByteArray(0)
        return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}
