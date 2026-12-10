package com.secure.codereviewer.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class FavoriteCode(
    val id: Long,
    val title: String,
    val language: String,
    val code: String,
    val createdAt: Long
)

/**
 * Offline SQLite storage for starred/favourite code snippets.
 * Uses Android's built-in SQLiteOpenHelper so it works 100% offline with zero extra dependencies.
 */
class FavoritesDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NAME (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_LANGUAGE TEXT NOT NULL,
                $COL_CODE TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
        onCreate(db)
    }

    fun insert(title: String, language: String = "cpp", code: String): Long {
        val values = ContentValues().apply {
            put(COL_TITLE, title)
            put(COL_LANGUAGE, language)
            put(COL_CODE, code)
            put(COL_CREATED_AT, System.currentTimeMillis())
        }
        return writableDatabase.insert(TABLE_NAME, null, values)
    }

    fun getAll(): List<FavoriteCode> {
        val list = mutableListOf<FavoriteCode>()
        val cursor = readableDatabase.query(
            TABLE_NAME,
            arrayOf(COL_ID, COL_TITLE, COL_LANGUAGE, COL_CODE, COL_CREATED_AT),
            null, null, null, null,
            "$COL_CREATED_AT DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    FavoriteCode(
                        id = it.getLong(it.getColumnIndexOrThrow(COL_ID)),
                        title = it.getString(it.getColumnIndexOrThrow(COL_TITLE)),
                        language = it.getString(it.getColumnIndexOrThrow(COL_LANGUAGE)),
                        code = it.getString(it.getColumnIndexOrThrow(COL_CODE)),
                        createdAt = it.getLong(it.getColumnIndexOrThrow(COL_CREATED_AT))
                    )
                )
            }
        }
        return list
    }

    fun delete(id: Long): Int {
        return writableDatabase.delete(TABLE_NAME, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun isFavorite(code: String): Boolean {
        val cursor = readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_NAME WHERE $COL_CODE = ? LIMIT 1",
            arrayOf(code)
        )
        return cursor.use { it.moveToFirst() }
    }

    companion object {
        private const val DB_NAME = "favorites.db"
        private const val DB_VERSION = 1
        private const val TABLE_NAME = "favorites"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_LANGUAGE = "language"
        private const val COL_CODE = "code"
        private const val COL_CREATED_AT = "created_at"
    }
}
