package com.grav.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ReadingStore(context: Context) : SQLiteOpenHelper(context, "grav.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE readings (id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp INTEGER NOT NULL, kg REAL NOT NULL CHECK(kg >= 5 AND kg <= 300), source TEXT NOT NULL)")
        db.execSQL("CREATE INDEX readings_time ON readings(timestamp)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun all(): List<Reading> = readableDatabase.rawQuery("SELECT id,timestamp,kg,source FROM readings ORDER BY timestamp DESC, id DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(Reading(c.getLong(0), c.getLong(1), c.getDouble(2), c.getString(3))) }
    }
    fun add(reading: Reading) {
        require(validWeight(reading.kg))
        writableDatabase.insertOrThrow("readings", null, ContentValues().apply {
            put("timestamp", reading.timestamp); put("kg", reading.kg); put("source", reading.source)
        })
    }
    fun delete(id: Long) { writableDatabase.delete("readings", "id = ?", arrayOf(id.toString())) }
    fun deleteDemo() { writableDatabase.delete("readings", "source = ?", arrayOf("Demo")) }
    fun addDemo() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            deleteDemo()
            val today = java.time.LocalDate.now()
            for (daysAgo in 0..34) {
                val date = today.minusDays(daysAgo.toLong())
                val kg = 78.4 + daysAgo * 0.075 + kotlin.math.sin(daysAgo * 1.4) * 0.15
                add(Reading(timestamp = date.atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), kg = kg, source = "Demo"))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
