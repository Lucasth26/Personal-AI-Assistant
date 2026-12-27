package com.example.one

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")

fun makeReport(key: String, dir: File, progress: (String) -> Unit): String {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val audios = dir.listFiles { f -> f.name.startsWith(today) && f.extension == "m4a" }
        ?.sortedBy { it.name }.orEmpty()
        .let { if (RecordingService.isRecording) it.dropLast(1) else it }
    if (audios.isEmpty()) return "Hôm nay chưa có ghi âm"

    fun textOf(f: File) = File(dir, f.nameWithoutExtension + ".txt")

    // Gộp tối đa 6 file một lần gửi; file đã chép chữ thì bỏ qua
    val batches = audios.filter { !textOf(it).exists() }.chunked(6)
    batches.forEachIndexed { i, batch ->
        progress("Đang chép chữ ${i + 1}/${batches.size}...")
        val parts = JSONArray().put(
            text(
                "Chép lại nguyên văn lời nói tiếng Việt trong các đoạn ghi âm, theo thứ tự. " +
                        "Không nghe rõ thì ghi [?]. Đoạn không có lời nói thì bỏ qua, không bịa."
            )
        )
        batch.forEach {
            parts.put(
                JSONObject().put(
                    "inline_data", JSONObject()
                        .put("mime_type", "audio/m4a")
                        .put("data", Base64.encodeToString(it.readBytes(), Base64.NO_WRAP))
                )
            )
        }
        val answer = ask(key, parts)
        batch.forEachIndexed { j, f -> textOf(f).writeText(if (j == 0) answer else "") }
    }

    val transcript = audios.joinToString("\n") {
        val t = textOf(it).readText()
        if (t.isBlank()) "" else "[${it.nameWithoutExtension}]\n$t"
    }.trim()
    File(dir, "transcript_$today.txt").writeText(transcript)
    if (transcript.isEmpty()) return "Không có lời nói nào trong ghi âm hôm nay"

    val previous = dir.listFiles { f ->
        f.name.startsWith("report_") && f.name <= "report_$today.txt"
    }?.maxByOrNull { it.name }?.readText() ?: "(chưa có)"

    progress("Đang phân tích...")
    val report = ask(
        key, JSONArray().put(
            text(
                "Đây là lời nói trong ngày của tôi (có thể có từ chép sai). Viết báo cáo ngắn, " +
                        "không dùng ký hiệu markdown, gồm: 1) Việc đã làm 2) Việc còn dở hoặc chưa xác định " +
                        "3) Cam kết và deadline 4) Việc cần làm ngày mai theo ưu tiên. " +
                        "Không có bằng chứng đã xong thì ghi chưa xác định. Không bịa.\n\n" +
                        "Riêng phần cuối báo cáo, ghi mỗi công việc trên một dòng, bắt đầu bằng '- [ ] ' " +
                        "nếu chưa xong, '- [x] ' nếu đã xong. Việc đã tích [x] trong báo cáo trước thì giữ [x].\n\n" +
                        "BÁO CÁO TRƯỚC (mang việc còn dở sang):\n$previous\n\nLỜI NÓI HÔM NAY:\n$transcript"
            )
        )
    )
    File(dir, "report_$today.txt").writeText(report)
    Diary.add(dir, today, report)
    return report
}

private fun text(s: String) = JSONObject().put("text", s)

// Model quá tải (503) hoặc hết lượt (429) thì chờ rồi thử model khác
private fun ask(key: String, parts: JSONArray): String {
    val body = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        .put(
            "generationConfig", JSONObject()
                .put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        )
        .toString().toByteArray()
    var error = ""
    repeat(4) { attempt ->
        val first = if (parts.length() == 1) 1 else 0   // 1 phần = bước phân tích
        val model = MODELS[(first + attempt) % MODELS.size]
        val c =
            URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 30_000
        c.readTimeout = 300_000
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("x-goog-api-key", key)
        c.outputStream.use { it.write(body) }

        val code = c.responseCode
        if (code == 200) {
            val candidate = JSONObject(c.inputStream.bufferedReader().readText())
                .getJSONArray("candidates").getJSONObject(0)
            check(candidate.optString("finishReason") == "STOP") { "AI trả lời chưa trọn vẹn" }
            val out = candidate.optJSONObject("content")?.optJSONArray("parts") ?: return ""
            return (0 until out.length()).joinToString("") {
                out.getJSONObject(it).optString("text")
            }
        }
        error = "$code: ${c.errorStream?.bufferedReader()?.readText()}"
        if (code != 429 && code != 503) throw Exception(error)
        Thread.sleep(20_000)
    }
    throw Exception(error)
}