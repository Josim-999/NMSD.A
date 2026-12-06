package com.videostudio.app.cloud

import java.math.BigInteger
import java.security.SecureRandom

/**
 * 3.32: libsodium's crypto_box_seal (X25519 + XSalsa20-Poly1305, nonce = BLAKE2b(epk || pk)), which GitHub requires
 * for Actions secrets. Written out here (about 150 lines) instead of adding a crypto library, so the APK stays light.
 * Checked byte for byte against libsodium (PyNaCl) in V332Test.
 */
object SealedBox {
    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24: BigInteger = BigInteger.valueOf(121665)
    private val BASE = ByteArray(32).also { it[0] = 9 }

    fun seal(message: ByteArray, publicKey: ByteArray): ByteArray {
        val esk = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return seal(message, publicKey, esk)
    }

    /** Deterministic form (given ephemeral secret key), for the libsodium cross-check. */
    fun seal(message: ByteArray, publicKey: ByteArray, esk: ByteArray): ByteArray {
        require(publicKey.size == 32 && esk.size == 32)
        val epk = x25519(esk, BASE)
        val nonce = blake2b(epk + publicKey, 24)
        val k = hsalsa20(x25519(esk, publicKey), ByteArray(16))
        return epk + secretbox(message, nonce, k)
    }

    fun publicKey(secret: ByteArray): ByteArray = x25519(secret, BASE)

