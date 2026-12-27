package com.example.one

import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Entry(val id: Long, val date: String, val time: String, val content: String)

object Diary {
    private fun open(dir: File): SQLiteDatabase {
        val db = SQLiteDatabase.openOrCreateDatabase(File(dir, "diary.db"), null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS entry(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT, time TEXT, content TEXT)"
        )
        return db
    }

    fun add(dir: File, date: String, content: String) {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        open(dir).use {
            it.execSQL(
                "INSERT INTO entry(date, time, content) VALUES(?, ?, ?)",
                arrayOf(date, time, content)
            )
        }
    }

    fun all(dir: File): List<Entry> = open(dir).use { db ->
        db.rawQuery("SELECT id, date, time, content FROM entry ORDER BY id DESC", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Entry(c.getLong(0), c.getString(1), c.getString(2), c.getString(3)))
                }
            }
        }
    }
}

@Composable
fun DiaryList(dir: File) {
    val entries = remember { Diary.all(dir) }
    var opened by remember { mutableStateOf<Long?>(null) }

    if (entries.isEmpty()) {
        Text("Nhật ký còn trống. Hãy tạo báo cáo.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = { it.id }) { e ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    .clickable { opened = if (opened == e.id) null else e.id }
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${e.date}  ${e.time}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        e.content,
                        maxLines = if (opened == e.id) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}