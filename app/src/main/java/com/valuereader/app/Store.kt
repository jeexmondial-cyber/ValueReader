package com.valuereader.app

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/** القيم الافتراضية للإعدادات (مشتركة بين الشاشة والخدمة) */
object Cfg {
    val ints = linkedMapOf(
        "top" to 25, "bottom" to 30, "left" to 28, "right" to 72,
        "tTop" to 37, "tBottom" to 47, "tLeft" to 29, "tRight" to 95
    )
    val bools = linkedMapOf("newestLeft" to true, "tEnabled" to true, "tNewestLeft" to false)

    fun int(sp: SharedPreferences, k: String): Int = sp.getInt(k, ints[k] ?: 0)
    fun bool(sp: SharedPreferences, k: String): Boolean = sp.getBoolean(k, bools[k] ?: false)
}

class Row(var ts: Long, var v: String)

/** سجل القيم الدائم: سطر لكل قيمة بصيغة  وقت_بالميلي;قيمة */
class Store(ctx: Context) {

    private val file = File(ctx.filesDir, "rows.txt")
    var rows = ArrayList<Row>()

    init {
        load()
    }

    fun load() {
        val out = ArrayList<Row>()
        if (file.exists()) {
            for (line in file.readLines()) {
                val i = line.indexOf(';')
                if (i <= 0) continue
                val ts = line.substring(0, i).toLongOrNull() ?: continue
                out.add(Row(ts, line.substring(i + 1)))
            }
        }
        rows = out
    }

    fun append(r: Row) {
        rows.add(r)
        file.appendText(r.ts.toString() + ";" + r.v + "\n")
    }

    fun save() {
        val sb = StringBuilder()
        for (r in rows) sb.append(r.ts).append(';').append(r.v).append('\n')
        val tmp = File(file.path + ".tmp")
        tmp.writeText(sb.toString())
        tmp.renameTo(file)
    }

    fun clear() {
        rows = ArrayList()
        file.delete()
    }

    /** آخر n قيمة، الأحدث أولاً */
    fun hist(n: Int): List<String> {
        val out = ArrayList<String>()
        var i = rows.size - 1
        while (i >= 0 && out.size < n) {
            out.add(rows[i].v)
            i--
        }
        return out
    }
}
