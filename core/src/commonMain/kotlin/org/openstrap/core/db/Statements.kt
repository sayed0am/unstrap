package org.openstrap.core.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

// What the migrations need from a connection, which only prepares statements.

/** Runs [sql] with [args], each a Long or a String. */
internal fun SQLiteConnection.run(sql: String, vararg args: Any) {
    prepare(sql).use { it.bind(args).step() }
}

/** The rows [sql] gives with [args], each made by [read]. */
internal fun <T> SQLiteConnection.rows(sql: String, vararg args: Any, read: (SQLiteStatement) -> T): List<T> =
    prepare(sql).use { s ->
        s.bind(args)
        buildList { while (s.step()) add(read(s)) }
    }

private fun SQLiteStatement.bind(args: Array<out Any>): SQLiteStatement = apply {
    args.forEachIndexed { i, arg ->
        when (arg) {
            is Long -> bindLong(i + 1, arg)
            is String -> bindText(i + 1, arg)
            else -> error("can't bind ${arg::class}")
        }
    }
}
