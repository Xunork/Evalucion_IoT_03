package com.example.temporaptor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.database.sqlite.transaction
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StoredReading(
    val id: Long,
    val timestamp: Long,
    val boot: String,
    val seq: Long,
    val temp: Float,
    val airHumidity: Float,
    val soilHumidity: Float,
    val alarm: Boolean
)

data class PendingCommand(val type: String, val payload: String, val createdAt: Long)

class ReadingStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "temporaptor_lecturas.db", null, 1) {
    companion object {
        private const val MAX_ROWS = 20_000
        private const val KEEP_SYNCED_MS = 7L * 24 * 60 * 60 * 1000

        @Volatile
        private var instance: ReadingStore? = null

        fun get(context: Context): ReadingStore =
            instance ?: synchronized(this) {
                instance ?: ReadingStore(context).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE lecturas (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                boot TEXT NOT NULL,
                seq INTEGER NOT NULL,
                temp REAL NOT NULL,
                aire REAL NOT NULL,
                suelo REAL NOT NULL,
                alarma INTEGER NOT NULL,
                sincronizada INTEGER NOT NULL DEFAULT 0,
                UNIQUE(boot, seq)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_lecturas_sync ON lecturas(sincronizada, id)")
        db.execSQL(
            """
            CREATE TABLE comandos_pendientes (
                tipo TEXT PRIMARY KEY,
                payload TEXT NOT NULL,
                creado INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insertReadings(rows: List<StoredReading>): Int {
        if (rows.isEmpty()) return 0
        var inserted = 0
        writableDatabase.transaction {
            for (r in rows) {
                val cv = ContentValues().apply {
                    put("ts", r.timestamp)
                    put("boot", r.boot)
                    put("seq", r.seq)
                    put("temp", r.temp)
                    put("aire", r.airHumidity)
                    put("suelo", r.soilHumidity)
                    put("alarma", if (r.alarm) 1 else 0)
                }
                if (insertWithOnConflict("lecturas", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L) inserted++
            }
        }
        if (inserted > 0) purge()
        return inserted
    }

    fun unsynced(limit: Int): List<StoredReading> =
        query("SELECT * FROM lecturas WHERE sincronizada = 0 ORDER BY id LIMIT ?", arrayOf(limit.toString()))

    fun recent(limit: Int): List<StoredReading> =
        query("SELECT * FROM lecturas ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).reversed()

    fun markSynced(ids: List<Long>) {
        if (ids.isEmpty()) return
        writableDatabase.transaction {
            ids.chunked(500).forEach { chunk ->
                execSQL("UPDATE lecturas SET sincronizada = 1 WHERE id IN (${chunk.joinToString(",")})")
            }
        }
    }

    fun countAll(): Int = count("SELECT COUNT(*) FROM lecturas")

    fun countUnsynced(): Int = count("SELECT COUNT(*) FROM lecturas WHERE sincronizada = 0")

    private fun purge() {
        val db = writableDatabase
        db.delete("lecturas", "sincronizada = 1 AND ts < ?", arrayOf((System.currentTimeMillis() - KEEP_SYNCED_MS).toString()))
        val total = countAll()
        if (total > MAX_ROWS) {
            db.execSQL(
                "DELETE FROM lecturas WHERE id IN (SELECT id FROM lecturas ORDER BY sincronizada DESC, id ASC LIMIT ${total - MAX_ROWS})"
            )
        }
    }

    private fun query(sql: String, args: Array<String>): List<StoredReading> {
        val out = mutableListOf<StoredReading>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += StoredReading(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    timestamp = c.getLong(c.getColumnIndexOrThrow("ts")),
                    boot = c.getString(c.getColumnIndexOrThrow("boot")),
                    seq = c.getLong(c.getColumnIndexOrThrow("seq")),
                    temp = c.getFloat(c.getColumnIndexOrThrow("temp")),
                    airHumidity = c.getFloat(c.getColumnIndexOrThrow("aire")),
                    soilHumidity = c.getFloat(c.getColumnIndexOrThrow("suelo")),
                    alarm = c.getInt(c.getColumnIndexOrThrow("alarma")) == 1
                )
            }
        }
        return out
    }

    private fun count(sql: String): Int =
        readableDatabase.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun putPendingCommand(type: String, payload: String) {
        val cv = ContentValues().apply {
            put("tipo", type)
            put("payload", payload)
            put("creado", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("comandos_pendientes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removePendingCommand(type: String) {
        writableDatabase.delete("comandos_pendientes", "tipo = ?", arrayOf(type))
    }

    fun pendingCommands(): List<PendingCommand> {
        val out = mutableListOf<PendingCommand>()
        readableDatabase.rawQuery("SELECT tipo, payload, creado FROM comandos_pendientes ORDER BY creado", null).use { c ->
            while (c.moveToNext()) out += PendingCommand(c.getString(0), c.getString(1), c.getLong(2))
        }
        return out
    }

    fun exportCsv(context: Context): String? {
        val rows = query("SELECT * FROM lecturas ORDER BY ts", emptyArray())
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val csv = buildString {
            append("fecha_hora,placa_boot,secuencia,temperatura_c,humedad_aire_pct,humedad_tierra_pct,alarma,sincronizada\n")
            val syncedIds = query("SELECT * FROM lecturas WHERE sincronizada = 1", emptyArray()).map { it.id }.toHashSet()
            rows.forEach {
                append(fmt.format(Date(it.timestamp))).append(',')
                append(it.boot).append(',').append(it.seq).append(',')
                append(String.format(Locale.US, "%.1f,%.1f,%.0f", it.temp, it.airHumidity, it.soilHumidity)).append(',')
                append(if (it.alarm) 1 else 0).append(',')
                append(if (it.id in syncedIds) 1 else 0).append('\n')
            }
        }
        val name = "temporaptor_lecturas_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) } ?: return null
                "Descargas/$name"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
                val file = File(dir, name)
                file.writeText(csv, Charsets.UTF_8)
                file.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }
}
