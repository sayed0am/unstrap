package org.openstrap.protocol.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.HistoryKeeper
import org.openstrap.core.strap.HistoryKind
import org.openstrap.core.strap.HistoryResult
import org.openstrap.core.strap.HistoryStep
import org.openstrap.core.strap.LinkLostException
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.catching
import org.openstrap.protocol.helio.HelioBluetooth
import org.openstrap.protocol.helio.valuesOf
import org.openstrap.protocol.hex
import org.openstrap.protocol.history.ActivityLayout
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.FetchCodec
import org.openstrap.protocol.history.GdspClient
import org.openstrap.protocol.history.GdspFetch
import org.openstrap.protocol.history.GdspMessage
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.HistoryRecord
import org.openstrap.protocol.history.HistoryTypeSpec
import org.openstrap.protocol.history.HistoryTypeSpecs
import org.openstrap.protocol.history.ParseContext
import org.openstrap.protocol.history.ParseResult
import org.openstrap.protocol.history.PreviousChunk
import org.openstrap.protocol.history.TodayActivityExtended
import org.openstrap.protocol.history.WorkoutFetch
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.PaiCodec
import org.openstrap.protocol.toHex
import kotlin.time.Clock
import kotlin.time.Instant

/** What the strap said once on this connection, kept for its later syncs. A new connection asks again, as Zepp does. */
internal class HelioFacts {
    var gdsp: GdspMessage.VersionReply? = null
    val modules = ZeppChannelJobs.ModuleVersions()
}

/**
 * One sync of the strap's history with the GDSP fetch protocol (docs/protocol.md, "History"), in Zepp's order and with
 * its cursors. Control runs over channel endpoint 0x004B when listed, otherwise HUAMI(0004); data always arrives on
 * HUAMI(0005). Each type keeps its own cursor so an interrupted sync resumes.
 */
