package com.valuereader.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

object Imaging {

    /** قص منطقة بالنسب المئوية من الصورة الكاملة */
    fun cropPct(src: Bitmap, top: Int, bottom: Int, left: Int, right: Int): Bitmap {
        val fw = src.width
        val fh = src.height
        val x0 = (fw * left / 100).coerceIn(0, fw - 20)
        val x1 = (fw * right / 100).coerceIn(x0 + 20, fw)
        val y0 = (fh * top / 100).coerceIn(0, fh - 20)
        val y1 = (fh * bottom / 100).coerceIn(y0 + 20, fh)
        val w = x1 - x0
        val h = y1 - y0
        if (x0 == 0 && y0 == 0 && w == fw && h == fh) {
            return src.copy(Bitmap.Config.ARGB_8888, false)
        }
        return Bitmap.createBitmap(src, x0, y0, w, h)
    }

    /** تكبير + تدرج رمادي + تباين لتحسين قراءة الأرقام */
    fun enhance(src: Bitmap): Bitmap {
        val scale = if (src.width < 1000) 2 else 1
        val big = if (scale > 1) {
            Bitmap.createScaledBitmap(src, src.width * scale, src.height * scale, true)
        } else {
            src
        }
        val out = Bitmap.createBitmap(big.width, big.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix()
        cm.setSaturation(0f)
        val c = 1.6f
        val t = (-0.5f * c + 0.5f) * 255f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint()
        paint.colorFilter = ColorMatrixColorFilter(cm)
        Canvas(out).drawBitmap(big, 0f, 0f, paint)
        return out
    }
}
