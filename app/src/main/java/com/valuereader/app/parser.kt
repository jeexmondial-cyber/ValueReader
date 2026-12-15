package com.valuereader.app

import com.google.mlkit.vision.text.Text

object Parser {

    private val numRegex = Regex("""\d{1,4}\.\d{1,3}""")

    private data class El(val s: String, val cx: Float, val cy: Float, val h: Int)

    private fun normalize(t: String): String {
        val sb = StringBuilder()
        for (ch in t) {
            val r = when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                ',', '\u066B', '\u060C' -> '.'
                else -> ch
            }
            sb.append(r)
        }
        return sb.toString()
    }

    /** يرجع الأرقام العشرية مرتبة: الأحدث أولاً */
    fun parse(text: Text, newestLeft: Boolean): List<String> {
        val els = ArrayList<El>()
        for (b in text.textBlocks) for (l in b.lines) for (e in l.elements) {
            val box = e.boundingBox ?: continue
            for (m in numRegex.findAll(normalize(e.text))) {
                els.add(El(m.value, box.exactCenterX(), box.exactCenterY(), box.height()))
            }
        }
        if (els.isEmpty()) return emptyList()
        val hs = els.map { it.h }.sorted()
        val medH = hs[hs.size / 2].toFloat()
        val rows = ArrayList<MutableList<El>>()
        for (e in els.sortedBy { it.cy }) {
            val last = rows.lastOrNull()
            if (last != null && e.cy - last[0].cy < medH * 0.6f) last.add(e) else rows.add(mutableListOf(e))
        }
        val out = ArrayList<String>()
        for (row in rows) {
            val ordered = if (newestLeft) row.sortedBy { it.cx } else row.sortedByDescending { it.cx }
            for (e in ordered) out.add(e.s)
        }
        return out
    }
}