// The sync's steps, each a small function.
@Suppress("TooManyFunctions")
internal class HelioSync(
    private val session: ChannelSession,
    private val link: BluetoothLink,
    private val keeper: HistoryKeeper,
    private val facts: HelioFacts,
    private val log: (String) -> Unit,
    private val zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    private val clock: () -> Long = { Clock.System.now().epochSeconds },
) {
    private val useChannel = session.services.has(Endpoints.HISTORY)
    private val control = Channel<GdspMessage>(Channel.UNLIMITED)
    private val data = Channel<ByteArray>(Channel.UNLIMITED)
    private val client = GdspClient(::send, control, data, log)
    private val channelJobs = ZeppChannelJobs(session, keeper, zone, facts.modules, clock, log)
    private val records = HelioRecords(zone, log)::plain

    /** Syncs every type, or only the codes in [only] (an on-demand sync after a data-available push). */
    suspend fun run(only: Set<Int>?, onStep: (HistoryStep) -> Unit): HistoryResult = listening("") {
        migrateCursorsOnce()
        listen()
        log("history: control via ${if (useChannel) "channel 0x004B" else "HUAMI(0004)"}")

        // Zepp's loader and job gates, before the first job: the sleep module once per strap, then the PAI module's,
        // the GDSP and the readiness module's versions once per connection.
        val sleepPlan = channelJobs.sleepPlanSupported()
        val paiVersion = channelJobs.paiVersion()
        val version = version()
        val advertised = version?.supportedTypes()
        val readinessVersion = channelJobs.readinessVersion()
        log("history version ${version?.version}, strap offers types ${advertised?.sorted()}" + only?.let { ", syncing $it" }.orEmpty())

        val gates = ZeppJobs.Gates(
            advertised, session.features, session.services::has, readinessVersion, paiVersion, sleepPlan, statisticsDue(),
        )
        val all = ZeppJobs.list(gates)
        val jobs = if (only == null) all else ZeppJobs.only(all, only)
        log("history jobs: ${jobs.joinToString { jobLabel(it) }}")
        // Zepp runs every job and counts the ones that failed; the sync then ends with an error.
        val failedTypes = mutableListOf<String>()
        jobs.forEachIndexed { i, job ->
            onStep(HistoryStep(kindOf(job), i + 1, jobs.size))
            val ok = catching {
                when (job) {
                    is ZeppJob.Gdsp ->
                        if (job.spec.followedBy == HistoryDataType.SPORT_DETAIL) syncWorkouts(job.spec) else syncType(job.spec)
                    is ZeppJob.Readiness -> channelJobs.readiness(job.op)
                    ZeppJob.Pai -> channelJobs.pai()
                }
            }.getOrElse { e ->
                // A timeout is a CancellationException too, but catching gives back only a cancelled sync's (audit C2).
                // The link is gone: every later type would fail the same way, and the sync must not end as Done.
                if (!link.connected.value) throw e
                log("history ${jobLabel(job)}: $e")
                false
            }
            // Zepp ignores the breath events' result (`stk`).
            val ignored = job is ZeppJob.Gdsp && job.spec.type == HistoryDataType.SLEEP_RESPIRATORY_RATE_EVENT
            if (!ok && !ignored) failedTypes += jobLabel(job)
        }
        when {
            fastRecharge -> HistoryResult.FastCharging
            failedTypes.isNotEmpty() -> {
                log("history: ${failedTypes.size} types failed: ${failedTypes.joinToString()}")
                HistoryResult.Partial(failedTypes)
            }
            else -> HistoryResult.Complete
        }
    }

    /** Runs [block] with what the strap sends going to [control] and [data], there before the first request. */
    private suspend fun <T> listening(why: String, block: suspend CoroutineScope.() -> T): T = coroutineScope {
        val listeners = launch(start = CoroutineStart.UNDISPATCHED) {
            launch(start = CoroutineStart.UNDISPATCHED) { link.valuesOf(HelioBluetooth.HISTORY_DATA).collect { data.send(it) } }
            launch(start = CoroutineStart.UNDISPATCHED) {
                if (useChannel) {
                    session.messagesFor(Endpoints.HISTORY).collect { log("${why}gdsp < ${it.toHex()}"); control.send(FetchCodec.parse(it)) }
                } else {
                    link.valuesOf(HelioBluetooth.HISTORY_CONTROL).collect { control.send(FetchCodec.parse(it)) }
                }
            }
        }
        try {
            block()
        } finally {
            listeners.cancel()
        }
    }

    private suspend fun listen() {
        link.listen(HelioBluetooth.HISTORY_DATA)
        if (!useChannel) link.listen(HelioBluetooth.HISTORY_CONTROL)
    }

    /**
     * The GDSP version reply, asked once per connection as Zepp does (`vwi.b`): kept only when it succeeded, so a
     * failed query is asked again at the next sync.
     */
    private suspend fun version(): GdspMessage.VersionReply? =
        facts.gdsp ?: client.queryVersion()?.takeIf { it.isSuccess }?.also { facts.gdsp = it }

    /** The strap answered a START with fast-recharge mode: Zepp then starts no job until it ends (cached state). */
    private var fastRecharge = false

    /**
     * Debug aid: fetches every type the strap offers since [fromEpoch] and hands each chunk's payload to [onChunk] with
     * its type and header time, without storing records or moving cursors. [onType] names each type first.
     */
    suspend fun dump(
        fromEpoch: Long, only: Set<Int>?, onType: (Int) -> Unit, onChunk: (Int, Long, ByteArray) -> Unit,
    ) = listening("dump ") {
        listen()
        val version = version()
        val codes = only?.sorted() ?: version?.supportedTypes()?.sorted().orEmpty()
        log("dump: types $codes (strap offers ${version?.supportedTypes()?.sorted()})")
        for (code in codes) {
            onType(code)
            catching { dumpType(code, fromEpoch, onChunk) }.onFailure { log("dump $code: $it") }
        }
        log("dump: done")
    }

    // Each return ends the type for a reason of its own.
    @Suppress("ReturnCount")
    private suspend fun dumpType(code: Int, fromEpoch: Long, onChunk: (Int, Long, ByteArray) -> Unit) {
        var cursor = fromEpoch
        repeat(DUMP_CHUNKS) {
            val chunk = when (val f = client.fetch(code, cursor, zone)) {
                is GdspFetch.Chunk -> f
                is GdspFetch.Failed -> return log("dump $code: ${f.reason}")
                GdspFetch.Empty -> return log("dump $code: empty")
            }
            val header = chunk.headerTime
            val payload = chunk.payload
            onChunk(code, header, payload)
            log("dump $code: ${payload.size} bytes, size field ${chunk.sizeField}, from ${Instant.fromEpochSeconds(header)}")
            val spec = HistoryTypeSpecs.forCode(code)
            val parsed = spec?.parser?.parse(payload, ParseContext(header, activityRecordSize = recordSize(code, payload, chunk.sizeField)))
            val next = (parsed as? ParseResult.Success)?.nextCursor
            if (next == null || next <= cursor || spec.loops == false) return
            cursor = next
        }
    }

    private suspend fun send(bytes: ByteArray) {
        if (useChannel) session.send(Endpoints.HISTORY, bytes)
        else link.write(HelioBluetooth.HISTORY_CONTROL, bytes, withReply = true)
    }

    /**
     * Once, the cursors stored by builds before Zepp's rules move to them: second HR v2 (87) now reads and writes
     * 76's cursor, and workout detail (6) is written with the summary's (5).
     */
    private suspend fun migrateCursorsOnce() {
        if (keeper.place(CURSORS_ZEPP_KEY) != null) return
        listOfNotNull(keeper.place(keyOf(HistoryDataType.SEC_HR)), keeper.place(keyOf(HistoryDataType.SEC_HR_V2))).maxOrNull()
            ?.let { keeper.setPlace(keyOf(HistoryDataType.SEC_HR), it) }
        keeper.place(keyOf(HistoryDataType.SPORT_SUMMARY))?.let { keeper.setPlace(keyOf(HistoryDataType.SPORT_DETAIL), it) }
        keeper.setPlace(CURSORS_ZEPP_KEY, clock())
        log("history: cursors moved to Zepp's rules")
    }

    /** A type's stored cursor as Zepp reads it: corrected, or its default when there is none ([ZeppCursors]). */
    private suspend fun read(type: HistoryDataType, now: Long): Long = ZeppCursors.read(keeper, keyOf(type), now, zone)

    private suspend fun startOf(type: HistoryDataType, now: Long): Long = when {
        // Statistics ask from now. A sleep plan with none stored falls back to the bind time, as Zepp's job does
        // with no cursor: the first minute stored stands in for it.
        type == HistoryDataType.DEVICE_STATISTIC -> now
        type == HistoryDataType.SLEEP_PLAN && keeper.place(keyOf(type)) == null -> keeper.firstMinuteAfter(MIN_VALID_EPOCH) ?: now
        else -> {
            val stored = HashMap<HistoryDataType, Long>()
            for (t in ZEPP_READS[type] ?: listOf(type)) stored[t] = read(t, now)
            ZeppCursors.start(type, now, zone) { stored.getValue(it) }
        }
    }

    private suspend fun save(type: HistoryDataType, value: Long, now: Long) =
        keeper.setPlace(keyOf(ZeppCursors.keyType(type)), ZeppCursors.onWrite(value, now))

    /**
     * One type, as Zepp's `l59` loop: chunks from the type's start ([ZeppCursors.start]) while the next cursor moves
     * on, then the records stored together and the cursor written once ([ZeppCursors.saved]). False when it failed
     * with nothing fetched, which fails the sync.
     */
    // Each break ends the type for a reason of its own.
    @Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements")
    private suspend fun syncType(spec: HistoryTypeSpec): Boolean {
        val now = clock()
        val start = startOf(spec.type, now)
        var cursor = start
        // Zepp's `l59.f`: up to 3 failed exchanges per type in a sync (1 for 79 and 96), each repeating the same cursor,
        // and no cap on chunks while the cursor moves on. The ACK has gone out before anything here is parsed.
        var retries = if (spec.code in SINGLE_TRY) 1 else RETRIES
        var previous: PreviousChunk? = null
        val got = mutableListOf<HistoryRecord>()
        var next: Long? = null
        var ok = true
        loop@ while (true) {
            if (!link.connected.value) throw LinkLostException()
            if (fastRecharge) { ok = false; break }
            val chunk = when (val f = client.fetch(spec.code, cursor, zone, previous)) {
                is GdspFetch.Chunk -> f
                GdspFetch.Empty -> break@loop
                is GdspFetch.Failed -> {
                    log("history ${spec.type}: ${f.reason}")
                    if (f.fastRecharge) fastRecharge = true
                    // Not a failure here, though Zepp's is: the check only follows a chunk already read, and says the
                    // strap has nothing newer. One sleep record dated ahead (seen on 3.27.0.1, issue 113) sets the
                    // cursor past every other, and failed every sync until its date came. The ACK stays Zepp's.
                    if (f.cyclic) break@loop
                    // Zepp's type result is the last exchange's status (`l59.f`, `ixi.a`): chunks that came first are
                    // still stored, but the type failed, and so does the sync.
                    if (--retries <= 0 || fastRecharge) { ok = false; break@loop }
                    continue@loop
                }
            }
            val headerTime = chunk.headerTime
            val payload = chunk.payload
            // The size field counts records, not bytes (activity: size 4 = four 8-byte minutes).
            // A chunk it can't read ends the type as before, and the type fails, so a stop here shows instead of
            // the sync saying Done while this type gets no further. What goes to the strap is the same.
            val unit = chunk.unit ?: run {
                log("history ${spec.type}: got ${payload.size} bytes for size ${chunk.sizeField}, not read")
                ok = false
                break@loop
            }
            // Never the bytes themselves: they are health readings, and people share the log.
            log("history ${spec.type}: ${payload.size} bytes (${chunk.sizeField}×$unit) from ${Instant.fromEpochSeconds(headerTime)}")
            val context = ParseContext(headerTime, activityRecordSize = recordSize(spec.code, payload, chunk.sizeField))
            val result = checkNotNull(spec.parser) { "${spec.type} has no parser" }.parse(payload, context)
            // Zepp parses after the ACK and tells the strap nothing of a parse failure.
            if (result is ParseResult.Failure) {
                log("history ${spec.type}: parse failed: ${result.reason}")
                ok = false
                break@loop
            }
            val records = (result as ParseResult.Success).records
            log("history ${spec.type}: ${records.size} records")
            got += records
            val following = ZeppCursors.next(spec.type, headerTime, records, result.nextCursor)
            if (following != null) next = following
            if (!HistoryTypeSpecs.shouldContinue(spec, cursor, following)) break@loop
            previous = PreviousChunk(cursor, headerTime)
            cursor = following ?: break@loop
        }
        if (got.isNotEmpty()) dataOut(spec.type, got, next, start)
        if (spec.type == HistoryDataType.DEVICE_STATISTIC && ok) save(spec.type, now, now)
        return ok
    }

    /**
     * What Zepp's handler does with a type's records once the job ends: stores them, then writes the cursor (recovery
     * HR writes it first). Records with impossible times are not stored, as before.
     */
    private suspend fun dataOut(type: HistoryDataType, received: List<HistoryRecord>, next: Long?, start: Long) {
        val now = clock()
        val records = if (type == HistoryDataType.ACTIVITY) ZeppCursors.activityKept(received, now) else received
        val saved = ZeppCursors.saved(type, records, next)
        if (saved != null && type == HistoryDataType.RECOVERY_HEART_RATE) save(type, saved, now)
        val kept = storable(type, records, now)
        val dropped = records.count { !(it is ActivitySample && it.isBlank) } - kept.size
        log("history $type: storing ${kept.size} records" + if (dropped > 0) " ($dropped with impossible times dropped)" else "")
        // The minute the second HR started in was stored partly by the last sync: it stays as it was.
        val partMinute = if (type == HistoryDataType.SEC_HR || type == HistoryDataType.SEC_HR_V2) start / 60 * 60 else null
        val plain = records(kept)
        if (plain.isNotEmpty()) keeper.store(plain, partMinute)
        if (saved == null || type == HistoryDataType.RECOVERY_HEART_RATE) return
        // Zepp writes the sleep result's cursor only when it moved (`upg0`).
        if (type == HistoryDataType.SLEEP_RESULT && keeper.place(keyOf(type)) == saved) return
        save(type, saved, now)
    }

    /** Device statistics (44) run at most once a day. */
    private suspend fun statisticsDue(): Boolean {
        val last = keeper.place(keyOf(HistoryDataType.DEVICE_STATISTIC)) ?: return true
        return ZeppCursors.dayStart(last, zone) < ZeppCursors.dayStart(clock(), zone)
    }

    /**
     * Workouts as Zepp's `pxk`: the summary, then its detail from the same cursor (04 §3.16), the next pair from the
     * summary's header + 1 s. The pairs are stored when the loop ends, then the cursor goes to the last workout + 1 s
     * (at most now) for both 5 and 6. A failed detail fails the job and stores nothing, so the cursor stays, as Zepp's
     * receiver drops what a failed job fetched. A summary that can't be read is left out and the loop goes on, as
     * Zepp's, which only parses once it ends: the type fails so it shows, and the cursor passes it once a later one
     * is stored.
     */
    // Each return or break ends the loop for a reason of its own.
    @Suppress("ReturnCount", "LoopWithTooManyJumpStatements")
    private suspend fun syncWorkouts(spec: HistoryTypeSpec): Boolean {
        var cursor = startOf(spec.type, clock())
        val pairs = mutableListOf<WorkoutFetch.Workout>()
        var unreadable = 0
        while (true) {
            if (fastRecharge) return false
            when (val w = client.fetchWorkout(cursor, zone)) {
                WorkoutFetch.None -> break
                is WorkoutFetch.Failed -> {
                    log("history workout: ${w.reason}")
                    if (w.fastRecharge) fastRecharge = true
                    return false
                }
                // Left out, and the ones after it still come: the type fails, so it shows, but nothing is held up.
                is WorkoutFetch.Unreadable -> {
                    log("history workout from ${Instant.fromEpochSeconds(w.nextCursor - 1)}: ${w.reason}, left out")
                    unreadable++
                    if (w.nextCursor <= cursor) break
                    cursor = w.nextCursor
                }
                is WorkoutFetch.Workout -> {
                    if (w.retryDetail) { log("history workout: detail failed, nothing stored"); return false }
                    pairs += w
                    if (w.nextCursor <= cursor) break
                    cursor = w.nextCursor
                }
            }
        }
        if (pairs.isEmpty()) return unreadable == 0
        for (w in pairs) keeper.store(listOfNotNull(w.summary, w.detail))
        val now = clock()
        val last = pairs.maxOf { it.summary.trackId } + 1
        val saved = if (last > now) now else last
        save(HistoryDataType.SPORT_SUMMARY, saved, now)
        save(HistoryDataType.SPORT_DETAIL, saved, now)
        return unreadable == 0
    }

    /** Activity record size: the START size field counts records; then the 0x0028 feature blob, then a guess. */
    private fun recordSize(code: Int, payload: ByteArray, sizeField: Long): Int =
        if (code != HistoryDataType.ACTIVITY.code) SMALL_RECORD else ActivityLayout.recordSize(payload, sizeField, session.features)

    /** A job as the log names it: the GDSP type, or the channel endpoint and opcode. */
    private fun jobLabel(job: ZeppJob) = when (job) {
        is ZeppJob.Gdsp -> job.spec.type.name
        is ZeppJob.Readiness -> label(Endpoints.READINESS, job.op)
        ZeppJob.Pai -> label(Endpoints.PAI, PaiCodec.QUERY)
    }

    private fun label(endpoint: Int, op: Int) = "${endpoint.hex(ENDPOINT_DIGITS)} ${op.hex(2)}"

    private fun kindOf(job: ZeppJob) = when (job) {
        is ZeppJob.Gdsp -> kindOf(job.spec.type)
        is ZeppJob.Readiness -> HistoryKind.OTHER
        ZeppJob.Pai -> kindOf(HistoryDataType.PAI)
    }

    internal companion object {
        /** Set once the stored cursors were moved to Zepp's rules ([migrateCursorsOnce]). */
        const val CURSORS_ZEPP_KEY = "cursors_zepp_10105"

        fun keyOf(type: HistoryDataType) = "gdsp_${type.code}"

        /** The stored cursors a type's start is made from ([ZeppCursors.start]). */
        private val ZEPP_READS: Map<HistoryDataType, List<HistoryDataType>> = mapOf(
            HistoryDataType.DAILY_MAX_EXERCISE_HR to listOf(HistoryDataType.ACTIVITY),
            HistoryDataType.SEC_HR to listOf(HistoryDataType.SEC_HR),
            HistoryDataType.SEC_HR_V2 to listOf(HistoryDataType.SEC_HR),
            HistoryDataType.SLEEP_RESPIRATORY_RATE_EVENT to listOf(HistoryDataType.SLEEP_BREATH_RATE),
            HistoryDataType.SPORT_DETAIL to listOf(HistoryDataType.SPORT_SUMMARY),
        )

        /** 2024-01-01: anything older comes from a strap whose clock was never set. */
        private const val MIN_VALID_EPOCH = 1_704_067_200L
        private const val FUTURE_SLACK = 120L
        /** Zepp's `xr3.d()`: failed exchanges allowed per type in one sync, 1 for types 79 and 96. */
        private const val RETRIES = 3
        private val SINGLE_TRY = setOf(79, 96)
        private const val DUMP_CHUNKS = 5
        private const val SMALL_RECORD = 4
        private const val ENDPOINT_DIGITS = 4

        /**
         * The records worth storing. Unwritten minutes (all 0xFF) hold nothing. Others need a time after any strap
         * clock was set, and all but the minute series one no later than a strap clock a little ahead.
         */
        fun <R : HistoryRecord> storable(type: HistoryDataType, records: List<R>, now: Long): List<R> =
            if (type in MINUTE_SERIES) {
                records.filter { !isBlank(it) && it.timestamp >= MIN_VALID_EPOCH }
            } else {
                records.filter { it.timestamp in MIN_VALID_EPOCH..now + FUTURE_SLACK }
            }

        /** A minute slot the strap hasn't written: all 0xFF (extended activity: its version byte is too). */
        fun isBlank(r: HistoryRecord): Boolean =
            (r is TodayActivityExtended && r.isBlank) || (r is ActivitySample && r.isBlank)

        /** One row a minute, written by the strap a little after the minute ends. */
        private val MINUTE_SERIES = setOf(HistoryDataType.ACTIVITY, HistoryDataType.TODAY_ACTIVITY_EXTENDED)
    }
}

