package org.openstrap.protocol.sync

import kotlinx.datetime.TimeZone
import org.openstrap.core.strap.HistoryKeeper
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.catching
import org.openstrap.protocol.hex
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.RawHistoryRecord
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.PaiCodec
import org.openstrap.protocol.services.ReadinessCodec
import org.openstrap.protocol.services.SleepModuleCodec
import org.openstrap.protocol.u8

/**
 * The history sync's jobs on channel modules rather than GDSP (Zepp 10.10.5): readiness `08`, `0C`, `06` (0x0049), PAI
 * `0C` (0x0022), and the module version queries that gate them and the sleep plan job.
 */
internal class ZeppChannelJobs(
    private val session: ChannelSession,
    private val keeper: HistoryKeeper,
    private val zone: TimeZone,
    private val versions: ModuleVersions,
    private val clock: () -> Long,
    private val log: (String) -> Unit,
) {
    /** The modules' version replies, asked once per connection, so kept beside the connection. By endpoint. */
    class ModuleVersions {
        val known = mutableMapOf<Int, Int>()
    }

    /**
     * A readiness module job (Zepp's `jo00`, `ma80`, `fm00`): `<op> since` from its own cursor, the records stored,
     * the cursor then at the last record + 1 s. The score keeps its table; stress threshold and data are kept raw.
     * False when the reply isn't one.
     */
    suspend fun readiness(op: Int): Boolean {
        val now = clock()
        val key = "gdsp_readiness_${op.hex(2)}"
        val since = ZeppCursors.read(keeper, key, now, zone)
        val reply = session.request(Endpoints.READINESS, ReadinessCodec.request(op, since), CHANNEL_JOB_MS) {
            it.isNotEmpty() && it.u8(0) == op + 1
        }
        val last = if (op == ReadinessCodec.SCORE) storeScores(reply) else storeRaw(op, reply)
        last?.takeIf { it > 0 }?.let { keeper.setPlace(key, ZeppCursors.onWrite(it + 1, now)) }
        return last != null
    }

    /** The newest score's day, 0 for none, null for no score reply. */
    private suspend fun storeScores(reply: ByteArray): Long? {
        val scores = ReadinessCodec.parseScores(reply) ?: return null
        log("readiness: ${scores.size} scores")
        if (scores.isNotEmpty()) keeper.store(scores)
        return scores.maxOfOrNull { it.day } ?: 0
    }

    /** The newest record's time, 0 for none, null for no reply. */
    private suspend fun storeRaw(op: Int, reply: ByteArray): Long? {
        val records = ReadinessCodec.parseRecords(op, reply) ?: return null
        log("readiness ${op.hex(2)}: ${records.size} records")
        val type = if (op == ReadinessCodec.DATA) READINESS_DATA_TYPE else STRESS_THRESHOLD_TYPE
        if (records.isNotEmpty()) keeper.store(records.map { (t, raw) -> RawHistoryRecord(type, t, raw) })
        return records.maxOfOrNull { it.first } ?: 0
    }

    /** PAI from the PAI module, as Zepp's `whx`: `0C since` from PAI's cursor (13), the records stored, then the cursor. */
    suspend fun pai(): Boolean {
        val now = clock()
        val key = HelioSync.keyOf(HistoryDataType.PAI)
        val reply = session.request(Endpoints.PAI, PaiCodec.query(ZeppCursors.read(keeper, key, now, zone)), CHANNEL_JOB_MS) {
            PaiCodec.isReply(it)
        }
        val records = PaiCodec.parse(reply)
        log("pai: " + (records?.let { "${it.size} records" } ?: "${reply.size} bytes, not read"))
        if (!records.isNullOrEmpty()) {
            keeper.store(records)
            keeper.setPlace(key, ZeppCursors.onWrite(records.maxOf { it.timestamp } + 1, now))
        }
        return records != null
    }

    /** Whether the strap's sleep module (0x0032 `01`) is version 2 or more, asked once per strap as Zepp caches it. */
    suspend fun sleepPlanSupported(): Boolean {
        val known = keeper.place(SLEEP_MODULE_KEY)
        val version = known ?: if (session.services.has(Endpoints.SLEEP)) {
            catching {
                session.request(Endpoints.SLEEP, SleepModuleCodec.versionRequest, CHANNEL_JOB_MS) { it.isNotEmpty() && it.u8(0) == 2 }
            }.getOrNull()?.let(SleepModuleCodec::parseVersion)?.toLong()
                .also { log("sleep module version $it") }
                ?.also { keeper.setPlace(SLEEP_MODULE_KEY, it) }
        } else {
            null
        }
        return (version ?: 0) >= SLEEP_PLAN_VERSION
    }

    suspend fun paiVersion(): Int? = moduleVersion(Endpoints.PAI, PaiCodec.versionRequest, PaiCodec::parseVersion)

    suspend fun readinessVersion(): Int? =
        moduleVersion(Endpoints.READINESS, ReadinessCodec.versionRequest, ReadinessCodec::parseVersion)

    /** A module's version reply, asked once per connection, only when the strap lists the module. */
    private suspend fun moduleVersion(endpoint: Int, request: ByteArray, parse: (ByteArray) -> Int?): Int? {
        if (!session.services.has(endpoint)) return null
        return versions.known[endpoint] ?: catching { session.request(endpoint, request, CHANNEL_JOB_MS) { parse(it) != null } }
            .getOrNull()?.let(parse)
            .also { log("module ${endpoint.hex(ENDPOINT_DIGITS)} version $it") }
            ?.also { versions.known[endpoint] = it }
    }

    private companion object {
        /** The sleep module's version (0x0032), asked once per strap; cleared with the strap's cursors. */
        const val SLEEP_MODULE_KEY = "gdsp_sleep_module"
        const val SLEEP_PLAN_VERSION = 2

        /** Readiness records kept raw are typed as Zepp's cursor ids for them (`vt80`). */
        const val READINESS_DATA_TYPE = -1
        const val STRESS_THRESHOLD_TYPE = -3

        /** Zepp's 20 s for a channel job's reply. */
        const val CHANNEL_JOB_MS = 20_000L
        const val ENDPOINT_DIGITS = 4
    }
}
