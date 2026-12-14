                val fresh = values.take(k)
                fresh.asReversed().forEach { save(it) }
                hist = (fresh + hist).take(40)
                noMatch = 0
                saved += k
                lastNew = fresh.joinToString(" ")
                status("سُجّلت $k قيمة جديدة: $lastNew\n$line")
            }
            k == 0 -> {
                noMatch = 0
                status("لا جديد. آخر ما سُجّل: $lastNew\n$line")
            }
            else -> {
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
    }

    private fun save(v: String) {
        val f = File(filesDir, "values.csv")
        if (!f.exists()) f.writeText("﻿التاريخ,الوقت,القيمة\n")
        val d = Date()
        f.appendText(
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d) + "," +
                SimpleDateFormat("HH:mm:ss", Locale.US).format(d) + "," + v + "\n"
        )
    }

    private fun status(msg: String) {
        try {
            File(filesDir, "status.txt").writeText("صور: $frames | مسجّل: $saved\n$msg")
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection?.stop() } catch (_: Exception) {}
        try { File(filesDir, "status.txt").writeText("متوقف") } catch (_: Exception) {}
        super.onDestroy()
    }
}

/** يطابق القراءة الجديدة (الأحدث أولاً) مع السجل ويرجع عدد القيم الجديدة، أو -1 إن لم يجد تطابقاً. */
object Matcher {
    fun findShift(reading: List<String>, hist: List<String>): Int {
        val maxK = minOf(reading.size - 2, 15)
        for (k in 0..maxK) {
            val n = minOf(8, reading.size - k, hist.size)
            if (n < 2) continue
            var bad = 0
            for (i in 0 until n) if (reading[k + i] != hist[i]) bad++
            val allowed = if (n >= 4) 1 else 0   // يتحمل خطأ OCR واحداً
            if (bad <= allowed) return k
        }
        return -1
    }
}
