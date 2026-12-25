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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotebook(notebook: NotebookEntity)

    @Query("SELECT * FROM strokes WHERE notebookId = :notebookId ORDER BY createdAt ASC")
    suspend fun getAllStrokes(notebookId: String): List<StrokeEntity>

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
            deleteStrokesByIds(deleteIds)
        }
        if (insertStrokes.isNotEmpty()) {
            insertStrokes(insertStrokes)
        }
    }
}
