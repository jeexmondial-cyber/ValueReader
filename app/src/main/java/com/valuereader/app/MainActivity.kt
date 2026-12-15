package com.valuereader.app

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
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

class MainActivity : Activity() {

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var statusView: TextView
    private lateinit var listView: TextView
    private lateinit var preview: ImageView
    private val fields = LinkedHashMap<String, EditText>()
    private lateinit var newestLeft: CheckBox

    private val tick = object : Runnable {
        override fun run() { refresh(); ui.postDelayed(this, 1000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sp = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(32, 48, 32, 32)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL

        fun label(t: String, size: Float = 14f) = TextView(this).apply { text = t; textSize = size }
        root.addView(label("قارئ القيم", 22f))
        root.addView(label("حدّدي منطقة الأرقام من الشاشة بالنسبة المئوية، ثم اضغطي بدء. المعاينة أدناه تُظهر ما يقرؤه التطبيق."))

        val grid = LinearLayout(this); grid.orientation = LinearLayout.HORIZONTAL
        val defs = listOf("top" to "أعلى %" to 20, "bottom" to "أسفل %" to 40, "left" to "يسار %" to 0, "right" to "يمين %" to 100)
        for ((kv, def) in defs) {
            val (key, name) = kv
            val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
            col.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            col.addView(label(name, 12f))
            val et = EditText(this)
            et.inputType = InputType.TYPE_CLASS_NUMBER
            et.setText(sp.getInt(key, def).toString())
            fields[key] = et
            col.addView(et)
            grid.addView(col)
        }
        root.addView(grid)

        newestLeft = CheckBox(this)
        newestLeft.text = "القيمة الأحدث في اليسار (أو الأعلى)"
        newestLeft.isChecked = sp.getBoolean("newestLeft", true)
        root.addView(newestLeft)

        fun btn(t: String, a: () -> Unit) = Button(this).apply { text = t; setOnClickListener { a() } }
        root.addView(btn("بدء") { start() })
        root.addView(btn("إيقاف") { stopService(Intent(this, CaptureService::class.java)); savePrefs() })
        root.addView(btn("مشاركة / نسخ القيم (CSV)") { exportCsv() })
        root.addView(btn("مسح السجل") {
            File(filesDir, "values.csv").delete(); Toast.makeText(this, "تم المسح", Toast.LENGTH_SHORT).show()
        })

        statusView = label("", 13f); statusView.gravity = Gravity.START
        root.addView(statusView)
        preview = ImageView(this); preview.adjustViewBounds = true
        root.addView(preview)
        root.addView(label("آخر القيم المسجّلة:", 14f))
        listView = label("", 13f)
        root.addView(listView)

        val sv = ScrollView(this); sv.addView(root)
        setContentView(sv)

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
    }

    private fun savePrefs() {
        val e = getSharedPreferences("cfg", MODE_PRIVATE).edit()
        for ((k, v) in fields) e.putInt(k, v.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: 0)
        e.putBoolean("newestLeft", newestLeft.isChecked)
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

    private fun csvText(): String {
        val f = File(filesDir, "values.csv")
        return if (f.exists()) f.readText() else ""
    }

    private fun exportCsv() {
        val t = csvText()
        if (t.isEmpty()) { Toast.makeText(this, "لا توجد قيم بعد", Toast.LENGTH_SHORT).show(); return }
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("values", t))
        val s = Intent(Intent.ACTION_SEND)
        s.type = "text/plain"
        s.putExtra(Intent.EXTRA_TEXT, t)
        startActivity(Intent.createChooser(s, "مشاركة القيم"))
    }

    private fun refresh() {
        val st = File(filesDir, "status.txt")
        statusView.text = if (st.exists()) st.readText() else "غير مشغّل"
        val img = File(filesDir, "last_crop.png")
        if (img.exists()) preview.setImageBitmap(BitmapFactory.decodeFile(img.absolutePath))
        val lines = csvText().lines().filter { it.isNotBlank() }.drop(1)
        listView.text = lines.takeLast(25).reversed().joinToString("\n") +
            if (lines.isNotEmpty()) "\n\nالمجموع: ${lines.size}" else "لا توجد قيم بعد"
    }

    override fun onResume() { super.onResume(); ui.post(tick) }
    override fun onPause() { super.onPause(); ui.removeCallbacks(tick); savePrefs() }
}
