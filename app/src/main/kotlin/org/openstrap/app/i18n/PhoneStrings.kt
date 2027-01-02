package org.openstrap.app.i18n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.ServiceLoader

/**
 * The words only Android reads, in its notifications, widgets and updater. They stay among the app's own resources. The
 * words of the screens are in :ui and both phones read them ([org.openstrap.ui.words.Strings]).
 * Each call means what the same `Resources` call means, so text and formatting follow the app's
 * language: [format] runs `String.format` in the resources' locale even with no arguments, and [plural] leaves the
 * text unformatted when no arguments are given, as `getQuantityString(id, count)` does. Pass the count again in
 * [args] for a `%d`.
 *
 * Copy takes it as its last parameter, defaulting to [app], the way it already takes the zone and the locale.
 */
interface PhoneStrings {
    fun get(@StringRes id: Int): String

    fun format(@StringRes id: Int, vararg args: Any): String

    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String

    companion object {
        @Volatile private var installed: PhoneStrings? = null

        /**
         * The one the unit tests' classpath offers. Plain JVM tests have no `Resources`, so the test sources register
         * a double that reads `res/values` from disk, and the English asserts run with no setup. The app has none.
         */
        private val offered: PhoneStrings? by lazy {
            ServiceLoader.load(PhoneStrings::class.java, PhoneStrings::class.java.classLoader).firstOrNull()
        }

        /** The app's strings, installed by `AppContainer` as the app starts, before anything reads text. */
        val app: PhoneStrings
            get() = installed ?: offered ?: error("PhoneStrings.app read before AppContainer installed it")

        fun install(strings: PhoneStrings) {
            installed = strings
        }
    }
}

/**
 * [PhoneStrings] from the application context's resources. The context is read on each call rather than its `Resources`
 * kept, so a change of the app's language (Android 13 and up) is followed without a restart.
 */
// Each call hands its arguments on to Resources unchanged, and text is read a few times a screen, not in a loop.
@Suppress("SpreadOperator")
class AndroidStrings(private val context: Context) : PhoneStrings {
    override fun get(id: Int): String = context.resources.getString(id)

    override fun format(id: Int, vararg args: Any): String = context.resources.getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String =
        if (args.isEmpty()) context.resources.getQuantityString(id, count) else context.resources.getQuantityString(id, count, *args)
}
