package com.notes.handwriting.engine

import com.notes.handwriting.model.StrokePoint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object StrokeGeometry {

    fun pointToSegmentDistanceSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6f) {
            val ex = px - ax
            val ey = py - ay
            return ex * ex + ey * ey
        }
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * dx
        val projY = ay + t * dy
        val distX = px - projX
        val distY = py - projY
        return distX * distX + distY * distY
    }

    /**
     * Smooths and densifies a raw stroke point sequence without introducing lag.
     * Uses light exponential filtering + linear/midpoint interpolation for fast movements.
     */
    fun smoothAndInterpolate(rawPoints: List<StrokePoint>, maxStepPx: Float = 4.0f): List<StrokePoint> {
        if (rawPoints.size <= 2) return rawPoints.toList()

        // Step 1: Light 3-point weighted smoothing preserving endpoints
        val smoothed = ArrayList<StrokePoint>(rawPoints.size)
        smoothed.add(rawPoints.first())
        for (i in 1 until rawPoints.size - 1) {
            val prev = rawPoints[i - 1]
            val curr = rawPoints[i]
            val next = rawPoints[i + 1]
            smoothed.add(
                StrokePoint(
                    x = prev.x * 0.2f + curr.x * 0.6f + next.x * 0.2f,
                    y = prev.y * 0.2f + curr.y * 0.6f + next.y * 0.2f,
                    pressure = prev.pressure * 0.2f + curr.pressure * 0.6f + next.pressure * 0.2f,
                    tilt = curr.tilt
                )
            )
        }
        smoothed.add(rawPoints.last())

        // Step 2: Subdivide long segments from fast S Pen motion so pressure/width remains seamless
        val result = ArrayList<StrokePoint>(smoothed.size * 2)
        result.add(smoothed[0])
        for (i in 0 until smoothed.size - 1) {
            val a = smoothed[i]
            val b = smoothed[i + 1]
            val dist = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
            if (dist > maxStepPx) {
                val steps = min(24, max(2, (dist / maxStepPx).toInt()))
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    result.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * t,
                            y = a.y + (b.y - a.y) * t,
                            pressure = a.pressure + (b.pressure - a.pressure) * t,
                            tilt = a.tilt + (b.tilt - a.tilt) * t
                        )
                    )
                }
            }
            result.add(b)
        }
        return result
    }
}
