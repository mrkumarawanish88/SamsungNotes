package com.notes.handwriting.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.LruCache
import kotlin.math.floor

/**
 * Banded offscreen bitmap cache for committed strokes.
 * Keeps memory bounded (max ~8 screen-width bands) even for arbitrarily tall notebooks,
 * and avoids unsafe Bitmap.recycle() calls while reusing evicted band bitmaps via a small pool.
 */
class TileBitmapCache(
    private val bandHeightPx: Int = 1024,
    private val maxCachedBands: Int = 8
) {
    private var widthPx: Int = 0
    private val reusablePool = ArrayDeque<Bitmap>()
    private val cache = object : LruCache<Int, Bitmap>(maxCachedBands) {
        override fun entryRemoved(
            evicted: Boolean,
            key: Int,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (newValue == null && !oldValue.isRecycled &&
                oldValue.width == widthPx && oldValue.height == bandHeightPx &&
                reusablePool.size < maxCachedBands
            ) {
                reusablePool.addLast(oldValue)
            }
        }
    }

    fun configureWidth(newWidthPx: Int) {
        if (newWidthPx > 0 && newWidthPx != widthPx) {
            widthPx = newWidthPx
            cache.evictAll()
            reusablePool.clear()
        }
    }

    fun getOrRenderBand(
        bandIndex: Int,
        spatialIndex: SpatialStrokeIndex,
        renderer: StrokeRenderer
    ): Bitmap? {
        if (widthPx <= 0) return null
        val existing = cache.get(bandIndex)
        if (existing != null && !existing.isRecycled) {
            return existing
        }

        val bitmap = acquireBitmap()
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val bandTopY = bandIndex * bandHeightPx.toFloat()
        val bandBottomY = bandTopY + bandHeightPx.toFloat()
        val strokes = spatialIndex.queryRange(bandTopY, bandBottomY)
        for (i in strokes.indices) {
            renderer.drawStroke(canvas, strokes[i], offsetY = bandTopY)
        }

        cache.put(bandIndex, bitmap)
        return bitmap
    }

    private fun acquireBitmap(): Bitmap {
        while (reusablePool.isNotEmpty()) {
            val candidate = reusablePool.removeFirst()
            if (!candidate.isRecycled && candidate.width == widthPx && candidate.height == bandHeightPx) {
                return candidate
            }
        }
        return Bitmap.createBitmap(widthPx, bandHeightPx, Bitmap.Config.ARGB_8888)
    }

    fun invalidateRange(minY: Float, maxY: Float) {
        val startBand = floor((minY / bandHeightPx).toDouble()).toInt()
        val endBand = floor((maxY / bandHeightPx).toDouble()).toInt()
        for (band in startBand..endBand) {
            cache.remove(band)
        }
    }

    fun invalidateAll() {
        cache.evictAll()
    }

    fun clearAll() {
        cache.evictAll()
        reusablePool.clear()
    }

    fun bandForY(y: Float): Int = floor((y / bandHeightPx).toDouble()).toInt()

    fun bandHeight(): Int = bandHeightPx
}
