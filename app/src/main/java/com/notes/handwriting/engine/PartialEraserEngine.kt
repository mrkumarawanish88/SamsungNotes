package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import java.util.UUID
import kotlin.math.sqrt

data class PartialEraseResult(
    val removedStrokes: List<Stroke>,
    val addedStrokes: List<Stroke>
)

/**
 * Geometric partial eraser that splits vector strokes along an eraser circle
 * instead of painting white ink over them.
 */
object PartialEraserEngine {

    fun erase(
        candidates: List<Stroke>,
        cx: Float,
        cy: Float,
        radius: Float
    ): PartialEraseResult? {
        if (candidates.isEmpty()) return null
        val removed = ArrayList<Stroke>()
        val added = ArrayList<Stroke>()

        for (stroke in candidates) {
            val radiusWithInk = (radius + stroke.baseWidthPx * 0.35f).toDouble()
            val fragments = clipStroke(stroke.points, cx.toDouble(), cy.toDouble(), radiusWithInk) ?: continue
            removed.add(stroke)
            for (fragment in fragments) {
                added.add(Stroke.fromPoints(
                    id = UUID.randomUUID().toString(),
                    points = fragment,
                    colorArgb = stroke.colorArgb,
                    baseWidthPx = stroke.baseWidthPx,
                    notebookId = stroke.notebookId,
                    createdAt = stroke.createdAt
                ))
            }
        }

        return if (removed.isEmpty()) null else PartialEraseResult(removed, added)
    }

    /** Returns null on a miss and an empty list when the whole stroke is erased. */
    private fun clipStroke(
        points: List<StrokePoint>, cx: Double, cy: Double, radius: Double
    ): List<List<StrokePoint>>? {
        if (points.isEmpty()) return null
        val first = points.first()
        val radiusSq = radius * radius
        val firstX = first.x - cx
        val firstY = first.y - cy
        val startsInside = firstX * firstX + firstY * firstY < radiusSq
        val fragments = ArrayList<List<StrokePoint>>()
        var current = ArrayList<StrokePoint>()
        var hit = startsInside
        if (!startsInside) current.add(first)

        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val dx = b.x.toDouble() - a.x
            val dy = b.y.toDouble() - a.y
            val lengthSq = dx * dx + dy * dy
            if (lengthSq == 0.0) {
                if (current.isNotEmpty()) current.add(b)
                continue
            }

            // Project the circle center onto the line, then clip its chord to this segment.
            val x = cx - a.x
            val y = cy - a.y
            val cross = x * dy - y * dx
            val chordRadiusSq = radiusSq - cross * cross / lengthSq
            val centerT = (x * dx + y * dy) / lengthSq
            val halfChordT = sqrt(chordRadiusSq.coerceAtLeast(0.0) / lengthSq)
            val enter = (centerT - halfChordT).coerceAtLeast(0.0)
            val exit = (centerT + halfChordT).coerceAtMost(1.0)
            if (chordRadiusSq <= 0.0 || enter >= exit) {
                if (current.isEmpty()) current.add(a)
                current.add(b)
                continue
            }

            hit = true
            if (enter > 0.0) {
                if (current.isEmpty()) current.add(a)
                current.add(interpolate(a, b, enter))
            }
            if (current.isNotEmpty()) fragments.add(current)
            current = ArrayList()
            if (exit < 1.0) {
                current.add(interpolate(a, b, exit))
                current.add(b)
            }
        }

        if (!hit) return null
        if (current.isNotEmpty()) fragments.add(current)
        return fragments
    }

    private fun interpolate(a: StrokePoint, b: StrokePoint, t: Double): StrokePoint {
        fun mix(start: Float, end: Float) = (start + t * (end.toDouble() - start)).toFloat()
        return StrokePoint(mix(a.x, b.x), mix(a.y, b.y), mix(a.pressure, b.pressure), mix(a.tilt, b.tilt))
    }
}
