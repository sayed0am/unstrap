package org.openstrap.core.backup

import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import okio.Buffer

/** A backup made on either phone opens on the other: each platform runs these with its own zip code. */
class ZipTest {
    private suspend fun zip(vararg files: Pair<String, ByteArray>): ByteArray = Buffer().also { out ->
        zipWriter(out).use { zip -> for ((name, bytes) in files) zip.file(name) { it.write(bytes) } }
    }.readByteArray()

    private fun read(zip: ByteArray): List<Pair<String, ByteArray>> = zipReader(Buffer().write(zip)).use { reader ->
        buildList { while (true) add((reader.next() ?: break) to reader.contents.readByteArray()) }
    }

    private fun text(zip: String) = read(Base64.decode(zip)).map { it.first to it.second.decodeToString() }

    @Test fun filesComeBackInOrderWhateverTheirSize() = runTest {
        val random = Random(7)
        val files = listOf(0, 1, 100, 8191, 8192, 8193, 300_000).flatMap { size ->
            listOf("$size packed" to ByteArray(size) { (it % 50).toByte() }, "$size random é" to random.nextBytes(size))
        }
        val back = read(zip(*files.toTypedArray()))
        assertEquals(files.map { it.first }, back.map { it.first })
        for ((was, now) in files.zip(back)) assertContentEquals(was.second, now.second, was.first)
    }

    @Test fun aFileLeftUnreadOrHalfReadIsPassedOver() = runTest {
        val big = Random(1).nextBytes(100_000)
        val zip = zip("a" to big, "b" to big, "c" to "last".encodeToByteArray())
        zipReader(Buffer().write(zip)).use {
            assertEquals("a", it.next())
            assertEquals("b", it.next())
            it.contents.readByteArray(10)
            assertEquals("c", it.next())
            assertEquals("last", it.contents.readUtf8())
            assertNull(it.next())
        }
    }

    @Test fun whatIsNotAZipHasNoFiles() {
        for (bytes in listOf("", "PK", "not a zip, but long enough to have a header")) assertEquals(0, read(bytes.encodeToByteArray()).size)
    }

    @Test fun aCutOrChangedZipThrows() = runTest {
        val zip = zip("a" to Random(1).nextBytes(50_000), "b" to ByteArray(50_000))
        for (size in listOf(35, 1000, 49_000)) assertFails("cut at $size") { read(zip.copyOf(size)) }
        for (at in listOf(100, 30_000)) assertFails("changed at $at") { read(zip.copyOf().also { it[at] = (it[at] + 1).toByte() }) }
    }

    @Test fun zipsMadeElsewhereOpen() {
        val files = listOf("one.csv" to "a,b\n1,2\n", "empty.csv" to "")
        assertEquals(files, text(JAVA))
        assertEquals(files, text(APPLE))
        assertEquals(listOf("folder/one.csv" to "a,b\n1,2\n", "empty.csv" to ""), text(STORED))
    }

    private companion object {
        /** From Java's ZipOutputStream, as Android writes a backup. */
        const val JAVA = "UEsDBBQACAgIAGJXIl4AAAAAAAAAAAAAAAAHAAAAb25lLmNzdkvUSeIy1DHiAgBQSwcIeweXCgoAAAAIAAAAUEsDBBQACAgIAGJXIl4AAAAA" +
            "AAAAAAAAAAAJAAAAZW1wdHkuY3N2AwBQSwcIAAAAAAIAAAAAAAAAUEsBAhQAFAAICAgAYlciXnsHlwoKAAAACAAAAAcAAAAAAAAAAAAAAAAAAAAAAG9uZS5jc3ZQSwEC" +
            "FAAUAAgICABiVyJeAAAAAAIAAAAAAAAACQAAAAAAAAAAAAAAAAA/AAAAZW1wdHkuY3N2UEsFBgAAAAACAAIAbAAAAHgAAAAAAA=="

        /** From [zipWriter] on an iPhone. */
        const val APPLE = "UEsDBBQACAgIABVYIl4AAAAAAAAAAAAAAAAHAAAAb25lLmNzdkvUSeIy1DHiAgBQSwcIeweXCgoAAAAIAAAAUEsDBBQACAgIABVYIl4AAAAAAAAA" +
            "AAAAAAAJAAAAZW1wdHkuY3N2AwBQSwcIAAAAAAIAAAAAAAAAUEsBAhQAFAAICAgAFVgiXnsHlwoKAAAACAAAAAcAAAAAAAAAAAAAAAAAAAAAAG9uZS5jc3ZQSwECFAAUAAgI" +
            "CAAVWCJeAAAAAAIAAAAAAAAACQAAAAAAAAAAAAAAAAA/AAAAZW1wdHkuY3N2UEsFBgAAAAACAAIAbAAAAHgAAAAAAA=="

        /** From Python, in a folder and not packed, as a zip made again by hand may be. */
        const val STORED = "UEsDBBQAAAAAAIIYIl57B5cKCAAAAAgAAAAOAAAAZm9sZGVyL29uZS5jc3ZhLGIKMSwyClBLAwQUAAAAAACCGCJeAAAAAAAAAAAAAAAACQAA" +
            "AGVtcHR5LmNzdlBLAQIUAxQAAAAAAIIYIl57B5cKCAAAAAgAAAAOAAAAAAAAAAAAAACAAQAAAABmb2xkZXIvb25lLmNzdlBLAQIUAxQAAAAAAIIYIl4AAAAAAAAAAAAA" +
            "AAAJAAAAAAAAAAAAAACAATQAAABlbXB0eS5jc3ZQSwUGAAAAAAIAAgBzAAAAWwAAAAAA"
    }
}
