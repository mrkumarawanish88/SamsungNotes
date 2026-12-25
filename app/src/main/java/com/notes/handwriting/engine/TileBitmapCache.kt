package com.notes.handwriting.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.LruCache
import com.notes.handwriting.model.Stroke
import kotlin.math.floor

/**
 * Banded offscreen bitmap cache for committed strokes.
 * Keeps memory bounded (max ~8 screen-width bands) even for arbitrarily tall notebooks.
 */
class TileBitmapCache(
    private val bandHeightPx: Int = 1024,
    maxCachedBands: Int = 8
) {
    private var widthPx: Int = 0
    private val cache = object : LruCache<Int, Bitmap>(maxCachedBands) {
        override fun entryRemoved(
            evicted: Boolean,
            key: Int,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (evicted && newValue == null && !oldValue.isRecycled) {
                oldValue.recycle()
            }
        }
    }

    fun configureWidth(newWidthPx: Int) {
        if (newWidthPx > 0 && newWidthPx != widthPx) {
            widthPx = newWidthPx
            invalidateAll()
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

        val bitmap = Bitmap.createBitmap(widthPx, bandHeightPx, Bitmap.Config.ARGB_8888)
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

    fun invalidateRange(minY: Float, maxY: Float) {
        val startBand = floor((minY / bandHeightPx).toDouble()).toInt()
        val endBand = floor((maxY / bandHeightPx).toDouble()).toInt()
        for (band in startBand..endBand) {
            val removed = cache.remove(band)
            if (removed != null && !removed.isRecycled) {
                removed.recycle()
            }
        }
    }

    fun invalidateAll() {
        val snapshot = cache.snapshot()
        cache.evictAll()
        for (bmp in snapshot.values) {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun bandForY(y: Float): Int = floor((y / bandHeightPx).toDouble()).toInt()

    fun bandHeight(): Int = bandHeightPx
}
