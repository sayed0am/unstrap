package org.openstrap.straps.pretendhelio

import kotlinx.coroutines.flow.MutableSharedFlow
import org.openstrap.protocol.StrapLink
import org.openstrap.protocol.crypto.Aes
import org.openstrap.protocol.crypto.B163
import org.openstrap.protocol.crypto.ChannelCipher
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.transport.AckStatus
import org.openstrap.protocol.transport.ChunkFlags
import org.openstrap.protocol.transport.Reassembler
import org.openstrap.protocol.transport.buildChunks

/**
 * A simulated strap speaking the device side of docs/protocol.md: version query, services list,
 * ECDH auth and an encrypted battery endpoint.
 */
// The numbers are the bytes on the wire, as docs/protocol.md has them.
@Suppress("MagicNumber")
class SimulatedStrap(private val authKey: ByteArray, private val moreServices: String = "") : StrapLink {
    override val payloadMtu = 20
    override val controlNotifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val dataNotifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)

    /** Where what the strap sends goes: the flows above, unless a test puts a Bluetooth link in between. */
    var sendControl: suspend (ByteArray) -> Unit = { controlNotifications.emit(it) }
    var sendData: suspend (ByteArray) -> Unit = { dataNotifications.emit(it) }

    /** Answers a message to one of the endpoints a test added, or null for none. */
    var answer: (endpoint: Int, payload: ByteArray) -> ByteArray? = { _, _ -> null }

    private val keys = B163.generateKeyPair()
    private val challenge = ByteArray(16) { (it * 5 + 1).toByte() }
    private var pendingCipher: ChannelCipher? = null
    private var cipher: ChannelCipher? = null
    private var deviceSession = 0
    val phoneAcks = mutableListOf<ByteArray>()
    /** Every message the phone sent, with the flags byte of its last chunk. */
    val received = MutableSharedFlow<Triple<Int, ByteArray, Int>>(replay = 32)
    private var lastFlags = 0
    /** Report the next encrypted message as lost (ACK status 3). */
    var loseNextEncrypted = false
    var encryptedAcks = 0

    private val reassembler = Reassembler({ true }, { sid, data, len ->
        // The device decrypts with its own rx counter, which starts at the phone's tx counter.
        checkNotNull(cipher) { "An encrypted message before the login" }.decrypt(sid, data, len)
    }) { msg -> received.tryEmit(Triple(msg.endpoint, msg.payload, lastFlags)); respond(msg.endpoint, msg.payload) }

    override suspend fun writeControl(data: ByteArray) {
        if (data.contentEquals(byteArrayOf(1))) {
            sendControl(byteArrayOf(2, 2, 1))
            return
        }
        if (data.size > 1) lastFlags = data[1].toInt() and 0xFF
        // The strap's ACK has the same `04 00 sess st idx` layout as the reassembler's.
        reassembler.accept(data)?.let { ack ->
            var status = ack[3].toInt()
            if (loseNextEncrypted && lastFlags and ChunkFlags.ENCRYPTED != 0 && lastFlags and ChunkFlags.LAST != 0) {
                loseNextEncrypted = false
                status = AckStatus.PACKET_LOST
            }
            encryptedAcks += if (lastFlags and ChunkFlags.ENCRYPTED != 0) 1 else 0
            sendControl(byteArrayOf(0x04, 0, ack[2], status.toByte(), ack[4]))
        }
        flushOutbox()
    }

    override suspend fun writeData(data: ByteArray) {
        phoneAcks += data
    }

    /** Services, auth, battery (encrypted) and connect, then [moreServices], each `endpoint u16, encrypted u8`. */
    private fun serviceList(): ByteArray {
        val more = moreServices.hexToBytes()
        return byteArrayOf(4, (4 + more.size / 3).toByte(), 0) + "0000 00 8200 00 2900 01 1500 00".hexToBytes() + more
    }

    /** The strap sends [payload] on [endpoint] by itself. */
    suspend fun push(endpoint: Int, payload: ByteArray) {
        outbox += endpoint to payload
        flushOutbox()
    }

    private val outbox = mutableListOf<Pair<Int, ByteArray>>()
    var authInfoAsked = false
    private fun respond(endpoint: Int, payload: ByteArray) {
        when (endpoint) {
            Endpoints.SERVICES -> outbox += endpoint to serviceList()
            Endpoints.AUTH -> when (payload[0].toInt()) {
                0 -> {
                    authInfoAsked = true
                    outbox += endpoint to "10 00 01 01 0100 01".hexToBytes()
                }
                4 -> {
                    val shared = B163.sharedSecret(keys.privateKey, payload.copyOfRange(4, 52))
                    pendingCipher = ChannelCipher(shared, authKey)
                    outbox += endpoint to byteArrayOf(0x10, 4, 1) + challenge + keys.publicKey
                }
                5 -> {
                    val c = checkNotNull(pendingCipher) { "The proof before the keys" }
                    val ok = payload.copyOfRange(1, 17).contentEquals(Aes.encrypt(authKey, challenge)) &&
                        payload.copyOfRange(17, 33).contentEquals(Aes.encrypt(c.sessionKey, challenge))
                    outbox += endpoint to byteArrayOf(0x10, 5, if (ok) 1 else 0x26)
                    if (ok) cipher = mirrored(c)
                }
            }
            Endpoints.BATTERY -> outbox += endpoint to (if (payload[0].toInt() == 1) "02 01" else "04 01 4d 00").hexToBytes()
            else -> answer(endpoint, payload)?.let { outbox += endpoint to it }
        }
    }

    /** Device-side cipher: its tx counter is the phone's rx counter and vice versa. */
    private fun mirrored(phoneView: ChannelCipher): ChannelCipher {
        val s = ByteArray(24)
        val tx = phoneView.rxCounter
        val rx = phoneView.txCounter
        for (i in 0..3) {
            s[i] = (tx ushr (8 * i)).toByte()
            s[4 + i] = (rx ushr (8 * i)).toByte()
        }
        // Bytes 8..23 must reproduce the same session key: S[8+i] xor K[i] == sessionKey[i].
        for (i in 0..15) s[8 + i] = (phoneView.sessionKey[i].toInt() xor authKey[i].toInt()).toByte()
        return ChannelCipher(s, authKey)
    }

    /** ConnectModule keep-alive ping (02 §11). */
    suspend fun ping() = push(Endpoints.CONNECT, byteArrayOf(0x03))

    private suspend fun flushOutbox() {
        while (outbox.isNotEmpty()) {
            val (endpoint, payload) = outbox.removeAt(0)
            val sid = deviceSession++ and 0xFF
            val c = cipher
            val encrypt = c != null && endpoint == Endpoints.BATTERY
            val body = if (encrypt) c.encrypt(sid, payload) else payload
            buildChunks(endpoint, sid, body, payload.size, encrypt, payloadMtu).forEach { sendData(it) }
        }
    }
}
