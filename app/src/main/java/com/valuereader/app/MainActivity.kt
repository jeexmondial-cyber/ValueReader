package com.valuereader.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var statusView: TextView
    private lateinit var listView: TextView
    private lateinit var preview1: ImageView
    private lateinit var preview2: ImageView
    private val fields = LinkedHashMap<String, EditText>()
    private val checks = LinkedHashMap<String, CheckBox>()

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sp = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(32, 48, 32, 32)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val names = mapOf(
            "top" to "أعلى %", "bottom" to "أسفل %", "left" to "يسار %", "right" to "يمين %",
            "tTop" to "أعلى %", "tBottom" to "أسفل %", "tLeft" to "يسار %", "tRight" to "يمين %"
        )

        fun label(t: String, size: Float = 14f) = TextView(this).apply { text = t; textSize = size }

        fun grid(keys: List<String>): LinearLayout {
            val g = LinearLayout(this)
            g.orientation = LinearLayout.HORIZONTAL
            for (key in keys) {
                val col = LinearLayout(this)
                col.orientation = LinearLayout.VERTICAL
                col.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                col.addView(label(names[key] ?: key, 12f))
                val et = EditText(this)
                et.inputType = InputType.TYPE_CLASS_NUMBER
                et.setText(Cfg.int(sp, key).toString())
                fields[key] = et
                col.addView(et)
                g.addView(col)
            }
            return g
        }

        fun check(key: String, text: String): CheckBox {
            val c = CheckBox(this)
            c.text = text
            c.isChecked = Cfg.bool(sp, key)
            checks[key] = c
            return c
        }

        fun btn(t: String, a: () -> Unit) = Button(this).apply { text = t; setOnClickListener { a() } }

        root.addView(label("قارئ القيم", 22f))
        root.addView(label("حدّدي المناطق بالنسبة المئوية من الشاشة. المعاينات أدناه تُظهر ما يقرؤه التطبيق."))
        root.addView(label("الشريط العلوي (آخر 4 قيم)", 16f))
        root.addView(grid(listOf("top", "bottom", "left", "right")))
        root.addView(check("newestLeft", "الشريط: القيمة الأحدث في اليسار"))
        root.addView(label("جدول الجولات الأخيرة (18 قيمة)", 16f))
        root.addView(check("tEnabled", "قراءة الجدول مفعّلة"))
        root.addView(grid(listOf("tTop", "tBottom", "tLeft", "tRight")))
        root.addView(check("tNewestLeft", "الجدول: القيمة الأحدث في اليسار (في الصف الأول)"))

        root.addView(btn("بدء") { start() })
        root.addView(btn("إيقاف") { stopService(Intent(this, CaptureService::class.java)); savePrefs() })
        root.addView(btn("تصدير إلى Excel") { exportExcel() })
        root.addView(btn("مسح السجل") { confirmClear() })

        statusView = label("", 13f)
        statusView.gravity = Gravity.START
        root.addView(statusView)
        preview1 = ImageView(this)
        preview1.adjustViewBounds = true
        root.addView(preview1)
        preview2 = ImageView(this)
        preview2.adjustViewBounds = true
        root.addView(preview2)
        root.addView(label("آخر القيم المسجّلة:", 14f))
        listView = label("", 13f)
        root.addView(listView)

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }

    private fun savePrefs() {
        val e = getSharedPreferences("cfg", MODE_PRIVATE).edit()
        for ((k, v) in fields) e.putInt(k, v.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: 0)
        for ((k, c) in checks) e.putBoolean(k, c.isChecked)
        e.apply()
    }

    private fun start() {
        savePrefs()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK && data != null) {
            val i = Intent(this, CaptureService::class.java)
            i.putExtra("code", resultCode)
            i.putExtra("data", data)
            startForegroundService(i)
        } else if (requestCode == 1) {
            Toast.makeText(this, "لم يُمنح إذن التقاط الشاشة", Toast.LENGTH_LONG).show()
        }
    }

        private fun exportExcel() {
        val rows = Store(this).rows
        if (rows.isEmpty()) {
            Toast.makeText(this, "لا توجد قيم بعد", Toast.LENGTH_SHORT).show()
            return
        }
        val res = Xlsx.saveToDownloads(this, rows)
        if (res == null) {
            Toast.makeText(this, "تعذّر إنشاء الملف", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "حُفظ في التنزيلات: " + res.second, Toast.LENGTH_LONG).show()
        val s = Intent(Intent.ACTION_SEND)
        s.type = Xlsx.MIME
        s.putExtra(Intent.EXTRA_STREAM, res.first)
        s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(s, "فتح / مشاركة ملف Excel"))
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage("سيُمسح كل السجل نهائياً. هل أنتِ متأكدة؟ (صدّري إلى Excel أولاً)")
            .setPositiveButton("مسح") { _, _ ->
                Store(this).clear()
                Toast.makeText(this, "تم المسح", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showImg(v: ImageView, name: String) {
        val f = File(filesDir, name)
        if (f.exists()) v.setImageBitmap(BitmapFactory.decodeFile(f.absolutePath))
    }

    private fun refresh() {
        val st = File(filesDir, "status.txt")
        statusView.text = if (st.exists()) st.readText() else "غير مشغّل"
        showImg(preview1, "last_crop.png")
        showImg(preview2, "last_crop2.png")
        val rows = Store(this).rows
        if (rows.isEmpty()) {
            listView.text = "لا توجد قيم بعد"
            return
        }
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        for (i in rows.indices.reversed()) {
            if (rows.size - i > 25) break
            sb.append(f.format(Date(rows[i].ts))).append("    ").append(rows[i].v).append('\n')
        }
        sb.append("\nالمجموع: ").append(rows.size)
        listView.text = sb.toString()
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(tick)
        savePrefs()
    }
}
