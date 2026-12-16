package com.valuereader.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** ينشئ ملف Excel (xlsx) بثلاثة أعمدة: التاريخ، الوقت، القيمة */
object Xlsx {

    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    private fun textCell(ref: String, s: String): String =
        "<c r=\"" + ref + "\" t=\"inlineStr\"><is><t>" + s + "</t></is></c>"

    fun build(rows: List<Row>): ByteArray {
        val dateF = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeF = SimpleDateFormat("HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append(HEAD)
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
        sb.append("<row r=\"1\">")
        sb.append(textCell("A1", "التاريخ")).append(textCell("B1", "الوقت")).append(textCell("C1", "القيمة"))
        sb.append("</row>")
        var r = 2
        for (row in rows) {
            val d = Date(row.ts)
            sb.append("<row r=\"").append(r).append("\">")
            sb.append(textCell("A$r", dateF.format(d)))
            sb.append(textCell("B$r", timeF.format(d)))
            sb.append("<c r=\"C").append(r).append("\"><v>").append(row.v).append("</v></c>")
            sb.append("</row>")
            r++
        }
        sb.append("</sheetData></worksheet>")

        val types = HEAD +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "</Types>"
        val rels = HEAD +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"
        val book = HEAD +
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets><sheet name=\"Values\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
        val bookRels = HEAD +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "</Relationships>"

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            put("[Content_Types].xml", types)
            put("_rels/.rels", rels)
            put("xl/workbook.xml", book)
            put("xl/_rels/workbook.xml.rels", bookRels)
            put("xl/worksheets/sheet1.xml", sb.toString())
        }
        return bos.toByteArray()
    }

    /** يحفظ الملف في مجلد التنزيلات. يرجع (الرابط، اسم الملف) أو null عند الفشل. */
    fun saveToDownloads(ctx: Context, rows: List<Row>): Pair<Uri, String>? {
        val name = "ValueReader_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".xlsx"
        val cv = ContentValues()
        cv.put(MediaStore.Downloads.DISPLAY_NAME, name)
        cv.put(MediaStore.Downloads.MIME_TYPE, MIME)
        cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return null
        val out = ctx.contentResolver.openOutputStream(uri) ?: return null
        out.use { it.write(build(rows)) }
        return Pair(uri, name)
    }
}
