package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import kotlin.math.floor

/**
 * Vertical-band spatial index for O(visible) stroke queries on an infinite vertical canvas.
 */
class SpatialStrokeIndex(
    private val bandHeightPx: Float = 512f
) {
    private val strokesById = LinkedHashMap<String, Stroke>()
    private val bands = HashMap<Int, LinkedHashSet<String>>()

    val size: Int
        get() = strokesById.size

    fun add(stroke: Stroke) {
        if (strokesById.containsKey(stroke.id)) {
            remove(stroke.id)
        }
        strokesById[stroke.id] = stroke
        val startBand = bandForY(stroke.minY)
        val endBand = bandForY(stroke.maxY)
        for (band in startBand..endBand) {
            bands.getOrPut(band) { LinkedHashSet() }.add(stroke.id)
        }
    }

    fun addAll(strokes: List<Stroke>) {
        for (i in strokes.indices) {
            add(strokes[i])
        }
    }

    fun remove(strokeId: String): Stroke? {
        val existing = strokesById.remove(strokeId) ?: return null
        val startBand = bandForY(existing.minY)
        val endBand = bandForY(existing.maxY)
        for (band in startBand..endBand) {
            val set = bands[band] ?: continue
            set.remove(strokeId)
            if (set.isEmpty()) {
                bands.remove(band)
            }
        }
        return existing
    }

    fun clear() {
        strokesById.clear()
        bands.clear()
    }

    fun getById(strokeId: String): Stroke? = strokesById[strokeId]

    fun queryRange(topY: Float, bottomY: Float): List<Stroke> {
        if (strokesById.isEmpty() || bottomY < topY) return emptyList()
        val startBand = bandForY(topY)
        val endBand = bandForY(bottomY)
        val seenIds = HashSet<String>()
        val result = ArrayList<Stroke>()
        for (band in startBand..endBand) {
            val ids = bands[band] ?: continue
            for (id in ids) {
                if (seenIds.add(id)) {
                    val stroke = strokesById[id]
                    if (stroke != null && stroke.maxY >= topY && stroke.minY <= bottomY) {
                        result.add(stroke)
                    }
                }
            }
        }
        result.sortBy { it.createdAt }
        return result
    }

    fun hitTest(x: Float, y: Float, radius: Float): List<Stroke> {
        val candidates = queryRange(y - radius, y + radius)
        if (candidates.isEmpty()) return emptyList()
        val hits = ArrayList<Stroke>()
        for (i in candidates.indices) {
            val stroke = candidates[i]
            if (x + radius < stroke.minX || x - radius > stroke.maxX) continue
            val effectiveRadius = radius + stroke.baseWidthPx * 0.5f
            if (strokeIntersectsCircle(stroke, x, y, effectiveRadius)) {
                hits.add(stroke)
            }
        }
        return hits
    }

    fun getMaxY(): Float {
        var maxY = 0f
        for (stroke in strokesById.values) {
            if (stroke.maxY > maxY) {
                maxY = stroke.maxY
            }
        }
        return maxY
    }

    fun allStrokes(): List<Stroke> {
        return strokesById.values.sortedBy { it.createdAt }
    }

    private fun bandForY(y: Float): Int {
        return floor((y / bandHeightPx).toDouble()).toInt()
    }

    private fun strokeIntersectsCircle(stroke: Stroke, cx: Float, cy: Float, radius: Float): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        val rSq = radius * radius
        if (pts.size == 1) {
            val dx = pts[0].x - cx
            val dy = pts[0].y - cy
            return dx * dx + dy * dy <= rSq
        }
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            if (StrokeGeometry.pointToSegmentDistanceSq(cx, cy, a.x, a.y, b.x, b.y) <= rSq) {
                return true
            }
        }
        return false
    }
}
