package com.example.autodraw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import kotlin.math.max

object ImageProcessor {
    private const val MAX_SIDE = 2000

    fun load(ctx: Context, uri: Uri): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val m = max(info.size.width, info.size.height)
                if (m > MAX_SIDE) decoder.setTargetSampleSize(m / MAX_SIDE + 1)
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val m = max(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = if (m > MAX_SIDE) m / MAX_SIDE + 1 else 1
            }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Stretches [bmp] to exactly fill [area] (screen coordinates), turns it into black/white,
     * and returns horizontal line segments [x1, y1, x2, y2] covering the dark pixels.
     */
    fun toSegments(bmp: Bitmap, area: RectF, step: Int): List<FloatArray> {
        val cols = max(1, (area.width() / step).toInt())
        val rows = max(1, (area.height() / step).toInt())
        val small = downscale(bmp, cols, rows)

        val px = IntArray(cols * rows)
        small.getPixels(px, 0, cols, 0, 0, cols, rows)

        val lum = IntArray(px.size)
        for (i in px.indices) {
            val c = px[i]
            val a = Color.alpha(c)
            val l = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)
            // transparent pixels count as white paper
            lum[i] = ((l * a + 255.0 * (255 - a)) / 255.0).toInt().coerceIn(0, 255)
        }
        val threshold = otsu(lum)

        val segments = ArrayList<FloatArray>()
        for (r in 0 until rows) {
            val y = area.top + (r + 0.5f) * step
            var x = 0
            var runStart = -1
            var runEnd = -1
            while (x < cols) {
                if (lum[r * cols + x] <= threshold) {
                    if (runStart == -1) {
                        runStart = x
                    } else if (x - runEnd > 2) {
                        // gap bigger than 1 cell: close previous run
                        segments.add(seg(area, step, runStart, runEnd, y))
                        runStart = x
                    }
                    runEnd = x
                }
                x++
            }
            if (runStart != -1) segments.add(seg(area, step, runStart, runEnd, y))
        }
        return segments
    }

    private fun seg(area: RectF, step: Int, c0: Int, c1: Int, y: Float): FloatArray {
        val x1 = area.left + (c0 + 0.5f) * step
        var x2 = area.left + (c1 + 0.5f) * step
        if (x2 - x1 < 1f) x2 = x1 + 1f
        return floatArrayOf(x1, y, x2, y)
    }

    private fun downscale(src: Bitmap, w: Int, h: Int): Bitmap {
        var cur = src
        while (cur.width / 2 >= w && cur.height / 2 >= h) {
            cur = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
        }
        return Bitmap.createScaledBitmap(cur, w, h, true)
    }

    private fun otsu(lum: IntArray): Int {
        val hist = IntArray(256)
        for (l in lum) hist[l]++
        val total = lum.size
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]
        var sumB = 0L
        var wB = 0
        var best = -1.0
        var thr = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val v = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (v > best) {
                best = v
                thr = t
            }
        }
        return thr
    }
}
