package com.example.biensoapp

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Plate(
    val id: Long = 0,
    val bienSo: String,
    val loaiXe: String,
    val imagePath: String?,
    val time: Long = System.currentTimeMillis()
)

class PlateDb(context: Context) : SQLiteOpenHelper(context, "plates.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE plates(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                bienSo TEXT NOT NULL,
                loaiXe TEXT NOT NULL,
                imagePath TEXT,
                time INTEGER NOT NULL)"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS plates")
        onCreate(db)
    }

    fun insert(p: Plate) {
        val cv = ContentValues().apply {
            put("bienSo", p.bienSo)
            put("loaiXe", p.loaiXe)
            put("imagePath", p.imagePath)
            put("time", p.time)
        }
        writableDatabase.insert("plates", null, cv)
    }

    fun all(): List<Plate> {
        val list = mutableListOf<Plate>()
        readableDatabase.rawQuery("SELECT * FROM plates ORDER BY time DESC", null).use { c ->
            while (c.moveToNext()) {
                list += Plate(
                    c.getLong(0), c.getString(1), c.getString(2),
                    c.getString(3), c.getLong(4)
                )
            }
        }
        return list
    }

    fun delete(id: Long) {
        writableDatabase.delete("plates", "id=?", arrayOf(id.toString()))
    }
}