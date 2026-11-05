package com.klaver.notes.data

import android.content.ContentValues
import android.database.Cursor
import android.os.CancellationSignal
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteProgram
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteStatement
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/**
 * Makes SQLite store every text bound (values written, parameters of a query) as it is.
 *
 * Android binds a text in UTF-16 (`sqlite3_bind_text16`), and SQLite then:
 * - takes a U+FEFF or a U+FFFE at its start for a byte order mark (BUG-7-01): it removes it, and
 *   for U+FFFE reads the rest with its bytes swapped (`sqlite3VdbeMemHandleBom`). The text of a
 *   note starting with it lost its first character, its styles one character off, or came back
 *   scrambled;
 * - reads a lone surrogate (half of a pair, from an unusual paste or an import) together with the
 *   unit after it, as one character (BUG-7-07): the character after it was lost too, and a lone low
 *   surrogate before an emoji broke the emoji and the character after it.
 *
 * So each text is bound as SQLite reads it back unchanged:
 * - a text starting with U+FEFF or U+FFFE gets one U+FEFF more before it: SQLite takes it for the
 *   byte order mark of the device, removes it and reads the rest as it is;
 * - a lone surrogate followed by something becomes U+FFFD, which UTF-8 can store: the text keeps
 *   its length (its styles are not moved) and every other character. A lone surrogate at the end is
 *   kept as SQLite keeps it.
 *
 * Each change is only made when the SQLite of the database does it (checked once, when the database
 * is opened): an SQLite that binds the texts otherwise gets them as they are. Reading is not
 * changed: the data saved before is read as before. The JSON columns are not concerned (they start
 * with '[', and a lone surrogate is escaped in them, see Converters).
 */
class TextBindingOpenHelperFactory(
    private val delegate: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory()
) : SupportSQLiteOpenHelper.Factory {

    override fun create(
        configuration: SupportSQLiteOpenHelper.Configuration
    ): SupportSQLiteOpenHelper = TextBindingOpenHelper(delegate.create(configuration))
}

private class TextBindingOpenHelper(private val delegate: SupportSQLiteOpenHelper) :
    SupportSQLiteOpenHelper by delegate {

    private var opened: TextBindingDatabase? = null

    override val writableDatabase: SupportSQLiteDatabase
        get() = wrap(delegate.writableDatabase)

    override val readableDatabase: SupportSQLiteDatabase
        get() = wrap(delegate.readableDatabase)

    @Synchronized
    private fun wrap(database: SupportSQLiteDatabase): SupportSQLiteDatabase {
        opened?.let { if (it.delegate === database) return it }
        return TextBindingDatabase(database, SqliteTextBinding.of(database)).also { opened = it }
    }
}

/** What the SQLite of a database does to a text bound, see [TextBindingOpenHelperFactory]. */
internal class SqliteTextBinding(
    private val removesByteOrderMark: Boolean,
    private val joinsLoneSurrogate: Boolean,
) {

    /** [text] as it must be bound for SQLite to store it as it is. */
    fun bound(text: String): String {
        var result = text
        if (joinsLoneSurrogate) result = result.withLoneSurrogatesReplaced()
        if (removesByteOrderMark && (result.startsWith(BOM) || result.startsWith(SWAPPED_BOM))) {
            result = BOM + result
        }
        return result
    }

    fun bound(value: Any?): Any? = if (value is String) bound(value) else value

    val changesTexts: Boolean
        get() = removesByteOrderMark || joinsLoneSurrogate

    companion object {
        private const val BOM = '﻿'
        private const val SWAPPED_BOM = '￾'

        /** Asks [database] what its SQLite does to a text bound. */
        fun of(database: SupportSQLiteDatabase) =
            SqliteTextBinding(
                removesByteOrderMark = database.lengthOf("${BOM}x") == 1,
                joinsLoneSurrogate = database.lengthOf("\uD83Dx") == 1,
            )

        private fun SupportSQLiteDatabase.lengthOf(text: String): Int =
            query("SELECT length(?)", arrayOf(text)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else -1
            }

        /** Each lone surrogate followed by something as U+FFFD, the text keeps its length. */
        private fun String.withLoneSurrogatesReplaced(): String {
            if (none { it.isSurrogate() }) return this
            val chars = toCharArray()
            var index = 0
            while (index < chars.size - 1) {
                val char = chars[index]
                if (char.isHighSurrogate() && chars[index + 1].isLowSurrogate()) {
                    index += 2
                    continue
                }
                if (char.isSurrogate()) chars[index] = '�'
                index++
            }
            return String(chars)
        }
    }
}

private class TextBindingDatabase(
    val delegate: SupportSQLiteDatabase,
    private val binding: SqliteTextBinding,
) : SupportSQLiteDatabase by delegate {

    private fun Array<out Any?>.bound(): Array<out Any?> =
        if (binding.changesTexts) Array(size) { binding.bound(this[it]) } else this

    private fun ContentValues.bound(): ContentValues {
        if (!binding.changesTexts) return this
        val values = ContentValues(this)
        for (key in keySet()) {
            val value = get(key)
            if (value is String) values.put(key, binding.bound(value))
        }
        return values
    }

    private fun SupportSQLiteQuery.bound(): SupportSQLiteQuery {
        if (!binding.changesTexts) return this
        val query = this
        return object : SupportSQLiteQuery by query {
            override fun bindTo(statement: SupportSQLiteProgram) {
                query.bindTo(TextBindingProgram(statement, binding))
            }
        }
    }

    override fun compileStatement(sql: String): SupportSQLiteStatement {
        val statement = delegate.compileStatement(sql)
        return if (binding.changesTexts) TextBindingStatement(statement, binding) else statement
    }

    override fun query(query: String, bindArgs: Array<out Any?>): Cursor =
        delegate.query(query, bindArgs.bound())

    override fun query(query: SupportSQLiteQuery): Cursor = delegate.query(query.bound())

    override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
        delegate.query(query.bound(), cancellationSignal)

    override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long =
        delegate.insert(table, conflictAlgorithm, values.bound())

    override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int =
        delegate.delete(table, whereClause, whereArgs?.bound())

    override fun update(
        table: String,
        conflictAlgorithm: Int,
        values: ContentValues,
        whereClause: String?,
        whereArgs: Array<out Any?>?,
    ): Int =
        delegate.update(table, conflictAlgorithm, values.bound(), whereClause, whereArgs?.bound())

    override fun execSQL(sql: String, bindArgs: Array<out Any?>) =
        delegate.execSQL(sql, bindArgs.bound())

    override fun execPerConnectionSQL(sql: String, bindArgs: Array<out Any?>?) =
        delegate.execPerConnectionSQL(sql, bindArgs?.bound())
}

private class TextBindingProgram(
    private val delegate: SupportSQLiteProgram,
    private val binding: SqliteTextBinding,
) : SupportSQLiteProgram by delegate {
    override fun bindString(index: Int, value: String) =
        delegate.bindString(index, binding.bound(value))
}

private class TextBindingStatement(
    private val delegate: SupportSQLiteStatement,
    private val binding: SqliteTextBinding,
) : SupportSQLiteStatement by delegate {
    override fun bindString(index: Int, value: String) =
        delegate.bindString(index, binding.bound(value))
}
