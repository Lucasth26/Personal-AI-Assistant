package com.example.one

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppScreen(onToggleRecording: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app", Context.MODE_PRIVATE) }
    val dir = remember { context.getExternalFilesDir(null)!! }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var key by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }

    Scaffold(bottomBar = {
        NavigationBar {
            listOf("🎙" to "Ghi âm", "📄" to "Báo cáo", "⚙" to "Cài đặt", "✅" to "Công việc", "📔" to "Nhật ký")                .forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon) },
                        label = { Text(label) }
                    )
                }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (tab) {
                0 -> {
                    val recording = RecordingService.isRecording
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val count = dir.listFiles { f ->
                        f.name.startsWith(today) && f.extension == "m4a"
                    }?.size ?: 0
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onToggleRecording, modifier = Modifier.size(180.dp)) {
                        Text(if (recording) "Dừng" else "Bắt đầu")
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(if (recording) "Đang ghi âm..." else "Đã dừng")
                    Text("Hôm nay: $count đoạn ghi âm")
                    Spacer(Modifier.weight(1f))
                }
                1 -> {
                    Button(
                        enabled = !busy && key.isNotEmpty(),
                        onClick = {
                            busy = true
                            scope.launch {
                                status = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val result = makeReport(key, dir) { status = it }
                                        // Báo cáo đã lưu thành file thì không cần hiện lại ở đây
                                        if (result.length > 80) "" else result
                                    }.getOrElse { "Lỗi: ${it.message}" }
                                }
                                selected = null
                                busy = false
                            }
                        }
                    ) { Text("Tạo báo cáo hôm nay") }
                    if (status.isNotEmpty()) Text(status)

                    val reports = dir.listFiles { f -> f.name.startsWith("report_") }
                        ?.sortedByDescending { it.name }.orEmpty()
                    val shown = reports.find { it.name == selected } ?: reports.firstOrNull()

                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        reports.forEach {
                            FilterChip(
                                selected = it == shown,
                                onClick = { selected = it.name },
                                label = { Text(it.name.removePrefix("report_").removeSuffix(".txt")) },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                    Text(
                        shown?.readText() ?: "Chưa có báo cáo",
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    )
                }
                4 -> DiaryList(dir)
                else -> {
                    OutlinedTextField(
                        value = key,
                        onValueChange = {
                            key = it.trim()
                            prefs.edit().putString("key", key).apply()
                        },
                        label = { Text("API key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Báo cáo tự động: 20:00 mỗi ngày")
                }
            }
        }
    }
}