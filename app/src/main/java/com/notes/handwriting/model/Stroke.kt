package com.notes.handwriting.model

data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val tilt: Float = 0f
)

data class Stroke(
    val id: String,
    val notebookId: String = DEFAULT_NOTEBOOK_ID,
    val points: List<StrokePoint>,
    val colorArgb: Int,
    val baseWidthPx: Float,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEFAULT_NOTEBOOK_ID = "default"

        fun fromPoints(
            id: String,
            points: List<StrokePoint>,
            colorArgb: Int,
            baseWidthPx: Float,
            notebookId: String = DEFAULT_NOTEBOOK_ID,
            createdAt: Long = System.currentTimeMillis()
        ): Stroke {
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (i in points.indices) {
                val p = points[i]
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            if (points.isEmpty()) {
                minX = 0f; minY = 0f; maxX = 0f; maxY = 0f
            }
            val pad = baseWidthPx * 1.5f
            return Stroke(
                id = id,
                notebookId = notebookId,
                points = points,
                colorArgb = colorArgb,
                baseWidthPx = baseWidthPx,
                minX = minX - pad,
                minY = minY - pad,
                maxX = maxX + pad,
                maxY = maxY + pad,
                createdAt = createdAt
            )
        }
    }
}
