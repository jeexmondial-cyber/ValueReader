package com.valuereader.app

object Matcher {

    /** يطابق القراءة الجديدة (الأحدث أولاً) مع السجل. يرجع عدد القيم الجديدة، أو -1 إن لم يجد تطابقاً. */
    fun findShift(reading: List<String>, hist: List<String>): Int {
        val maxK = minOf(reading.size - 2, 15)
        for (k in 0..maxK) {
            val n = minOf(8, reading.size - k, hist.size)
            if (n < 2) continue
            var bad = 0
            for (i in 0 until n) if (reading[k + i] != hist[i]) bad++
            val allowed = if (n < 4) 0 else if (n < 8) 1 else 2
            if (bad <= allowed) return k
        }
        return -1
    }

    /** أزواج (i, j) المتطابقة بين قائمتين مرتبتين من الأحدث، مع تفضيل الأقرب للأحدث */
    fun lcsPairs(a: List<String>, b: List<String>): List<Pair<Int, Int>> {
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = ArrayList<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (a[i] == b[j]) {
                out.add(Pair(i, j))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++
            } else {
                j++
            }
        }
        return out
    }
}
