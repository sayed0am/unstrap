package org.openstrap.app.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.openstrap.app.testing.FileStrings
import org.openstrap.app.testing.englishTexts
import org.openstrap.app.testing.KotlinLiterals
import org.openstrap.app.testing.SourceTree
import java.io.File

/**
 * No interpunct, semicolon or em dash in any string the user reads (the text rule that ends every Halo rules
 * file: detail, workout, rewards and settings). Scans the text in
 * res/values and the string literals of the Kotlin source that holds copy, leaving out code, comments, template code,
 * log and exception messages and debug-only branches. Ranges say "to" (user, 2026-11-03): the second test bans the en
 * dash and the em dash in every string of the app and the protocol module, exception messages included, since some
 * reach the screen.
 */
class CopyPunctuationTest {
    private val banned = setOf('·', ';', '—')

    /** Literals that are never shown, by file and exact text, each with why. Prefer fixing the string. */
    private val allowed = mapOf(
        ("ui/zepp/ZeppSignIn.kt" to "; ") to "Joins cookies into the Cookie header sent to Zepp, never shown",
        ("ui/workout/GpxWriter.kt" to "&amp;") to "How a file for other apps spells a sign, never shown",
        ("ui/workout/GpxWriter.kt" to "&lt;") to "How a file for other apps spells a sign, never shown",
        ("ui/workout/GpxWriter.kt" to "&gt;") to "How a file for other apps spells a sign, never shown",
        ("ui/workout/GpxWriter.kt" to "&quot;") to "How a file for other apps spells a sign, never shown",
    )

    private val root: File = SourceTree.root
    private val kotlinRoot = SourceTree.kotlin

    /** Everything under ui/ and widget/, every *Copy*.kt, and the notification text in StrapService. */
    private fun sources(): Map<String, File> {
        val named = setOf("device/StrapService.kt")
        return SourceTree.files.filter { (path, f) ->
            path.startsWith("ui/") || path.startsWith("widget/") || "Copy" in f.name || path in named
        }
    }

    @Test fun `no user-facing string uses an interpunct, semicolon or em dash`() {
        val files = sources()
        assertTrue("found no source under ${kotlinRoot.absolutePath}", files.size > 50)
        val found = mutableListOf<String>()
        val used = mutableSetOf<Pair<String, String>>()
        files.forEach { (path, f) ->
            KotlinLiterals(f.readText()).scan().forEach { lit ->
                if (lit.text.none { it in banned } || lit.hidden) return@forEach
                val key = path to lit.text
                if (key in allowed) used += key else found += "$path:${lit.line}  \"${lit.text}\""
            }
        }
        // The English words, as the app reads them (so an entity's semicolon doesn't count).
        englishTexts().forEach { (name, text) -> if (text.any { it in banned }) found += "values: $name  $text" }
        // The widgets' provider XML (widgets spec 8).
        File(root, "res/xml").listFiles().orEmpty().filter { it.name.startsWith("widget_") && it.extension == "xml" }.sortedBy { it.name }.forEach { f ->
            f.readLines().forEachIndexed { i, line -> if (line.any { it in banned }) found += "res/xml/${f.name}:${i + 1}  ${line.trim()}" }
        }
        // The picker previews' sample copy (widgets spec 6.4).
        File(root, "res/layout").listFiles().orEmpty().filter { it.name.startsWith("widget_preview_") }.sortedBy { it.name }.forEach { f ->
            f.readLines().forEachIndexed { i, line -> if (line.any { it in banned }) found += "res/layout/${f.name}:${i + 1}  ${line.trim()}" }
        }
        if (found.isNotEmpty()) fail("${found.size} user-facing strings use ·, ; or —:\n" + found.joinToString("\n"))
        val stale = allowed.keys - used
        assertTrue("allowlist entries that no longer match: $stale", stale.isEmpty())
    }

    /**
     * Literals with an en or em dash that aren't text, by file (from `app/src/main/kotlin/org/openstrap/app`, or
     * `shared:` and the path from a [sharedRoots] folder) and exact text, each with why.
     * Empty: every range says "to". Keep it for a dash that is data, never for words.
     */
    private val dashAllowed = emptyMap<Pair<String, String>, String>()

