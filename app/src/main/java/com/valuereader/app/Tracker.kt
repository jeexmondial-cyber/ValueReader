package com.valuereader.app

import android.content.Context
import java.io.File

class Tracker(private val ctx: Context) {

    private val store = Store(ctx)
    private var pending: List<String>? = null
    private var pendTs = 0L
    private var pendCnt = 0
    private val recent = ArrayList<List<String>>()
    private var prevStrip: List<String>? = null
    private var noMatch = 0
    private var committed = 0
    private var frames = 0
    private var lastNote = ""
    private var stripMsg = "الشريط: -"
    private var tableMsg = "الجدول: -"

    fun frame() { frames++ }

    fun note(msg: String) {
        lastNote = msg
        publish()
    }

    // ---------- الشريط العلوي: يتحقق من آخر القيم في كل التقاطة ----------
    fun onStrip(values: List<String>, tableEnabled: Boolean) {
        store.load()
        if (values.size < 3) {
            stripMsg = "الشريط: قرأ ${values.size} فقط"
            publish()
            return
        }
        stripMsg = "الشريط: " + values.take(4).joinToString(" ")
        if (store.rows.isEmpty()) {
            if (!tableEnabled && values.size >= 4 && values == prevStrip) baseline(values)
            prevStrip = values
            publish()
            return
        }
        prevStrip = values
        val k = processNew(values)
        if (!tableEnabled && k == -1 && noMatch >= 10) {
            baseline(values)
            noMatch = 0
        }
        publish()
    }

    // ---------- الجدول: نقطة البداية الكاملة + التحقق والتصحيح ----------
    fun onTable(values: List<String>) {
        store.load()
        if (values.size < 12) {
            tableMsg = "الجدول: قرأ ${values.size} فقط (يلزم 12 على الأقل)"
            publish()
            return
        }
        recent.add(values)
        if (recent.size > 6) recent.removeAt(0)
        val stable = recent.count { it == values }
        tableMsg = "الجدول: ${values.size} قيمة (ثبات $stable من 3)"
        if (store.rows.isEmpty()) {
            if (stable >= 3) baseline(values)
            publish()
            return
        }
        val k = processNew(values)
        if (k == -1 && noMatch >= 10 && stable >= 3) {
            baseline(values)
            noMatch = 0
            tableMsg += " — فجوة: أضفت الجدول كنقطة جديدة"
        } else if (pending == null && stable >= 3 && k >= 0) {
            val ch = repair(values)
            tableMsg += if (ch < 0) " — لا يطابق السجل" else if (ch == 0) " — تم التحقق ✔" else " — صحّحت $ch"
        }
        publish()
    }

    /** يكتشف القيم الجديدة، ولا يسجّلها إلا إذا تكررت قراءتها مرتين */
    private fun processNew(values: List<String>): Int {
        val t = System.currentTimeMillis()
        if (pending != null && t - pendTs > 6000) pending = null
        val h = store.hist(40)
        val k = Matcher.findShift(values, h)
        if (k > 0) {
            val fresh = values.take(k)
            if (pending == fresh) {
                pendCnt++
            } else {
                pending = fresh
                pendTs = t
                pendCnt = 1
            }
            if (pendCnt >= 2) {
                for (idx in fresh.size - 1 downTo 0) {
                    store.append(Row(pendTs + (fresh.size - 1 - idx), fresh[idx]))
                }
                committed += fresh.size
                lastNote = "سُجّلت ${fresh.size} قيمة جديدة: " + fresh.joinToString(" ")
                pending = null
                pendCnt = 0
            }
            noMatch = 0
        } else if (k == 0) {
            noMatch = 0
        } else {
            noMatch++
        }
        return k
    }

    private fun baseline(values: List<String>) {
        val t = System.currentTimeMillis()
        val n = values.size
        for (idx in n - 1 downTo 0) store.append(Row(t - idx, values[idx]))
        committed += n
        lastNote = "حُفظت $n قيمة كنقطة بداية"
    }

    /** يقارن الجدول بآخر السجل ويصحّح النقص والخطأ. يرجع -1 إن لم يكن قابلاً للمقارنة، وإلا عدد التصحيحات. */
    private fun repair(t: List<String>): Int {
        val n = t.size
        val h = store.hist(40)
        val m = minOf(h.size, n + 3)
        val pairs = Matcher.lcsPairs(t, h.subList(0, m))
        if (pairs.isEmpty() || pairs.size < n - 3) return -1
        val rows = store.rows
        val total = rows.size
        val win = ArrayList<Row>()
        for (p in 0 until m) win.add(rows[total - 1 - p])
        val out = ArrayList<Row>()
        var changes = 0
        val i0 = pairs[0].first
        val j0 = pairs[0].second
        if (i0 == j0) {
            for (p in 0 until i0) {
                out.add(Row(win[p].ts, t[p]))
                if (win[p].v != t[p]) changes++
            }
        } else {
            for (p in 0 until j0) out.add(win[p])
        }
        out.add(win[j0])
        for (q in 0 until pairs.size - 1) {
            val i1 = pairs[q].first
            val j1 = pairs[q].second
            val i2 = pairs[q + 1].first
            val j2 = pairs[q + 1].second
            val dCount = j2 - j1 - 1
            val iCount = i2 - i1 - 1
            if (dCount == iCount) {
                for (x in 0 until dCount) {
                    val d = j1 + 1 + x
                    val i = i1 + 1 + x
                    out.add(Row(win[d].ts, t[i]))
                    if (win[d].v != t[i]) changes++
                }
            } else {
                val tsNew = win[j1].ts
                val tsOld = win[j2].ts
                for (x in 0 until iCount) {
                    val ts = tsNew + (tsOld - tsNew) * (x + 1) / (iCount + 1)
                    out.add(Row(ts, t[i1 + 1 + x]))
                    changes++
                }
                changes += dCount
            }
            out.add(win[j2])
        }
        if (changes == 0) return 0
        val jl = pairs[pairs.size - 1].second
        val keep = ArrayList<Row>(rows.subList(0, total - 1 - jl))
        for (x in out.indices.reversed()) keep.add(out[x])
        store.rows = keep
        store.save()
        lastNote = "صحّحت $changes في آخر الجدول"
        return changes
    }

    private fun publish() {
        val sb = StringBuilder()
        sb.append("صور: $frames | محفوظ: ${store.rows.size} | جديد في هذه الجلسة: $committed\n")
        sb.append(stripMsg).append('\n').append(tableMsg)
        if (lastNote.isNotEmpty()) sb.append('\n').append(lastNote)
        try {
            File(ctx.filesDir, "status.txt").writeText(sb.toString())
        } catch (_: Exception) {
        }
    }
}
