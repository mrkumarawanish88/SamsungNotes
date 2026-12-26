package com.notes.handwriting.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks WHERE id = :notebookId LIMIT 1")
    suspend fun getNotebook(notebookId: String): NotebookEntity?

    @Query(
        """
        SELECT n.id, n.title, n.contentHeightPx, n.scrollOffsetY, n.createdAt, n.updatedAt,
               (SELECT COUNT(*) FROM strokes s WHERE s.notebookId = n.id) AS strokeCount
        FROM notebooks n
        ORDER BY n.updatedAt DESC
        """
    )
    suspend fun getNotebookSummaries(): List<NotebookSummary>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotebook(notebook: NotebookEntity)

    @Query(
        """
        UPDATE notebooks
        SET contentHeightPx = :contentHeightPx,
            scrollOffsetY = :scrollOffsetY,
            updatedAt = :updatedAt
        WHERE id = :notebookId
        """
    )
    suspend fun updateNotebookViewport(
        notebookId: String,
        contentHeightPx: Float,
        scrollOffsetY: Float,
        updatedAt: Long
    ): Int

    @Query("UPDATE notebooks SET title = :title, updatedAt = :updatedAt WHERE id = :notebookId")
    suspend fun updateNotebookTitle(notebookId: String, title: String, updatedAt: Long)

    @Query("DELETE FROM notebooks WHERE id = :notebookId")
    suspend fun deleteNotebookById(notebookId: String)

    @Query("SELECT * FROM strokes WHERE notebookId = :notebookId ORDER BY createdAt ASC")
    suspend fun getAllStrokes(notebookId: String): List<StrokeEntity>

    @Query(
        """
        SELECT * FROM strokes
        WHERE notebookId = :notebookId
        ORDER BY createdAt ASC, id ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getStrokesPage(notebookId: String, limit: Int, offset: Int): List<StrokeEntity>

    @Query(
        """
        SELECT * FROM strokes
        WHERE notebookId = :notebookId AND maxY >= :topY AND minY <= :bottomY
        ORDER BY createdAt ASC
        """
    )
    suspend fun getStrokesInRange(notebookId: String, topY: Float, bottomY: Float): List<StrokeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStroke(stroke: StrokeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStrokes(strokes: List<StrokeEntity>)

    @Query("DELETE FROM strokes WHERE id IN (:strokeIds)")
    suspend fun deleteStrokesByIds(strokeIds: List<String>)

    @Query("DELETE FROM strokes WHERE notebookId = :notebookId")
    suspend fun deleteAllStrokes(notebookId: String)

    @Transaction
    suspend fun replaceStrokes(deleteIds: List<String>, insertStrokes: List<StrokeEntity>) {
        if (deleteIds.isNotEmpty()) {
            deleteIds.chunked(900).forEach { deleteStrokesByIds(it) }
        }
        if (insertStrokes.isNotEmpty()) {
            insertStrokes(insertStrokes)
        }
    }

    @Transaction
    suspend fun upsertViewportPreservingMetadata(
        notebookId: String,
        contentHeightPx: Float,
        scrollOffsetY: Float,
        updatedAt: Long
    ) {
        val updatedRows = updateNotebookViewport(notebookId, contentHeightPx, scrollOffsetY, updatedAt)
        if (updatedRows == 0) {
            upsertNotebook(
                NotebookEntity(
                    id = notebookId,
                    contentHeightPx = contentHeightPx,
                    scrollOffsetY = scrollOffsetY,
                    updatedAt = updatedAt,
                    title = NotebookEntity.DEFAULT_NOTEBOOK_TITLE,
                    createdAt = updatedAt
                )
            )
        }
    }

    @Transaction
    suspend fun saveEdit(notebook: NotebookEntity, deleted: List<String>, added: List<StrokeEntity>) {
        replaceStrokes(deleted, added)
        upsertViewportPreservingMetadata(
            notebookId = notebook.id,
            contentHeightPx = notebook.contentHeightPx,
            scrollOffsetY = notebook.scrollOffsetY,
            updatedAt = notebook.updatedAt
        )
    }

    @Transaction
    suspend fun clearNotebook(notebook: NotebookEntity) {
        deleteAllStrokes(notebook.id)
        upsertViewportPreservingMetadata(
            notebookId = notebook.id,
            contentHeightPx = notebook.contentHeightPx,
            scrollOffsetY = notebook.scrollOffsetY,
            updatedAt = notebook.updatedAt
        )
    }

    @Transaction
    suspend fun deleteNotebookAndStrokes(notebookId: String) {
        deleteAllStrokes(notebookId)
        deleteNotebookById(notebookId)
    }
}
