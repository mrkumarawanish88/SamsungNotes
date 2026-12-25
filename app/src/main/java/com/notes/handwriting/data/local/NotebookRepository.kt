package com.notes.handwriting.data.local

import android.util.Log
import com.notes.handwriting.model.Stroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class NotebookSnapshot(
    val notebookId: String,
    val contentHeightPx: Float,
    val scrollOffsetY: Float,
    val strokes: List<Stroke>
)

class NotebookRepository(
    private val dao: NotebookDao
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    suspend fun loadNotebook(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        defaultHeightPx: Float
    ): NotebookSnapshot = withContext(Dispatchers.IO) {
        val notebook = dao.getNotebook(notebookId)
        val strokes = dao.getAllStrokes(notebookId).map { it.toDomain() }
        NotebookSnapshot(
            notebookId = notebookId,
            contentHeightPx = notebook?.contentHeightPx ?: defaultHeightPx,
            scrollOffsetY = notebook?.scrollOffsetY ?: 0f,
            strokes = strokes
        )
    }

    fun saveStrokeAsync(stroke: Stroke, contentHeightPx: Float, scrollOffsetY: Float) {
        ioScope.launch {
            writeMutex.withLock {
                runCatching {
                    dao.insertStroke(StrokeEntity.fromDomain(stroke))
                    dao.upsertNotebook(
                        NotebookEntity(
                            id = stroke.notebookId,
                            contentHeightPx = contentHeightPx,
                            scrollOffsetY = scrollOffsetY,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }.onFailure { e ->
                    Log.e(TAG, "Failed to save stroke ${stroke.id}", e)
                }
            }
        }
    }

    fun replaceStrokesAsync(
        deleteIds: List<String>,
        insertStrokes: List<Stroke>,
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float,
        scrollOffsetY: Float
    ) {
        ioScope.launch {
            writeMutex.withLock {
                runCatching {
                    dao.replaceStrokes(
                        deleteIds = deleteIds,
                        insertStrokes = insertStrokes.map { StrokeEntity.fromDomain(it) }
                    )
                    dao.upsertNotebook(
                        NotebookEntity(
                            id = notebookId,
                            contentHeightPx = contentHeightPx,
                            scrollOffsetY = scrollOffsetY,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }.onFailure { e ->
                    Log.e(TAG, "Failed to replace strokes", e)
                }
            }
        }
    }

    fun deleteAllStrokesAsync(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float
    ) {
        ioScope.launch {
            writeMutex.withLock {
                runCatching {
                    dao.deleteAllStrokes(notebookId)
                    dao.upsertNotebook(
                        NotebookEntity(
                            id = notebookId,
                            contentHeightPx = contentHeightPx,
                            scrollOffsetY = 0f,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }.onFailure { e ->
                    Log.e(TAG, "Failed to delete all strokes", e)
                }
            }
        }
    }

    fun saveViewportStateAsync(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float,
        scrollOffsetY: Float
    ) {
        ioScope.launch {
            writeMutex.withLock {
                runCatching {
                    dao.upsertNotebook(
                        NotebookEntity(
                            id = notebookId,
                            contentHeightPx = contentHeightPx,
                            scrollOffsetY = scrollOffsetY,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }.onFailure { e ->
                    Log.e(TAG, "Failed to save viewport state", e)
                }
            }
        }
    }

    companion object {
        private const val TAG = "NotebookRepository"
    }
}
