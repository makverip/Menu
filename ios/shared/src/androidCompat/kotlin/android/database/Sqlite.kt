package android.database.sqlite

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement as NativeStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_CREATE
import androidx.sqlite.driver.bundled.SQLITE_OPEN_FULLMUTEX
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import java.io.AppFolders
import java.io.File
import platform.Foundation.NSRecursiveLock

open class SQLiteException(message: String?, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * One connection behind one lock. A transaction keeps the lock from [beginTransaction] to [endTransaction]
 * (called on the same thread, as Android requires), so other threads wait for it to finish.
 */
class SQLiteDatabase private constructor(private val connection: SQLiteConnection, val isReadOnly: Boolean) : AutoCloseable {
  private val lock = NSRecursiveLock()
  var isOpen = true
    private set
  private var depth = 0
  private var allSuccessful = true
  private var markedSuccessful = false

  internal inline fun <R> locked(block: () -> R): R {
    lock.lock()
    try { return block() } finally { lock.unlock() }
  }

  private inline fun <R> run(sql: String, args: List<Any?>, block: (NativeStatement) -> R): R = locked {
    try {
      val statement = connection.prepare(sql)
      try {
        statement.bindAll(args)
        block(statement)
      } finally {
        statement.close()
      }
    } catch (e: androidx.sqlite.SQLiteException) {
      throw SQLiteException("${e.message} (while running: ${sql.take(200)})", e)
    }
  }

  fun execSQL(sql: String) = execSQL(sql, emptyArray())
  fun execSQL(sql: String, args: Array<out Any?>) {
    run(sql, args.asList()) { while (it.step()) {} }
  }

  /** The rows are read at once, so a cursor never holds the database. */
  fun rawQuery(sql: String, args: Array<out String?>?): Cursor = run(sql, args?.asList().orEmpty()) { s ->
    val columns = List(s.getColumnCount()) { s.getColumnName(it) }
    val rows = ArrayList<Array<Any?>>()
    while (s.step()) {
      rows += Array(columns.size) { i ->
        when (s.getColumnType(i)) {
          androidx.sqlite.SQLITE_DATA_NULL -> null
          androidx.sqlite.SQLITE_DATA_INTEGER -> s.getLong(i)
          androidx.sqlite.SQLITE_DATA_FLOAT -> s.getDouble(i)
          androidx.sqlite.SQLITE_DATA_BLOB -> s.getBlob(i)
          else -> s.getText(i)
        }
      }
    }
    Cursor(columns, rows)
  }

  private fun scalar(sql: String): Long = run(sql, emptyList()) { if (it.step()) it.getLong(0) else 0L }

  /** The new row's id, or -1 when the row was refused (then it is only logged). */
  fun insert(table: String, nullColumnHack: String?, values: ContentValues): Long = try {
    insertWithOnConflict(table, nullColumnHack, values, CONFLICT_NONE)
  } catch (e: SQLiteException) {
    android.util.Log.e("SQLiteDatabase", "Error inserting into $table", e)
    -1L
  }

  fun insertWithOnConflict(table: String, nullColumnHack: String?, values: ContentValues, conflict: Int): Long = locked {
    val columns = values.values.keys
    run(
      "INSERT${CONFLICT_WORDS[conflict]} INTO $table (${columns.joinToString(",")}) VALUES (${columns.joinToString(",") { "?" }})",
      values.values.values.toList()
    ) { while (it.step()) {} }
    if (scalar("SELECT changes()") == 0L) -1L else scalar("SELECT last_insert_rowid()")
  }

  fun update(table: String, values: ContentValues, where: String?, args: Array<out String?>?): Int = locked {
    val set = values.values.keys.joinToString(",") { "$it=?" }
    run("UPDATE $table SET $set" + (where?.let { " WHERE $it" } ?: ""), values.values.values + args.orEmpty()) { while (it.step()) {} }
    scalar("SELECT changes()").toInt()
  }

  fun delete(table: String, where: String?, args: Array<out String?>?): Int = locked {
    run("DELETE FROM $table" + (where?.let { " WHERE $it" } ?: ""), args?.asList().orEmpty()) { while (it.step()) {} }
    scalar("SELECT changes()").toInt()
  }

  fun compileStatement(sql: String): SQLiteStatement = locked { SQLiteStatement(this, connection.prepare(sql)) }

  fun beginTransaction() {
    lock.lock()
    if (depth == 0) {
      try {
        execSQL("BEGIN EXCLUSIVE")
      } catch (e: Throwable) {
        lock.unlock()
        throw e
      }
      allSuccessful = true
    }
    depth++
    markedSuccessful = false
  }

  fun setTransactionSuccessful() {
    markedSuccessful = true
  }

  fun endTransaction() {
    try {
      if (!markedSuccessful) allSuccessful = false
      // What an outer transaction said about itself is still to come.
      markedSuccessful = false
      if (--depth == 0) execSQL(if (allSuccessful) "COMMIT" else "ROLLBACK")
    } finally {
      lock.unlock()
    }
  }

  var version: Int
    get() = scalar("PRAGMA user_version").toInt()
    internal set(value) = execSQL("PRAGMA user_version = $value")

  fun setForeignKeyConstraintsEnabled(enabled: Boolean) = execSQL("PRAGMA foreign_keys = ${if (enabled) "ON" else "OFF"}")
  fun enableWriteAheadLogging(): Boolean = true.also { execSQL("PRAGMA journal_mode = WAL") }

  override fun close() = locked {
    if (isOpen) connection.close()
    isOpen = false
  }

  companion object {
    const val CONFLICT_NONE = 0
    const val CONFLICT_ROLLBACK = 1
    const val CONFLICT_ABORT = 2
    const val CONFLICT_FAIL = 3
    const val CONFLICT_IGNORE = 4
    const val CONFLICT_REPLACE = 5
    private val CONFLICT_WORDS = listOf("", " OR ROLLBACK", " OR ABORT", " OR FAIL", " OR IGNORE", " OR REPLACE")

    const val OPEN_READWRITE = 0
    const val OPEN_READONLY = 1
    const val NO_LOCALIZED_COLLATORS = 16

    fun openDatabase(path: String, factory: Any?, flags: Int): SQLiteDatabase = open(path, flags and OPEN_READONLY != 0)

    internal fun open(path: String, readOnly: Boolean): SQLiteDatabase = try {
      val flags = if (readOnly) SQLITE_OPEN_READONLY else SQLITE_OPEN_READWRITE or SQLITE_OPEN_CREATE
      SQLiteDatabase(BundledSQLiteDriver().open(AppFolders.realPath(path), flags or SQLITE_OPEN_FULLMUTEX), readOnly)
    } catch (e: androidx.sqlite.SQLiteException) {
      throw SQLiteException(e.message, e)
    }

    internal fun NativeStatement.bindAll(args: List<Any?>) = args.forEachIndexed { i, arg ->
      when (arg) {
        null -> bindNull(i + 1)
        is String -> bindText(i + 1, arg)
        is Double -> bindDouble(i + 1, arg)
        is Float -> bindDouble(i + 1, arg.toDouble())
        is Number -> bindLong(i + 1, arg.toLong())
        is Boolean -> bindLong(i + 1, if (arg) 1L else 0L)
        is ByteArray -> bindBlob(i + 1, arg)
        else -> throw IllegalArgumentException("Cannot bind ${arg::class}")
      }
    }
  }
}

class SQLiteStatement internal constructor(private val db: SQLiteDatabase, private val native: NativeStatement) : AutoCloseable {
  fun bindString(index: Int, value: String) = native.bindText(index, value)
  fun bindLong(index: Int, value: Long) = native.bindLong(index, value)
  fun bindDouble(index: Int, value: Double) = native.bindDouble(index, value)
  fun bindNull(index: Int) = native.bindNull(index)
  fun clearBindings() = native.clearBindings()
  fun execute(): Unit = db.locked {
    try {
      while (native.step()) {}
    } finally {
      native.reset()
    }
  }
  fun executeInsert(): Long = execute().let { 0L }
  override fun close() = native.close()
}

/** Opens (and on the first start creates, later upgrades) the app's database. */
abstract class SQLiteOpenHelper(context: Context, private val name: String, factory: Any?, private val version: Int) : AutoCloseable {
  private var db: SQLiteDatabase? = null

  open fun onConfigure(db: SQLiteDatabase) {}
  abstract fun onCreate(db: SQLiteDatabase)
  abstract fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)
  open fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    throw SQLiteException("Can't downgrade database from version $oldVersion to $newVersion")
  }
  open fun onOpen(db: SQLiteDatabase) {}

  val writableDatabase: SQLiteDatabase
    get() = synchronized(this) {
      db ?: SQLiteDatabase.open(File(AppFolders.DATABASES, name).path, readOnly = false).also { opened ->
        try {
          onConfigure(opened)
          val old = opened.version
          if (old != version) {
            opened.beginTransaction()
            try {
              when {
                old == 0 -> onCreate(opened)
                old > version -> onDowngrade(opened, old, version)
                else -> onUpgrade(opened, old, version)
              }
              opened.version = version
              opened.setTransactionSuccessful()
            } finally {
              opened.endTransaction()
            }
          }
          onOpen(opened)
        } catch (e: Throwable) {
          opened.close()
          throw e
        }
        db = opened
      }
    }

  val readableDatabase: SQLiteDatabase get() = writableDatabase

  override fun close() = synchronized(this) {
    db?.close()
    db = null
  }
}