    // ---- X25519 (RFC 7748) ----
    fun x25519(k: ByteArray, u: ByteArray): ByteArray {
        val kk = k.copyOf()
        kk[0] = (kk[0].toInt() and 248).toByte()
        kk[31] = ((kk[31].toInt() and 127) or 64).toByte()
        val scalar = le(kk)
        val uu = u.copyOf(); uu[31] = (uu[31].toInt() and 127).toByte()
        val x1 = le(uu).mod(P)
        var x2 = BigInteger.ONE; var z2 = BigInteger.ZERO; var x3 = x1; var z3 = BigInteger.ONE
        var swap = false
        for (t in 254 downTo 0) {
            val kt = scalar.testBit(t)
            if (swap != kt) { var tmp = x2; x2 = x3; x3 = tmp; tmp = z2; z2 = z3; z3 = tmp }
            swap = kt
            val a = x2.add(z2).mod(P); val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P); val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P); val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P); val cb = c.multiply(b).mod(P)
            x3 = da.add(cb).pow(2).mod(P)
            z3 = x1.multiply(da.subtract(cb).pow(2)).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e))).mod(P)
        }
        if (swap) { x2 = x3; z2 = z3 }
        return toLe(x2.multiply(z2.modPow(P.subtract(BigInteger.valueOf(2)), P)).mod(P), 32)
    }

    private fun le(b: ByteArray) = BigInteger(1, b.reversedArray())
    private fun toLe(v: BigInteger, n: Int): ByteArray {
        val be = v.toByteArray()
        val out = ByteArray(n)
        for (i in 0 until n) { val j = be.size - 1 - i; if (j >= 0) out[i] = be[j] }
        return out
    }

    // ---- Salsa20 family ----
    private fun rotl(x: Int, n: Int) = (x shl n) or (x ushr (32 - n))
    private fun word(b: ByteArray, o: Int) = (b[o].toInt() and 255) or ((b[o + 1].toInt() and 255) shl 8) or ((b[o + 2].toInt() and 255) shl 16) or ((b[o + 3].toInt() and 255) shl 24)
    private val SIGMA = "expand 32-byte k".toByteArray(Charsets.US_ASCII)

    private fun rounds(x: IntArray) {
        repeat(10) {
            x[4] = x[4] xor rotl(x[0] + x[12], 7); x[8] = x[8] xor rotl(x[4] + x[0], 9)
            x[12] = x[12] xor rotl(x[8] + x[4], 13); x[0] = x[0] xor rotl(x[12] + x[8], 18)
            x[9] = x[9] xor rotl(x[5] + x[1], 7); x[13] = x[13] xor rotl(x[9] + x[5], 9)
            x[1] = x[1] xor rotl(x[13] + x[9], 13); x[5] = x[5] xor rotl(x[1] + x[13], 18)
            x[14] = x[14] xor rotl(x[10] + x[6], 7); x[2] = x[2] xor rotl(x[14] + x[10], 9)
            x[6] = x[6] xor rotl(x[2] + x[14], 13); x[10] = x[10] xor rotl(x[6] + x[2], 18)
            x[3] = x[3] xor rotl(x[15] + x[11], 7); x[7] = x[7] xor rotl(x[3] + x[15], 9)
            x[11] = x[11] xor rotl(x[7] + x[3], 13); x[15] = x[15] xor rotl(x[11] + x[7], 18)
            x[1] = x[1] xor rotl(x[0] + x[3], 7); x[2] = x[2] xor rotl(x[1] + x[0], 9)
            x[3] = x[3] xor rotl(x[2] + x[1], 13); x[0] = x[0] xor rotl(x[3] + x[2], 18)
            x[6] = x[6] xor rotl(x[5] + x[4], 7); x[7] = x[7] xor rotl(x[6] + x[5], 9)
            x[4] = x[4] xor rotl(x[7] + x[6], 13); x[5] = x[5] xor rotl(x[4] + x[7], 18)
            x[11] = x[11] xor rotl(x[10] + x[9], 7); x[8] = x[8] xor rotl(x[11] + x[10], 9)
            x[9] = x[9] xor rotl(x[8] + x[11], 13); x[10] = x[10] xor rotl(x[9] + x[8], 18)
            x[12] = x[12] xor rotl(x[15] + x[14], 7); x[13] = x[13] xor rotl(x[12] + x[15], 9)
            x[14] = x[14] xor rotl(x[13] + x[12], 13); x[15] = x[15] xor rotl(x[14] + x[13], 18)
        }
    }

    private fun state(k: ByteArray, n16: ByteArray): IntArray = IntArray(16).also { s ->
        s[0] = word(SIGMA, 0); s[5] = word(SIGMA, 4); s[10] = word(SIGMA, 8); s[15] = word(SIGMA, 12)
        for (i in 0 until 4) { s[1 + i] = word(k, 4 * i); s[11 + i] = word(k, 16 + 4 * i); s[6 + i] = word(n16, 4 * i) }
    }

    private fun putWord(out: ByteArray, o: Int, v: Int) { for (i in 0 until 4) out[o + i] = (v ushr (8 * i)).toByte() }

    fun hsalsa20(k: ByteArray, n16: ByteArray): ByteArray {
        val x = state(k, n16); rounds(x)
        val out = ByteArray(32)
        intArrayOf(0, 5, 10, 15, 6, 7, 8, 9).forEachIndexed { i, w -> putWord(out, 4 * i, x[w]) }
        return out
    }

    /** XSalsa20 key stream of [len] bytes. */
    private fun xsalsa20(k: ByteArray, n24: ByteArray, len: Int): ByteArray {
        val sub = hsalsa20(k, n24.copyOfRange(0, 16))
        val out = ByteArray(len)
        var counter = 0L
        var o = 0
        while (o < len) {
            val n16 = n24.copyOfRange(16, 24) + ByteArray(8).also { for (i in 0 until 8) it[i] = (counter ushr (8 * i)).toByte() }
            val init = state(sub, n16)
            val x = init.copyOf(); rounds(x)
            val block = ByteArray(64)
            for (i in 0 until 16) putWord(block, 4 * i, x[i] + init[i])
            val take = minOf(64, len - o)
            System.arraycopy(block, 0, out, o, take)
            o += take; counter++
        }
        return out
    }

    /** crypto_secretbox_easy: MAC (16) followed by the cipher text. */
    fun secretbox(m: ByteArray, n24: ByteArray, k: ByteArray): ByteArray {
        val stream = xsalsa20(k, n24, 32 + m.size)
        val c = ByteArray(m.size) { (m[it].toInt() xor stream[32 + it].toInt()).toByte() }
        return poly1305(c, stream.copyOfRange(0, 32)) + c
    }

    // ---- Poly1305 ----
    private val P130: BigInteger = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5))
    private val CLAMP = BigInteger("0ffffffc0ffffffc0ffffffc0fffffff", 16)

    fun poly1305(m: ByteArray, key: ByteArray): ByteArray {
        val r = le(key.copyOfRange(0, 16)).and(CLAMP)
        val s = le(key.copyOfRange(16, 32))
        var acc = BigInteger.ZERO
        var i = 0
        while (i < m.size) {
            val chunk = m.copyOfRange(i, minOf(i + 16, m.size)) + byteArrayOf(1)
            acc = acc.add(le(chunk)).multiply(r).mod(P130)
            i += 16
        }
        return toLe(acc.add(s).mod(BigInteger.ONE.shiftLeft(128)), 16)
    }

    // ---- BLAKE2b (unkeyed) ----
    private val IV = arrayOf(
        "6a09e667f3bcc908", "bb67ae8584caa73b", "3c6ef372fe94f82b", "a54ff53a5f1d36f1",
        "510e527fade682d1", "9b05688c2b3e6c1f", "1f83d9abfb41bd6b", "5be0cd19137e2179",
    ).map { java.lang.Long.parseUnsignedLong(it, 16) }.toLongArray()
    private val SIGMA2 = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15), intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
        intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4), intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
        intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13), intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
        intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11), intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
        intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5), intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
    )

    fun blake2b(input: ByteArray, outLen: Int): ByteArray {
        val h = IV.copyOf()
        h[0] = h[0] xor (0x01010000L or outLen.toLong())
        var t = 0L
        val blocks = if (input.isEmpty()) 1 else (input.size + 127) / 128
        for (bi in 0 until blocks) {
            val start = bi * 128
            val end = minOf(start + 128, input.size)
            val block = ByteArray(128); System.arraycopy(input, start, block, 0, end - start)
            t += (end - start)
            compress(h, block, t, bi == blocks - 1)
        }
        val out = ByteArray(64)
        for (i in 0 until 8) for (j in 0 until 8) out[8 * i + j] = (h[i] ushr (8 * j)).toByte()
        return out.copyOf(outLen)
    }

    private fun compress(h: LongArray, block: ByteArray, t: Long, last: Boolean) {
        val m = LongArray(16) { i -> var v = 0L; for (j in 7 downTo 0) v = (v shl 8) or (block[8 * i + j].toLong() and 255); v }
        val v = LongArray(16)
        for (i in 0 until 8) { v[i] = h[i]; v[i + 8] = IV[i] }
        v[12] = v[12] xor t
        if (last) v[14] = v[14].inv()
        fun g(a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
            v[a] = v[a] + v[b] + x; v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
            v[c] = v[c] + v[d]; v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
            v[a] = v[a] + v[b] + y; v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
            v[c] = v[c] + v[d]; v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
        }
        for (r in 0 until 12) {
            val s = SIGMA2[r % 10]
            g(0, 4, 8, 12, m[s[0]], m[s[1]]); g(1, 5, 9, 13, m[s[2]], m[s[3]])
            g(2, 6, 10, 14, m[s[4]], m[s[5]]); g(3, 7, 11, 15, m[s[6]], m[s[7]])
            g(0, 5, 10, 15, m[s[8]], m[s[9]]); g(1, 6, 11, 12, m[s[10]], m[s[11]])
            g(2, 7, 8, 13, m[s[12]], m[s[13]]); g(3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) h[i] = h[i] xor v[i] xor v[i + 8]
    }
}
