package com.valuereader.app

/** يطابق القراءة الجديدة (الأحدث أولاً) مع السجل. يرجع عدد القيم الجديدة، أو -1 إن لم يجد تطابقاً. */
object Matcher {
    fun findShift(reading: List<String>, hist: List<String>): Int {
        val maxK = minOf(reading.size - 2, 15)
        for (k in 0..maxK) {
            val n = minOf(8, reading.size - k, hist.size)
            if (n < 2) continue
            var bad = 0
            for (i in 0 until n) if (reading[k + i] != hist[i]) bad++
            val allowed = if (n >= 4) 1 else 0
            if (bad <= allowed) return k
        }
        return -1
    }
}
