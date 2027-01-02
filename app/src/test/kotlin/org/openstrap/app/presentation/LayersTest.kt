package org.openstrap.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openstrap.app.testing.SourceTree
import java.io.File

/**
 * The service, the notifications and the updater read their words and colours from presentation, never from the
 * screens: what is under the screens names none of their packages, and presentation nothing but the words. Data sits
 * below them all: it hands over values and names nothing in presentation or ui, not even in a KDoc link.
 */
class LayersTest {
    private fun offenders(dir: File, banned: List<String>): List<String> {
        val files = dir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no sources in $dir", files.isNotEmpty())
        return files.flatMap { f ->
            f.readLines().filter { line -> banned.any { line.contains(it) } }.map { "${f.name}: ${it.trim()}" }
        }
    }

    private fun app(dir: String) = File(SourceTree.kotlin, dir)

    private val compose = "androidx.compose"

    /** Every package of :ui but its words and [except], as an import names it. */
    private fun screens(vararg except: String): List<String> =
        SourceTree.ui.listFiles { f -> f.isDirectory && f.name != "words" && f.name !in except }.orEmpty()
            .map { "org.openstrap.ui.${it.name}." } + "org.openstrap.app.ui."

    @Test
    fun deviceAndUpdateDontReachIntoTheScreens() {
        val banned = screens("presentation") + compose
        assertEquals(emptyList<String>(), offenders(app("device"), banned))
        assertEquals(emptyList<String>(), offenders(app("update"), banned))
    }

    @Test
    fun dataNamesNothingAboveIt() {
        assertEquals(emptyList<String>(), offenders(app("data"), screens() + compose))
    }

    @Test
    fun presentationStandsOnItsOwn() {
        assertEquals(emptyList<String>(), offenders(File(SourceTree.ui, "presentation"), screens("presentation") + compose + "org.openstrap.app."))
    }

    /**
     * Nothing under the screens, nor a widget, names them or draws with their parts. The widgets share the theme and the
     * drawing, and the app icon's shortcuts a sport's icon too.
     */
    @Test
    fun onlyTheScreensUseTheScreens() {
        for (dir in SourceTree.kotlin.listFiles { f -> f.isDirectory && f.name != "ui" && f.walk().any { it.extension == "kt" } }.orEmpty()) {
            val shared = if (dir.name == "shortcuts") arrayOf("workout") else emptyArray()
            assertEquals(emptyList<String>(), offenders(dir, screens("presentation", "theme", "drawing", *shared) - "org.openstrap.app.ui."))
        }
    }
}
