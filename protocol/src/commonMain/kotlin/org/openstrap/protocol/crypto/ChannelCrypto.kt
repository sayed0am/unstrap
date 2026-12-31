package org.openstrap.protocol.crypto

import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.aesEcb
import org.openstrap.protocol.u32

/** AES-128-ECB without padding, the only block primitive the strap uses. */
object Aes {
    fun encrypt(key: ByteArray, data: ByteArray): ByteArray {
        require(key.size == 16 && data.size % 16 == 0)
        return aesEcb(key, data, encrypt = true)
    }

    fun decrypt(key: ByteArray, data: ByteArray): ByteArray {
        require(key.size == 16 && data.size % 16 == 0)
        return aesEcb(key, data, encrypt = false)
    }
}

/** Table for the standard CRC-32 (zlib, `java.util.zip.CRC32`): reflected, polynomial 0xEDB88320. */
@Suppress("MagicNumber") // The CRC-32 definition.
private val CRC_TABLE = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
    c
}

/** CRC-32 of [data] from [offset] for [length] bytes, as an unsigned value. */
@Suppress("MagicNumber") // The CRC-32 definition.
fun crc32(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Long {
    var c = -1
    for (i in offset until offset + length) c = CRC_TABLE[(c xor data[i].toInt()) and 0xFF] xor (c ushr 8)
    return (c.inv()).toLong() and 0xFFFFFFFFL
}

class DecryptException(message: String) : Exception(message)

/**
 * Per-connection channel encryption (docs/protocol.md, "Encryption").
 * Derived from the ECDH shared secret S (24 bytes) and the 16-byte auth key K.
 */
class ChannelCipher(sharedSecret: ByteArray, authKey: ByteArray) {
    init {
        require(sharedSecret.size >= 24 && authKey.size == 16)
    }

    val sessionKey: ByteArray = ByteArray(16) { (sharedSecret[8 + it].toInt() xor authKey[it].toInt()).toByte() }
    var txCounter: Long = sharedSecret.u32(0)
        private set
    var rxCounter: Long = sharedSecret.u32(4)
        private set

    private fun messageKey(sessionId: Int) = ByteArray(16) { (sessionKey[it].toInt() xor sessionId).toByte() }

    /** Returns the ciphertext; the chunk header's totalLength stays [payload].size. */
    fun encrypt(sessionId: Int, payload: ByteArray): ByteArray {
        val withCounter = ByteWriter().bytes(payload).u32(txCounter).toByteArray()
        val plain = ByteWriter().bytes(withCounter).u32(crc32(withCounter)).toByteArray()
        val padded = plain.copyOf(ceil16(plain.size))
        txCounter = (txCounter + 1) % MOD
        return Aes.encrypt(messageKey(sessionId), padded)
    }

    fun decrypt(sessionId: Int, cipher: ByteArray, totalLength: Int): ByteArray {
        if (cipher.size != encryptedSize(totalLength)) throw DecryptException("Bad encrypted length ${cipher.size}")
        val plain = Aes.decrypt(messageKey(sessionId), cipher)
        val payload = plain.copyOfRange(0, totalLength)
        val counter = plain.u32(totalLength)
        val crc = plain.u32(totalLength + 4)
        if (crc32(plain.copyOfRange(0, totalLength + 4)) != crc) throw DecryptException("CRC mismatch")
        if (((counter - rxCounter) + MOD) % MOD > REPLAY_WINDOW) throw DecryptException("Counter outside replay window")
        rxCounter = counter
        return payload
    }

    companion object {
        private const val MOD = 0xFFFFFFFFL
        private const val REPLAY_WINDOW = 100_000L
        fun ceil16(n: Int) = (n + 15) / 16 * 16
        fun encryptedSize(totalLength: Int) = ceil16(totalLength + 8)
    }
}
