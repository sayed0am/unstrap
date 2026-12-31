package org.openstrap.protocol.crypto

import org.openstrap.protocol.secureRandomBytes

/**
 * ECDH on NIST B-163 (sect163r2), the curve the strap uses for its auth handshake.
 *
 * Field GF(2^163) with f(x) = x^163 + x^7 + x^6 + x^3 + 1, curve y^2 + xy = x^3 + x^2 + b.
 * Field elements are polynomials stored as [Bits256] bit sets. Performance is irrelevant here:
 * one key generation and one shared-secret computation per connection.
 *
 * Wire format (docs/protocol.md, "Login"): scalars and coordinates are 24-byte little-endian.
 * Public key = X || Y (48 bytes, no prefix); shared secret = X coordinate (24 bytes).
 */
object B163 {
    private const val M = 163
    private val F: Bits256 = Bits256.bit(163) xor Bits256.bit(7) xor Bits256.bit(6) xor Bits256.bit(3) xor Bits256.ONE
    private val A: Bits256 = Bits256.ONE
    val B: Bits256 = Bits256.fromHex("20a601907b8c953ca1481eb10512f78744a3205fd")
    val GX: Bits256 = Bits256.fromHex("3f0eba16286a2d57ea0991168d4994637e8343e36")
    val GY: Bits256 = Bits256.fromHex("0d51fbc6c71a0094fa2cdd545b11c5c0c797324f1")
    val N: Bits256 = Bits256.fromHex("40000000000000000000292fe77e70c12a4234c33")

    const val SCALAR_BYTES = 24
    const val PUBLIC_KEY_BYTES = 48

    /** An affine point; [INFINITY] is the identity. */
    data class Point(val x: Bits256, val y: Bits256) {
        companion object {
            // Coordinates no field element can have (bit 255 set), so no real point equals it.
            val INFINITY = Point(Bits256.bit(255), Bits256.bit(255))
        }
        val isInfinity get() = this == INFINITY
    }

    val G = Point(GX, GY)

    // --- GF(2^163) arithmetic -------------------------------------------------------------

    private fun add(a: Bits256, b: Bits256) = a xor b

    private fun reduce(v: Bits256): Bits256 {
        var r = v
        while (r.bitLength > M) r = r xor (F shl (r.bitLength - 1 - M))
        return r
    }

    internal fun mul(a: Bits256, b: Bits256): Bits256 {
        var result = Bits256.ZERO
        var x = a
        for (i in 0 until b.bitLength) {
            if (b.testBit(i)) result = result xor x
            x = x shl 1
            if (x.testBit(M)) x = x xor F
        }
        return reduce(result)
    }

    private fun sqr(a: Bits256) = mul(a, a)

    /** Inverse via the extended Euclidean algorithm for binary polynomials. */
    internal fun inv(a: Bits256): Bits256 {
        require(!a.isZero) { "Zero has no inverse" }
        var u = a; var v = F
        var g1 = Bits256.ONE; var g2 = Bits256.ZERO
        while (u != Bits256.ONE) {
            var j = u.bitLength - v.bitLength
            if (j < 0) {
                u = v.also { v = u }
                g1 = g2.also { g2 = g1 }
                j = -j
            }
            u = u xor (v shl j)
            g1 = g1 xor (g2 shl j)
        }
        return reduce(g1)
    }

    // --- Curve arithmetic -----------------------------------------------------------------

    fun isOnCurve(p: Point): Boolean {
        if (p.isInfinity) return true
        if (p.x.bitLength > M || p.y.bitLength > M) return false
        val lhs = add(sqr(p.y), mul(p.x, p.y))
        val x2 = sqr(p.x)
        val rhs = add(add(mul(x2, p.x), mul(A, x2)), B)
        return lhs == rhs
    }

    fun pointAdd(p: Point, q: Point): Point {
        if (p.isInfinity) return q
        if (q.isInfinity) return p
        if (p.x == q.x) return if (p.y == q.y) pointDouble(p) else Point.INFINITY
        val lambda = mul(add(p.y, q.y), inv(add(p.x, q.x)))
        val x3 = add(add(add(add(sqr(lambda), lambda), p.x), q.x), A)
        val y3 = add(add(mul(lambda, add(p.x, x3)), x3), p.y)
        return Point(x3, y3)
    }

    fun pointDouble(p: Point): Point {
        if (p.isInfinity || p.x.isZero) return Point.INFINITY
        val lambda = add(p.x, mul(p.y, inv(p.x)))
        val x3 = add(add(sqr(lambda), lambda), A)
        val y3 = add(sqr(p.x), mul(add(lambda, Bits256.ONE), x3))
        return Point(x3, y3)
    }

    fun multiply(k: Bits256, p: Point): Point {
        var result = Point.INFINITY
        for (i in k.bitLength - 1 downTo 0) {
            result = pointDouble(result)
            if (k.testBit(i)) result = pointAdd(result, p)
        }
        return result
    }

    // --- Encoding ------------------------------------------------------------------------

    fun toLe(v: Bits256, size: Int = SCALAR_BYTES): ByteArray = v.toLe(size)

    fun fromLe(bytes: ByteArray): Bits256 = Bits256.fromLe(bytes)

    fun encodePoint(p: Point): ByteArray = toLe(p.x) + toLe(p.y)

    fun decodePoint(bytes: ByteArray): Point {
        require(bytes.size == PUBLIC_KEY_BYTES) { "Public key must be $PUBLIC_KEY_BYTES bytes" }
        val p = Point(fromLe(bytes.copyOfRange(0, 24)), fromLe(bytes.copyOfRange(24, 48)))
        require(isOnCurve(p)) { "Device public key is not on B-163" }
        // The cofactor is 2: the order-2 point (0, sqrt(b)) is on the curve and would make the shared X coordinate 0.
        require(multiply(N, p).isInfinity) { "Device public key is not in the B-163 subgroup of order N" }
        return p
    }

    // --- ECDH ----------------------------------------------------------------------------

    class KeyPair(val privateKey: Bits256) {
        val publicKey: ByteArray = encodePoint(multiply(privateKey, G))
    }

    /** [random] returns that many random bytes. The default is the platform's secure source. */
    fun generateKeyPair(random: (Int) -> ByteArray = ::secureRandomBytes): KeyPair {
        val bits = N.bitLength
        val bytes = (bits + 7) / 8
        while (true) {
            // A uniform value below 2^bits, as BigInteger(bits, random) gave, kept only when it is in 1 until N.
            val raw = random(bytes).copyOf()
            require(raw.size == bytes) { "The random source gave ${raw.size} of $bytes bytes" }
            raw[bytes - 1] = (raw[bytes - 1].toInt() and ((1 shl (bits - (bytes - 1) * Byte.SIZE_BITS)) - 1)).toByte()
            val k = Bits256.fromLe(raw)
            if (!k.isZero && k < N) return KeyPair(k)
        }
    }

    /** Shared secret = X coordinate of priv·peer, 24 bytes little-endian. */
    fun sharedSecret(privateKey: Bits256, peerPublic: ByteArray): ByteArray {
        val s = multiply(privateKey, decodePoint(peerPublic))
        check(!s.isInfinity) { "Shared secret is the point at infinity" }
        return toLe(s.x)
    }
}
