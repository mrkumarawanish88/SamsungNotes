package com.notes.handwriting.data.local

import android.util.Log
import com.notes.handwriting.model.Stroke
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class NotebookSnapshot(
    val notebookId: String,
    val title: String = NotebookEntity.DEFAULT_NOTEBOOK_TITLE,
    val contentHeightPx: Float,
    val scrollOffsetY: Float,
    val strokes: List<Stroke>
)

class NotebookRepository(
    private val dao: NotebookDao
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    private val _persistenceErrors = MutableStateFlow<String?>(null)
    val persistenceErrors: StateFlow<String?> = _persistenceErrors.asStateFlow()

    init {
        ioScope.launch {
            for (operation in operations) operation()
        }
    }

    fun clearPersistenceError() {
        _persistenceErrors.value = null
    }

    private suspend fun <T> runOrdered(block: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        operations.send {
            result.completeWith(runCatching { block() })
        }
        return result.await()
    }

    suspend fun loadNotebook(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        defaultHeightPx: Float
    ): NotebookSnapshot = runOrdered {
        val now = System.currentTimeMillis()
        var notebook = dao.getNotebook(notebookId)
        if (notebook == null) {
            notebook = NotebookEntity(
                id = notebookId,
                contentHeightPx = defaultHeightPx,
                scrollOffsetY = 0f,
                updatedAt = now,
                title = NotebookEntity.DEFAULT_NOTEBOOK_TITLE,
                createdAt = now
            )
            dao.upsertNotebook(notebook)
        }
        val strokes = loadStrokesPaged(notebookId)
        NotebookSnapshot(
            notebookId = notebook.id,
            title = notebook.title,
            contentHeightPx = notebook.contentHeightPx,
            scrollOffsetY = notebook.scrollOffsetY,
            strokes = strokes
        )
    }

    private suspend fun loadStrokesPaged(notebookId: String): List<Stroke> {
        val all = ArrayList<Stroke>()
        var offset = 0
        while (true) {
            val page = dao.getStrokesPage(notebookId, STROKE_PAGE_SIZE, offset)
            if (page.isEmpty()) break
            for (i in page.indices) {
                all.add(page[i].toDomain())
            }
            if (page.size < STROKE_PAGE_SIZE) break
            offset += page.size
        }
        return all
    }

    suspend fun listNotebooks(): List<NotebookSummary> = runOrdered {
        dao.getNotebookSummaries()
    }

    suspend fun createNotebook(title: String? = null): NotebookEntity = runOrdered {
        val now = System.currentTimeMillis()
        val existingCount = dao.getNotebookSummaries().size
        val cleanTitle = title?.trim().takeUnless { it.isNullOrEmpty() }
            ?: "Note ${existingCount + 1}"
        val entity = NotebookEntity(
            id = UUID.randomUUID().toString(),
            contentHeightPx = 0f,
            scrollOffsetY = 0f,
            updatedAt = now,
            title = cleanTitle,
            createdAt = now
        )
        dao.upsertNotebook(entity)
        entity
    }

    suspend fun renameNotebook(notebookId: String, newTitle: String) = runOrdered {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            dao.updateNotebookTitle(notebookId, trimmed, System.currentTimeMillis())
        }
    }

    suspend fun deleteNotebook(notebookId: String) = runOrdered {
        dao.deleteNotebookAndStrokes(notebookId)
    }

    suspend fun flush() = runOrdered { }

    private fun enqueueWrite(block: suspend () -> Unit) {
        operations.trySend {
            try {
                block()
            } catch (error: Exception) {
                Log.e(TAG, "Notebook write failed", error)
                _persistenceErrors.value = error.message ?: "Failed to save notebook changes"
            }
        }.getOrThrow()
    }

    fun saveStrokeAsync(stroke: Stroke, contentHeightPx: Float, scrollOffsetY: Float) {
        replaceStrokesAsync(emptyList(), listOf(stroke), stroke.notebookId, contentHeightPx, scrollOffsetY)
    }

    fun replaceStrokesAsync(
        deleteIds: List<String>,
        insertStrokes: List<Stroke>,
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float,
        scrollOffsetY: Float
    ) {
        enqueueWrite {
            val notebook = NotebookEntity(notebookId, contentHeightPx, scrollOffsetY, System.currentTimeMillis())
            dao.saveEdit(notebook, deleteIds, insertStrokes.map { StrokeEntity.fromDomain(it) })
        }
    }

    fun deleteAllStrokesAsync(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float
    ) {
        enqueueWrite {
            dao.clearNotebook(NotebookEntity(notebookId, contentHeightPx, 0f, System.currentTimeMillis()))
        }
    }

    fun saveViewportStateAsync(
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
        contentHeightPx: Float,
        scrollOffsetY: Float
    ) {
        enqueueWrite {
            dao.upsertViewportPreservingMetadata(
                notebookId = notebookId,
                contentHeightPx = contentHeightPx,
                scrollOffsetY = scrollOffsetY,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    companion object {
        private const val TAG = "NotebookRepository"
        private const val STROKE_PAGE_SIZE = 500
    }
}
