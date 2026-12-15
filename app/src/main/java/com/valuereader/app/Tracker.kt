package com.valuereader.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Tracker(private val ctx: Context) {

    private var hist: List<String> = emptyList()
    private var noMatch = 0
    private var saved = 0
    private var frames = 0
    private var lastNew = "-"

    fun frame() { frames++ }

    fun onReading(values: List<String>) {
        val line = values.take(8).joinToString(" ")
        if (values.size < 3) {
            status("قرأ ${values.size} أرقام فقط (يلزم 3 على الأقل): $line")
            return
        }
        if (hist.isEmpty()) {
            hist = values
            status("تم حفظ القراءة الأولى كنقطة بداية. يبدأ التسجيل عند ظهور قيمة جديدة.\n$line")
            return
        }
        val k = Matcher.findShift(values, hist)
        if (k > 0) {
            val fresh = values.take(k)
            fresh.asReversed().forEach { save(it) }
            hist = (fresh + hist).take(40)
            noMatch = 0
            saved += k
            lastNew = fresh.joinToString(" ")
            status("سُجّلت $k قيمة جديدة: $lastNew\n$line")
        } else if (k == 0) {
            noMatch = 0
            status("لا جديد. آخر ما سُجّل: $lastNew\n$line")
        } else {
            noMatch++
            if (noMatch >= 10) {
                hist = values
                noMatch = 0
                status("أعدت ضبط نقطة البداية بعد عدم التطابق.\n$line")
            } else {
                status("القراءة لا تطابق السجل (محاولة $noMatch من 10)\nالسجل: ${hist.take(5).joinToString(" ")}\nالقراءة: $line")
            }
        }
    }

    private fun save(v: String) {
        val f = File(ctx.filesDir, "values.csv")
        if (!f.exists()) f.writeText("\uFEFFالتاريخ,الوقت,القيمة\n")
        val d = Date()
        f.appendText(
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d) + "," +
                SimpleDateFormat("HH:mm:ss", Locale.US).format(d) + "," + v + "\n"
        )
    }

    fun status(msg: String) {
        try {
            File(ctx.filesDir, "status.txt").writeText("صور: $frames | مسجّل: $saved\n$msg")
        } catch (_: Exception) {
        }
    }
}
