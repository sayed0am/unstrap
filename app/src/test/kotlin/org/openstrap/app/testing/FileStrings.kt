package org.openstrap.app.testing

import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.openstrap.ui.words.Strings
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * [Strings] for plain JVM tests: the words of :ui read from their XML on disk, as Compose reads them (SharedStringsTest
 * proves it for every one of them). The test classpath offers it through `META-INF/services`, so copy that defaults to
 * `Strings.app` reads English with no setup. The phone's own words have [PhoneFileStrings].
 *
 * It writes decimals in [locale], en-US unless a test asks for another, which keeps the English asserts the same under
 * `-PtestLocale=de-DE`. Plurals follow English rules (one for 1, other for the rest), so a test of another [folder] reads
 * [plurals] itself.
 */
class FileStrings(val locale: Locale = Locale.US, folder: File = ENGLISH) : Strings {
    /** Every string by name. */
    val strings: Map<String, String>

    /** Every plural by name, then by quantity ("one", "other"). */
    val plurals: Map<String, Map<String, String>>

    init {
        val all = folder.listFiles { f -> f.extension == "xml" }.orEmpty().sortedBy(File::getName)
            .flatMap { file -> DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.children() }
        strings = all.filter { it.tagName == "string" }.associate { it.getAttribute("name") to text(it) }
        plurals = all.filter { it.tagName == "plurals" }.associate { e ->
            e.getAttribute("name") to e.children().associate { it.getAttribute("quantity") to text(it) }
        }
        check(strings.size + plurals.size == all.size) { "$folder holds a name twice, or something that is not a string or a plural" }
    }

    override fun get(text: StringResource): String = strings.getValue(text.key)

    override fun format(text: StringResource, vararg args: Any): String = fill(get(text), args)

    override fun plural(text: PluralStringResource, count: Int, vararg args: Any): String {
        val items = plurals.getValue(text.key)
        return fill(items[if (count == 1) "one" else "other"] ?: items.getValue("other"), args)
    }

    override fun number(value: Double, decimals: Int): String = String.format(locale, "%,.${decimals}f", value)

    companion object {
        private val WORDS: File get() = File(SourceTree.module.parentFile, "ui/src/commonMain/composeResources")
        val ENGLISH: File get() = File(WORDS, "values")

        /** The other languages' folders. */
        val TRANSLATIONS: List<File> get() = WORDS.listFiles { f -> f.name.startsWith("values-") }.orEmpty().sortedBy { it.name }

        /** What a text's place for a value looks like. Compose fills in no other. */
        val PLACE = Regex("""%(\d+)\$[ds]""")

        private val ESCAPE = Regex("""\\u([0-9a-fA-F]{4})|\\n|\\t""")

        private fun fill(text: String, args: Array<out Any>): String =
            if (args.isEmpty()) text else PLACE.replace(text) { args[it.groupValues[1].toInt() - 1].toString() }

        private fun text(e: Element): String = ESCAPE.replace(e.textContent) { m ->
            when (m.value) {
                "\\n" -> "\n"
                "\\t" -> "\t"
                else -> m.groupValues[1].toInt(16).toChar().toString()
            }
        }

        private fun Element.children(): List<Element> =
            (0 until childNodes.length).map(childNodes::item).filterIsInstance<Element>()
    }
}

/** Every English text a person reads, of :ui and of the app's own resources, by name, a plural's with its quantity. */
fun englishTexts(): List<Pair<String, String>> {
    val shared = FileStrings()
    val phone = PhoneFileStrings(folders = listOf(PhoneFileStrings.MAIN_VALUES))
    return (shared.strings + phone.strings).toList() + (shared.plurals + phone.plurals).flatMap { (name, items) ->
        items.map { (quantity, text) -> "$name/$quantity" to text }
    }
}
