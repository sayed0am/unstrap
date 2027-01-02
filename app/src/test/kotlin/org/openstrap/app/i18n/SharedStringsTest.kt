package org.openstrap.app.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.testing.FileStrings
import org.openstrap.app.testing.SourceTree
import org.openstrap.app.ui.balanced
import org.openstrap.app.ui.codeOnly
import org.openstrap.ui.words.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The words both phones show (ui/src/commonMain/composeResources). Android's lint doesn't read them, so what it checks
 * in the app's own resources is checked here: every language has every text with the same places for values, every text
 * is used, and every call fills in every place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedStringsTest {
    private val english = FileStrings()

    private fun assertRead(folder: String, oneIsOther: Boolean = false) {
        val words = FileStrings(folder = File(FileStrings.ENGLISH.parentFile, folder))
        val texts = Res.allStringResources
        val plurals = Res.allPluralStringResources
        assertEquals(english.strings.keys, texts.keys)
        assertEquals(english.plurals.keys, plurals.keys)
        for ((name, text) in texts) assertEquals(name, words.strings[name] ?: english.strings[name], SharedStrings.get(text))
        for ((name, text) in plurals) for (count in COUNTS) {
            // "many" is for millions in Spanish, and Chinese has one form.
            val items = words.plurals.getValue(name)
            val want = items[if (count == 1 && !oneIsOther) "one" else "other"] ?: items.getValue("other")
            assertEquals("$name $count", want, SharedStrings.plural(text, count))
        }
    }

    @Test @Config(qualifiers = "en-rUS") fun `every text reads as written in English`() = assertRead("values")

    @Test @Config(qualifiers = "de-rDE") fun `a language there is no folder for reads English`() = assertRead("values")

    @Test @Config(qualifiers = "es-rMX") fun `every text reads as written in Spanish`() = assertRead("values-es")

    @Test @Config(qualifiers = "zh-rCN") fun `every text reads as written in Chinese`() = assertRead("values-b+zh+Hans")

    @Test @Config(qualifiers = "b+zh+Hans+SG") fun `Simplified Chinese outside China is Chinese too`() = assertRead("values-b+zh+Hans")

    @Test @Config(qualifiers = "b+zh+Hant+TW") fun `Traditional Chinese reads English`() = assertRead("values", oneIsOther = true)

    @Test @Config(qualifiers = "en-rUS") fun `values go where the text says`() {
        assertEquals("5′10″", SharedStrings.format(Res.string.core_unit_feet_inches, 5, 10))
        assertEquals("1 year", SharedStrings.plural(Res.plurals.you_profile_age, 1, 1))
        assertEquals("34 years", SharedStrings.plural(Res.plurals.you_profile_age, 34, 34))
        assertEquals(english.format(Res.string.core_unit_feet_inches, 5, 10), SharedStrings.format(Res.string.core_unit_feet_inches, 5, 10))
        assertEquals("2.5", SharedStrings.number(2.45, 1))
    }

    @Test @Config(qualifiers = "es") fun `a decimal follows the phone's language`() = assertEquals("1,20", SharedStrings.number(1.2, 2))

    @Test fun `every language has every text, with the same places for values`() {
        val wrong = mutableListOf<String>()
        fun places(text: String) = FileStrings.PLACE.findAll(text).map { it.value }.toSet()
        assertTrue("no translations found", FileStrings.TRANSLATIONS.size >= 2)
        for (folder in FileStrings.TRANSLATIONS) {
            val words = FileStrings(folder = folder)
            (english.strings.keys - words.strings.keys - NOT_TRANSLATED).forEach { wrong += "${folder.name} lacks $it" }
            (english.plurals.keys - words.plurals.keys).forEach { wrong += "${folder.name} lacks $it" }
            (words.strings.keys + words.plurals.keys - english.strings.keys - english.plurals.keys).forEach { wrong += "only ${folder.name} has $it" }
            for ((name, text) in words.strings) {
                val want = english.strings[name] ?: continue
                if (places(text) != places(want)) wrong += "${folder.name} $name has ${places(text)}, English ${places(want)}"
            }
            for ((name, items) in words.plurals) {
                val want = places(english.plurals[name]?.get("other") ?: continue)
                if ("other" !in items) wrong += "${folder.name} $name has no other"
                if (places(items["other"].orEmpty()) != want && (folder.name to name) !in LEFT_OUT) wrong += "${folder.name} $name has ${places(items["other"].orEmpty())}, English $want"
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun `no text has a place Compose leaves unfilled, or an escape it leaves in`() {
        val odd = Regex("""%%|%(?!\d+\$[ds])[\d.]*\$?[a-zA-Z](?![a-zA-Z])|\\""")
        val found = (listOf(FileStrings.ENGLISH) + FileStrings.TRANSLATIONS).flatMap { folder ->
            val words = FileStrings(folder = folder)
            (words.strings.toList() + words.plurals.flatMap { (name, items) -> items.values.map { name to it } })
                .filter { odd.containsMatchIn(it.second) }.map { "${folder.name} ${it.first}  ${it.second}" }
        }
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    @Test fun `every text is used, and every call fills in every place`() {
        val debug = File(SourceTree.module, "src/debug/kotlin").walkTopDown().filter { it.extension == "kt" }
        val sources = (SourceTree.files.values + debug).associateWith { codeOnly(it.readText()) }
        val used = sources.keys.flatMap { f -> USE.findAll(f.readText()).map { it.groupValues[1] to it.groupValues[2] } }.toSet()
        val unused = (english.strings.keys - KEPT).filter { ("string" to it) !in used } + english.plurals.keys.filter { ("plurals" to it) !in used }
        assertTrue("Nobody reads these:\n" + unused.joinToString("\n"), unused.isEmpty())

        val wrong = mutableListOf<String>()
        for ((file, code) in sources) for (m in CALL.findAll(code)) {
            val open = m.range.first + m.value.indexOf('(')
            val args = arguments(balanced(code, open))
            val (type, name) = m.groupValues[2] to m.groupValues[3]
            if ('*' in args.drop(1).joinToString().trim().take(1)) continue
            val text = if (type == "string") english.strings.getValue(name) else english.plurals.getValue(name).getValue("other")
            val want = FileStrings.PLACE.findAll(text).map { it.groupValues[1].toInt() }.maxOrNull() ?: 0
            val given = args.size - if (type == "string") 1 else 2
            if (given != want) wrong += "${file.name}:${code.take(open).count { it == '\n' } + 1}  $name takes $want, given $given"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A call's arguments: split at the commas outside any bracket, a trailing comma left out. */
    private fun arguments(inside: String): List<String> {
        val out = mutableListOf(StringBuilder())
        var depth = 0
        for (c in inside) {
            if (c in "([{") depth++
            if (c in ")]}") depth--
            if (c == ',' && depth == 0) out += StringBuilder() else out.last().append(c)
        }
        return out.map { it.toString().trim() }.filter { it.isNotEmpty() }
    }

    private companion object {
        val COUNTS = listOf(0, 1, 2, 5, 21, 1_000)
        val USE = Regex("""\bRes\.(string|plurals)\.(\w+)""")
        val CALL = Regex("""\b(stringResource|pluralStringResource|get|format|plural)\(\s*Res\.(string|plurals)\.(\w+)(?=\s*[,)])""")

        /** A translation that says less than the English on purpose: "4 workouts, goal met" without the goal. */
        val LEFT_OUT = setOf(
            "values-b+zh+Hans" to "core_rewards_recap_met",
            "values-b+zh+Hans" to "core_rewards_recap_met_in_a_row",
        )

        private fun marked(mark: String): Set<String> = FileStrings.ENGLISH.listFiles().orEmpty().flatMap { f ->
            Regex("""name="(\w+)"[^>]*$mark""").findAll(f.readText()).map { it.groupValues[1] }.toList()
        }.toSet()

        /** The same in every language. */
        val NOT_TRANSLATED = marked("translatable=\"false\"")

        /** Kept for a screen that isn't built yet. */
        val KEPT = marked("tools:ignore=\"UnusedResources\"")
    }
}
