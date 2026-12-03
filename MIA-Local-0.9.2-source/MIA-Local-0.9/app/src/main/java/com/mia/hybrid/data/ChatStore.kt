package com.mia.hybrid.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues

/** Small local history store. Chat text never leaves the device unless the user sends it to a remote model. */
class ChatStore(context: Context) : SQLiteOpenHelper(context, "mia_history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, content TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(role: String, content: String, createdAt: Long = System.currentTimeMillis()) {
        writableDatabase.insert("messages", null, ContentValues().apply {
            put("role", role)
            put("content", content)
            put("created_at", createdAt)
        })
    }

    fun latest(limit: Int = 200): List<StoredMessage> {
        val result = mutableListOf<StoredMessage>()
        readableDatabase.rawQuery(
            "SELECT id, role, content, created_at FROM messages ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += StoredMessage(
                    id = cursor.getLong(0),
                    role = cursor.getString(1),
                    content = cursor.getString(2),
                    createdAt = cursor.getLong(3)
                )
            }
        }
        return result.reversed()
    }

    fun clear() {
        writableDatabase.delete("messages", null, null)
    }
}

data class StoredMessage(
    val id: Long = 0,
    val role: String,
    val content: String,
    val createdAt: Long
)
