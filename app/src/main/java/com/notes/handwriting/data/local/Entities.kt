package com.notes.handwriting.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.notes.handwriting.model.Stroke

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey
    val id: String = Stroke.DEFAULT_NOTEBOOK_ID,
    val contentHeightPx: Float,
    val scrollOffsetY: Float,
    val updatedAt: Long,
    val title: String = DEFAULT_NOTEBOOK_TITLE,
    val createdAt: Long = updatedAt
) {
    companion object {
        const val DEFAULT_NOTEBOOK_TITLE = "Quick Note"
    }
}

data class NotebookSummary(
    val id: String,
    val title: String,
    val contentHeightPx: Float,
    val scrollOffsetY: Float,
    val createdAt: Long,
    val updatedAt: Long,
    val strokeCount: Int
)

@Entity(
    tableName = "strokes",
    indices = [
        androidx.room.Index(value = ["notebookId", "minY", "maxY"]),
        androidx.room.Index(value = ["notebookId", "createdAt"])
    ]
)
data class StrokeEntity(
    @PrimaryKey
    val id: String,
    val notebookId: String,
    val colorArgb: Int,
    val baseWidthPx: Float,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val pointsBlob: ByteArray,
    val createdAt: Long
) {
    fun toDomain(): Stroke {
        return Stroke(
            id = id,
            notebookId = notebookId,
            points = StrokeBinaryCodec.decode(pointsBlob),
            colorArgb = colorArgb,
            baseWidthPx = baseWidthPx,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
            createdAt = createdAt
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StrokeEntity) return false
        return id == other.id &&
            notebookId == other.notebookId &&
            colorArgb == other.colorArgb &&
            baseWidthPx == other.baseWidthPx &&
            minX == other.minX &&
            minY == other.minY &&
            maxX == other.maxX &&
            maxY == other.maxY &&
            createdAt == other.createdAt &&
            pointsBlob.contentEquals(other.pointsBlob)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + notebookId.hashCode()
        result = 31 * result + colorArgb
        result = 31 * result + baseWidthPx.hashCode()
        result = 31 * result + minX.hashCode()
        result = 31 * result + minY.hashCode()
        result = 31 * result + maxX.hashCode()
        result = 31 * result + maxY.hashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + pointsBlob.contentHashCode()
        return result
    }

    companion object {
        fun fromDomain(stroke: Stroke): StrokeEntity {
            return StrokeEntity(
                id = stroke.id,
                notebookId = stroke.notebookId,
                colorArgb = stroke.colorArgb,
                baseWidthPx = stroke.baseWidthPx,
                minX = stroke.minX,
                minY = stroke.minY,
                maxX = stroke.maxX,
                maxY = stroke.maxY,
                pointsBlob = StrokeBinaryCodec.encode(stroke.points),
                createdAt = stroke.createdAt
            )
        }
    }
}
