package com.valuereader.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream

class CaptureService : Service() {

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private lateinit var tracker: Tracker
    private var running = false
    private var busy = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            try {
                capture()
            } catch (e: Exception) {
                busy = false
                tracker.status("خطأ: ${e.message}")
            }
            handler.postDelayed(this, 1500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        tracker = Tracker(this)
        startFg()
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        val code = intent?.getIntExtra("code", 0) ?: 0
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = mpm.getMediaProjection(code, data)
        projection = p
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, handler)
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        display = p.createVirtualDisplay(
            "vr", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
        )
        running = true
        tracker.status("بدأ الالتقاط…")
        handler.postDelayed(tick, 1000)
        return START_NOT_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("cap", "الالتقاط", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, "cap")
            .setContentTitle("قارئ القيم يعمل")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    private fun grab(): Bitmap? {
        val img = reader?.acquireLatestImage() ?: return null
        try {
            val pl = img.planes[0]
            val rowPad = pl.rowStride - pl.pixelStride * img.width
            val tmp = Bitmap.createBitmap(
                img.width + rowPad / pl.pixelStride, img.height, Bitmap.Config.ARGB_8888
            )
            tmp.copyPixelsFromBuffer(pl.buffer)
            val full = Bitmap.createBitmap(tmp, 0, 0, img.width, img.height)
            tmp.recycle()
            return full
        } finally {
            img.close()
        }
    }

    private fun capture() {
        if (busy) return
        val full = grab()
        if (full == null) {
            tracker.status("لا تصل صور من النظام بعد")
            return
        }
        tracker.frame()
        val sp = getSharedPreferences("cfg", MODE_PRIVATE)
        val crop = Imaging.cropPct(
            full,
            sp.getInt("top", 20), sp.getInt("bottom", 40),
            sp.getInt("left", 0), sp.getInt("right", 100)
        )
        full.recycle()
        val newestLeft = sp.getBoolean("newestLeft", true)
        val proc = Imaging.enhance(crop)
        try {
            FileOutputStream(File(filesDir, "last_crop.png")).use {
                proc.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (_: Exception) {
        }
        busy = true
        recognizer.process(InputImage.fromBitmap(proc, 0))
            .addOnSuccessListener { text ->
                try {
                    tracker.onReading(Parser.parse(text, newestLeft))
                } catch (e: Exception) {
                    tracker.status("خطأ في المعالجة: ${e.message}")
                }
            }
            .addOnFailureListener { tracker.status("فشل OCR: ${it.message}") }
            .addOnCompleteListener { busy = false }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection?.stop() } catch (_: Exception) {}
        try { File(filesDir, "status.txt").writeText("متوقف") } catch (_: Exception) {}
        super.onDestroy()
    }
}
