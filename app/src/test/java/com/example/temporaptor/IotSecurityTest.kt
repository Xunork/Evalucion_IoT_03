package com.example.temporaptor

import com.example.temporaptor.data.IotSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IotSecurityTest {
    private val key = IotSecurity.hexToBytes("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")

    private fun signLikeBoard(body: String): String =
        body.dropLast(1) + ",\"sig\":\"" + IotSecurity.hmacHex(key, body) + "\"}"

    @Test
    fun hmac_matchesRfc4231Vector() {
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            IotSecurity.hmacHex("Jefe".toByteArray(), "what do ya want for nothing?")
        )
    }

    @Test
    fun signedJson_validSignature_isAccepted() {
        val body = """{"temperatura":24.50,"humedadAire":60.00,"nonce":"1a2b3c4d"}"""
        assertEquals(body, IotSecurity.verifySignedJson(key, signLikeBoard(body)))
    }

    @Test
    fun signedJson_tamperedValue_isRejected() {
        val signed = signLikeBoard("""{"temperatura":24.50,"humedadAire":60.00}""")
        assertNull(IotSecurity.verifySignedJson(key, signed.replace("24.50", "34.50")))
    }

    @Test
    fun signedJson_wrongKey_isRejected() {
        val signed = signLikeBoard("""{"temperatura":24.50}""")
        val otherKey = IotSecurity.hexToBytes("ff".repeat(32))
        assertNull(IotSecurity.verifySignedJson(otherKey, signed))
    }

    @Test
    fun signedJson_missingSignature_isRejected() {
        assertNull(IotSecurity.verifySignedJson(key, """{"temperatura":24.50}"""))
    }

    @Test
    fun hexToBytes_rejectsInvalidInput() {
        assertEquals(0, IotSecurity.hexToBytes("xyz").size)
        assertEquals(32, IotSecurity.hexToBytes("ab".repeat(32)).size)
        assertNotNull(IotSecurity.hexToBytes(""))
    }
}