/** What the app calls the data of [type]. */
internal fun kindOf(type: HistoryDataType): HistoryKind = KINDS[type] ?: HistoryKind.OTHER

/** Each kind of data and the strap types it covers. */
private val KINDS: Map<HistoryDataType, HistoryKind> = listOf(
    HistoryKind.ACTIVITY to listOf(HistoryDataType.ACTIVITY, HistoryDataType.TODAY_ACTIVITY_EXTENDED),
    HistoryKind.SLEEP to listOf(HistoryDataType.SLEEP_RESULT, HistoryDataType.SLEEP_PLAN),
    HistoryKind.HRV to listOf(HistoryDataType.HRV_RMSSD, HistoryDataType.HRV_SDNN),
    HistoryKind.RESTING_HEART_RATE to listOf(HistoryDataType.REST_HR, HistoryDataType.RESTING_HEART_RATE),
    HistoryKind.HEART_RATE to listOf(HistoryDataType.HEART_RATE_MANUAL, HistoryDataType.SEC_HR, HistoryDataType.SEC_HR_V2),
    HistoryKind.PEAK_HEART_RATE to listOf(HistoryDataType.DAILY_MAX_EXERCISE_HR),
    HistoryKind.RECOVERY_HEART_RATE to listOf(HistoryDataType.RECOVERY_HEART_RATE),
    HistoryKind.BLOOD_OXYGEN to listOf(HistoryDataType.SPO2_SINGLE, HistoryDataType.SPO2_OSA),
    HistoryKind.SLEEP_BREATHING to listOf(
        HistoryDataType.SPO2_OSA_EVENT, HistoryDataType.SPO2_OSA_EVENT_ALT, HistoryDataType.OSA_RESULT,
        HistoryDataType.SLEEP_RESPIRATORY_RATE_EVENT,
    ),
    HistoryKind.BREATHING_RATE to listOf(HistoryDataType.SLEEP_BREATH_RATE),
    HistoryKind.STRESS to listOf(HistoryDataType.STRESS_SINGLE, HistoryDataType.STRESS_ALL_DAY),
    HistoryKind.HEART_POINTS to listOf(HistoryDataType.PAI),
    HistoryKind.SKIN_TEMPERATURE to listOf(
        HistoryDataType.BODY_TEMPERATURE_ALL_DAY, HistoryDataType.BODY_TEMPERATURE_SINGLE, HistoryDataType.BODY_TEMPERATURE_80S,
        HistoryDataType.TEMPERATURE_LEGACY,
    ),
    HistoryKind.STRAP_STATISTICS to listOf(HistoryDataType.DEVICE_STATISTIC),
    HistoryKind.WORKOUTS to listOf(HistoryDataType.SPORT_SUMMARY, HistoryDataType.SPORT_DETAIL, HistoryDataType.SPORT_EFFECT),
).flatMap { (kind, types) -> types.map { it to kind } }.toMap()
