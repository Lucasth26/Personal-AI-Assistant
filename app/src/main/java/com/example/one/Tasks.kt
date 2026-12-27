package com.example.one

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.io.File

@Composable
fun TaskList(dir: File) {
    val report = remember {
        dir.listFiles { f -> f.name.startsWith("report_") }?.maxByOrNull { it.name }
    }
    var lines by remember { mutableStateOf(report?.readLines().orEmpty()) }

    if (lines.none { it.startsWith("- [") }) {
        Text("Chưa có công việc. Hãy tạo báo cáo trước.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(lines) { i, line ->
            if (line.startsWith("- [")) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = line.startsWith("- [x]"),
                        onCheckedChange = { done ->
                            val mark = if (done) "- [x]" else "- [ ]"
                            lines = lines.toMutableList().also { it[i] = mark + line.drop(5) }
                            report?.writeText(lines.joinToString("\n"))
                        }
                    )
                    Text(line.drop(5).trim())
                }
            }
        }
    }
}