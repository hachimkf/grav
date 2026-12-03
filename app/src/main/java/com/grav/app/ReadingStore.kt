package com.grav.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ReadingStore(context: Context) : SQLiteOpenHelper(context, "grav.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE readings (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "timestamp INTEGER NOT NULL, " +
                "kg REAL NOT NULL CHECK(kg >= 5 AND kg <= 300), " +
                "source TEXT NOT NULL, " +
                "impedance INTEGER DEFAULT NULL)"
        )
        db.execSQL("CREATE INDEX readings_time ON readings(timestamp)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE readings ADD COLUMN impedance INTEGER DEFAULT NULL")
        }
    }

    fun all(): List<Reading> = readableDatabase.rawQuery(
        "SELECT id,timestamp,kg,source,impedance FROM readings ORDER BY timestamp DESC, id DESC",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                val imp = if (c.isNull(4)) null else c.getInt(4)
                add(Reading(c.getLong(0), c.getLong(1), c.getDouble(2), c.getString(3), imp))
            }
        }
    }

    fun add(reading: Reading): Long {
        require(validWeight(reading.kg))
        reading.impedance?.let { require(validImpedance(it)) }
        return writableDatabase.insertOrThrow("readings", null, ContentValues().apply {
            put("timestamp", reading.timestamp)
            put("kg", reading.kg)
            put("source", reading.source)
            if (reading.impedance != null) put("impedance", reading.impedance) else putNull("impedance")
        })
    }

    fun updateImpedance(id: Long, impedance: Int) {
        require(validImpedance(impedance))
        writableDatabase.update("readings", ContentValues().apply {
            put("impedance", impedance)
        }, "id = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("readings", "id = ?", arrayOf(id.toString()))
    }
}
