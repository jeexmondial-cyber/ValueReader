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
