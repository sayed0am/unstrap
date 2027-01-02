package org.openstrap.app.testing

import org.junit.Assert.fail
import java.io.File

/**
 * Where the app module's sources are, for tests that read them. The `openstrap.srcRoot` system property names
 * `app/src/main` when Gradle sets it. Without it, the working directory decides: the module when Gradle runs the
 * tests, the repo root in some IDE runs.
 */
object SourceTree {
    val root: File by lazy {
        System.getProperty("openstrap.srcRoot")?.let(::File)?.absoluteFile
            ?: listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }.absoluteFile
    }

    /** The app's Kotlin package. */
    val kotlin: File get() = File(root, "kotlin/org/openstrap/app")

    /** The :core module's Kotlin package, with the database's rows and queries. */
    val core: File get() = File(module.parentFile, "core/src/commonMain/kotlin/org/openstrap/core")

    /** The :ui module's Kotlin package: the theme, the shared parts and the view models. */
    val ui: File get() = File(module.parentFile, "ui/src/commonMain/kotlin/org/openstrap/ui")

    /**
     * Every Kotlin file of the app and of :ui, by its path from the app's package (`device/StrapManager.kt`). What moved to
     * :ui keeps its path, under `ui/`, so a rule for the screens reads both places alike.
     */
    val files: Map<String, File> by lazy {
        fun all(dir: File, prefix: String) = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { prefix + it.relativeTo(dir).invariantSeparatorsPath to it }.toList()
        val found = (all(kotlin, "") + all(ui, "ui/")).sortedBy { it.first }
        val twice = found.groupBy { it.first }.filterValues { it.size > 1 }.keys
        check(twice.isEmpty()) { "In the app and in :ui: $twice" }
        found.toMap()
    }

    /** Every Kotlin file of the screens, by its path from ui/. */
    val screens: Map<String, File> get() = files.filterKeys { it.startsWith("ui/") }.mapKeys { it.key.removePrefix("ui/") }

    /** The app module, the folder that holds `src` and `schemas`. */
    val module: File get() = checkNotNull(root.parentFile?.parentFile)

    /** Room's exported schemas, one `<version>.json` each. */
    val schemas: File get() = File(module.parentFile, "core/schemas/org.openstrap.core.db.OpenStrapDatabase")
}

/**
 * The punctuation copy never uses (spec 7.1 rule 6): interpunct, semicolon, em dash and en dash. A range says "to"
 * (user, 2026-11-03), so an en dash between two digits is banned too.
 */
private val BANNED = setOf('·', ';', '—', '–')

/** Fails with every line of [text] that uses banned punctuation. */
fun assertCleanCopy(text: String) {
    val bad = text.lines().filter { line -> line.any { it in BANNED } }
    if (bad.isNotEmpty()) fail("copy uses ·, ;, — or –:\n" + bad.joinToString("\n"))
}

/** [assertCleanCopy] for each of [texts]. */
fun assertCleanCopy(texts: Iterable<String>) = assertCleanCopy(texts.joinToString("\n"))
