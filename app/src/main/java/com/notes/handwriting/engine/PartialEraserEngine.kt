package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import java.util.UUID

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

        for (i in candidates.indices) {
            val stroke = candidates[i]
            val effectiveRadius = radius + stroke.baseWidthPx * 0.35f
            val rSq = effectiveRadius * effectiveRadius
            val pts = stroke.points
            if (pts.isEmpty()) continue

            var anyErased = false
            val survivingSegments = ArrayList<ArrayList<StrokePoint>>()
            var currentSegment = ArrayList<StrokePoint>()

            for (pIdx in pts.indices) {
                val p = pts[pIdx]
                val dx = p.x - cx
                val dy = p.y - cy
                val inside = (dx * dx + dy * dy) <= rSq

                if (inside) {
                    anyErased = true
                    if (currentSegment.isNotEmpty()) {
                        survivingSegments.add(currentSegment)
                        currentSegment = ArrayList()
                    }
                } else {
                    // Also check if segment from previous outside point crossed through the circle
                    if (currentSegment.isNotEmpty()) {
                        val prev = currentSegment.last()
                        if (StrokeGeometry.pointToSegmentDistanceSq(cx, cy, prev.x, prev.y, p.x, p.y) <= rSq) {
                            anyErased = true
                            survivingSegments.add(currentSegment)
                            currentSegment = ArrayList()
                        }
                    }
                    currentSegment.add(p)
                }
            }

            if (currentSegment.isNotEmpty()) {
                survivingSegments.add(currentSegment)
            }

            if (anyErased) {
                removed.add(stroke)
                for (segIdx in survivingSegments.indices) {
                    val seg = survivingSegments[segIdx]
                    if (seg.size >= 2 || (seg.size == 1 && pts.size == 1)) {
                        added.add(
                            Stroke.fromPoints(
                                id = UUID.randomUUID().toString(),
                                points = seg,
                                colorArgb = stroke.colorArgb,
                                baseWidthPx = stroke.baseWidthPx,
                                notebookId = stroke.notebookId,
                                createdAt = stroke.createdAt + segIdx
                            )
                        )
                    }
                }
            }
        }

        if (removed.isEmpty()) return null
        return PartialEraseResult(removedStrokes = removed, addedStrokes = added)
    }
}