    private val dashes = setOf('–', '—')

    /**
     * The Kotlin beside the app module that both phones use: the strap rules, the Helio, and every folder in `straps`, so
     * a strap added later is read too. Each phone's own files with it (Kotlin Multiplatform).
     */
    private val sharedRoots: List<File> = SourceTree.module.parentFile.let { repo ->
        val straps = File(repo, "straps").listFiles { f: File -> f.isDirectory }.orEmpty().sortedBy { it.name }
        (listOf(File(repo, "core"), File(repo, "ui"), File(repo, "protocol")) + straps)
            .flatMap { module -> listOf("commonMain", "androidMain", "jvmMain", "appleMain", "iosMain").map { File(module, "src/$it/kotlin/org/openstrap") } }
    }

    @Test fun `no string in the app or the shared code joins a range with a dash or uses an em dash`() {
        val found = mutableListOf<String>()
        val used = mutableSetOf<Pair<String, String>>()
        fun scan(dir: File, prefix: String): Int {
            val files = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()
            files.forEach { f ->
                val path = prefix + f.relativeTo(dir).invariantSeparatorsPath
                KotlinLiterals(f.readText()).scan().forEach { lit ->
                    if (lit.text.none { it in dashes }) return@forEach
                    val key = path to lit.text
                    if (key in dashAllowed) used += key else found += "$path:${lit.line}  \"${lit.text}\""
                }
            }
            return files.size
        }
        assertTrue("found no source under ${kotlinRoot.absolutePath}", scan(kotlinRoot, "") > 50)
        sharedRoots.groupBy { it.path.substringBefore("/src/") }.forEach { (module, roots) ->
            assertTrue("found no source under $module", roots.sumOf { scan(it, "shared:") } > 0)
        }
        // Every resource the user can read: strings, the widgets' provider XML and the picker previews.
        for (res in listOf(File(root, "res"), checkNotNull(FileStrings.ENGLISH.parentFile))) {
            res.walkTopDown().filter { it.isFile && it.extension == "xml" }.sortedBy { it.path }.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    if (line.any { it in dashes }) found += "${f.relativeTo(checkNotNull(res.parentFile)).invariantSeparatorsPath}:${i + 1}  ${line.trim()}"
                }
            }
        }
        if (found.isNotEmpty()) fail("${found.size} strings use an en or em dash, write a range with \"to\":\n" + found.joinToString("\n"))
        val stale = dashAllowed.keys - used
        assertTrue("allowlist entries that no longer match: $stale", stale.isEmpty())
    }

    @Test fun `the dash scan reads exception and log messages too`() {
        val src = """
            throw IllegalStateException("No reply — rebooting")
            Log.w(TAG, "10–12")
            val a = "22:58 to 06:56"
        """.trimIndent()
        val withDash = KotlinLiterals(src).scan().filter { lit -> lit.text.any { it in dashes } }
        assertTrue(withDash.map { it.line }.toString(), withDash.map { it.line } == listOf(1, 2))
    }

    @Test fun `the scanner skips code, comments, template code, logs, exceptions and debug branches`() {
        val src = """
            // a comment; with — and ·
            /* block; /* nested · */ still — comment */
            /** KDoc; "quoted" */
            val a = 1; val b = 'x'; val q = '"'
            val c = "kept · here"
            val d = "${'$'}{a; b} fine"
            val e = ""${'"'}raw; text""${'"'}
            Log.w(TAG, "log; text")
            throw IllegalStateException("bad; state")
            if (BuildConfig.DEBUG) { show("debug; only") }
            check(x) { "nope; ${'$'}{y ?: "inner — dash"}" }
            val f = "${'$'}{if (on) "on — off" else ""}"
            val g = "—"
        """.trimIndent()
        val shown = KotlinLiterals(src).scan().filter { !it.hidden && it.text.any { c -> c in banned } }
        assertTrue(shown.map { it.text }.toString(), shown.map { it.line } == listOf(5, 7, 12, 13))
    }
}
