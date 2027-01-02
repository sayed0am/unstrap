package org.openstrap.ui.words

import kotlinx.coroutines.runBlocking
import kotlin.concurrent.Volatile
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * The words both phones show, for plain Kotlin code: the copy objects, notifiers and widget models, which have no screen
 * being drawn to call `stringResource` from. They are in src/commonMain/composeResources and follow the app's language.
 * Words only Android reads (its notifications and widgets) stay among the Android app's own resources.
 *
 * Copy takes it as its last parameter, defaulting to [app], the way it already takes the zone and the locale.
 */
interface Strings {
    fun get(text: StringResource): String

    /** [text] with its `%1$s` and `%1$d` filled in. A big number, or one with decimals, goes in through [number]. */
    fun format(text: StringResource, vararg args: Any): String

    /** The form of [text] for [count]. Pass the count again in [args] to have it written. */
    fun plural(text: PluralStringResource, count: Int, vararg args: Any): String

    /** [value] with [decimals] digits after the decimal mark, grouped in threes, as the phone's language writes it: "1,234.5". */
    fun number(value: Double, decimals: Int): String

    companion object {
        @Volatile private var installed: Strings? = null

        private val offered: Strings by lazy { testStrings() ?: SharedStrings }

        /** The app's strings. */
        val app: Strings get() = installed ?: offered

        fun install(strings: Strings) {
            installed = strings
        }
    }
}

/** [Strings] as Compose reads them. Reading one waits for the file the first time, then Compose keeps it. */
// Each call hands its arguments on unchanged, and text is read a few times a screen, not in a loop.
@Suppress("SpreadOperator")
object SharedStrings : Strings {
    override fun get(text: StringResource): String = runBlocking { getString(text) }

    override fun format(text: StringResource, vararg args: Any): String = runBlocking { getString(text, *args) }

    override fun plural(text: PluralStringResource, count: Int, vararg args: Any): String = runBlocking {
        if (args.isEmpty()) getPluralString(text, count) else getPluralString(text, count, *args)
    }

    override fun number(value: Double, decimals: Int): String = decimalNumber(value, decimals)
}

/**
 * The strings the unit tests' classpath offers. Plain JVM tests have no Android to read the files with, so Android's tests
 * register a double that reads them from disk, and the English asserts run with no setup. The app has none.
 */
internal expect fun testStrings(): Strings?

/** [Strings.number] in the phone's language, a half rounded up. */
internal expect fun decimalNumber(value: Double, decimals: Int): String
