package com.notes.handwriting.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import kotlin.math.hypot

/**
 * Zero-allocation-hot-path pressure-sensitive stroke renderer using native Android Canvas.
 */
class StrokeRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        isDither = false
    }
    private val quadPath = Path()

    fun drawStroke(canvas: Canvas, stroke: Stroke, offsetY: Float = 0f) {
        drawPoints(canvas, stroke.points, stroke.colorArgb, stroke.baseWidthPx, offsetY)
    }

    fun drawPoints(
        canvas: Canvas,
        points: List<StrokePoint>,
        colorArgb: Int,
        baseWidthPx: Float,
        offsetY: Float = 0f
    ) {
        if (points.isEmpty()) return
        fillPaint.color = colorArgb

        if (points.size == 1) {
            val p = points[0]
            val r = radiusFor(p.pressure, p.tilt, baseWidthPx)
            canvas.drawCircle(p.x, p.y - offsetY, r, fillPaint)
            return
        }

        var prev = points[0]
        var prevR = radiusFor(prev.pressure, prev.tilt, baseWidthPx)
        canvas.drawCircle(prev.x, prev.y - offsetY, prevR, fillPaint)

        for (i in 1 until points.size) {
            val curr = points[i]
            val currR = radiusFor(curr.pressure, curr.tilt, baseWidthPx)
            drawTaperedSegment(
                canvas = canvas,
                x0 = prev.x,
                y0 = prev.y - offsetY,
                r0 = prevR,
                x1 = curr.x,
                y1 = curr.y - offsetY,
                r1 = currR
            )
            prev = curr
            prevR = currR
        }
    }

    private fun drawTaperedSegment(
        canvas: Canvas,
        x0: Float,
        y0: Float,
        r0: Float,
        x1: Float,
        y1: Float,
        r1: Float
    ) {
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist < 0.01f) {
            canvas.drawCircle(x1, y1, r1, fillPaint)
            return
        }

        val nx = -dy / dist
        val ny = dx / dist

        quadPath.rewind()
        quadPath.moveTo(x0 + nx * r0, y0 + ny * r0)
        quadPath.lineTo(x1 + nx * r1, y1 + ny * r1)
        quadPath.lineTo(x1 - nx * r1, y1 - ny * r1)
        quadPath.lineTo(x0 - nx * r0, y0 - ny * r0)
        quadPath.close()

        canvas.drawPath(quadPath, fillPaint)
        canvas.drawCircle(x1, y1, r1, fillPaint)
    }

    companion object {
        fun radiusFor(pressure: Float, tilt: Float, baseWidthPx: Float): Float {
            val p = pressure.coerceIn(0.05f, 1.15f)
            // Subtle natural response to pressure; slight widening at high tilt
            val tiltFactor = 1f + (tilt.coerceIn(0f, 1.2f) * 0.12f)
            val width = baseWidthPx * (0.35f + 0.90f * p) * tiltFactor
            return (width * 0.5f).coerceAtLeast(0.6f)
        }
    }
}
