package com.videostudio.app

import com.videostudio.app.cloud.SealedBox
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest

/** 3.32: the sealed box GitHub needs for secrets, checked byte for byte against libsodium (vectors made with PyNaCl 1.6.2). */
class SealedBoxTest {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun sha(b: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(b))

    @Test fun matchesLibsodium() {
        val sk = ByteArray(32) { (it + 1).toByte() }
        val pk = SealedBox.publicKey(sk)
        assertEquals("07a37cbc142093c8b755dc1b10e86cb426374ad16aa853ed0bdfc0b2b86d1c7c", hex(pk))
        val esk = ByteArray(32) { ((it * 7 + 3) % 256).toByte() }
        val cases = listOf(
            ByteArray(0) to "30d27a09d832ee530328afd1eb32d4d67ac4ad086ada211593d7be0cfd8af7b7",
            "{\"gemini_key\":\"abc\"}".toByteArray() to "9d768e2519b18f17270e715e0dcb26dc0b6104760a1e770cd0004bf51f9b5681",
            ByteArray(768) { (it % 256).toByte() } to "a4d1ffabe1d421abe929fea2f841ec40e69e30a59d3220d3126639b563e6c3c2",
        )
        for ((m, want) in cases) {
            val out = SealedBox.seal(m, pk, esk)
            assertEquals(32 + 16 + m.size, out.size)
            assertEquals("size ${m.size}", want, sha(out))
        }
        assertEquals("bb50ff9e82a574cfbf820e97f60fb9c143ec7415cf514f8cfd98eff59e059614", hex(SealedBox.seal(ByteArray(0), pk, esk).copyOf(32)))
    }
}
