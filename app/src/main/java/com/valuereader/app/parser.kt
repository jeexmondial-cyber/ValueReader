package com.valuereader.app

import com.google.mlkit.vision.text.Text

object Parser {

    private val tokenRegex = Regex("""\d+(?:\.\d+)?""")

    private data class El(val s: String, val cx: Float, val cy: Float, val h: Int)

    private fun normalize(t: String): String {
        val sb = StringBuilder()
        for (ch in t) {
            val r = when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                ',', '٫', '،' -> '.'
                'O', 'o' -> '0'
                'l', 'I', '|' -> '1'
                'S' -> '5'
                'B' -> '8'
                else -> ch
            }
            sb.append(r)
        }
        return sb.toString()
    }

    /**
     * القيمة دائماً برقمين بعد الفاصلة. إن ضاعت النقطة (مثل 269) نضعها قبل آخر رقمين (2.69).
     * يرجع null إذا كان النص لا يصلح قيمة.
     */
    fun toValue(tok: String): String? {
        val v: String
        if (tok.contains('.')) {
            val p = tok.split('.')
            if (p.size != 2 || p[1].length != 2 || p[0].isEmpty() || p[0].length > 4) return null
            v = tok
        } else {
            if (tok.length < 3 || tok.length > 6) return null
            v = tok.substring(0, tok.length - 2) + "." + tok.substring(tok.length - 2)
        }
        if (v.length > 1 && v[0] == '0' && v[1] != '.') return null
        val d = v.toDoubleOrNull() ?: return null
        if (d < 1.0 || d > 9999.99) return null
        return v
    }

    /** يرجع القيم مرتبة: الأحدث أولاً */
    fun parse(text: Text, newestLeft: Boolean): List<String> {
        val els = ArrayList<El>()
        for (b in text.textBlocks) for (l in b.lines) for (e in l.elements) {
            val box = e.boundingBox ?: continue
            for (m in tokenRegex.findAll(normalize(e.text))) {
                val v = toValue(m.value) ?: continue
                els.add(El(v, box.exactCenterX(), box.exactCenterY(), box.height()))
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
