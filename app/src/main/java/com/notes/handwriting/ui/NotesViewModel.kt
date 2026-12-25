package com.notes.handwriting.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.notes.handwriting.data.local.NotebookRepository
import com.notes.handwriting.data.local.PreferencesRepository
import com.notes.handwriting.engine.HistoryManager
import com.notes.handwriting.engine.HistoryOperation
import com.notes.handwriting.model.ActiveTool
import com.notes.handwriting.model.EraserMode
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.UserPreferences
import com.notes.handwriting.ui.canvas.HandwritingView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class CanvasMutation {
    data class ReplaceStrokes(
        val id: Long = System.nanoTime(),
        val remove: List<Stroke>,
        val add: List<Stroke>,
        val overrideContentHeight: Float? = null,
        val overrideScrollY: Float? = null
    ) : CanvasMutation()

    data class ClearAll(val id: Long = System.nanoTime()) : CanvasMutation()
}

data class NotesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isLoaded: Boolean = false,
    val initialStrokes: List<Stroke> = emptyList(),
    val initialContentHeightPx: Float = 0f,
    val initialScrollOffsetY: Float = 0f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isTemporaryEraserActive: Boolean = false,
    val isToolbarTemporarilyExpanded: Boolean = false,
    val showEraseAllConfirmation: Boolean = false,
    val pendingMutation: CanvasMutation? = null
)

class NotesViewModel(
    private val notebookRepository: NotebookRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel(), HandwritingView.Listener {

    private val historyManager = HistoryManager(maxOperations = 150)

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var latestContentHeightPx: Float = 0f
    private var latestScrollOffsetY: Float = 0f

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            val snapshot = notebookRepository.loadNotebook(defaultHeightPx = 0f)
            latestContentHeightPx = snapshot.contentHeightPx
            latestScrollOffsetY = snapshot.scrollOffsetY
            _uiState.update {
                it.copy(
                    isLoaded = true,
                    initialStrokes = snapshot.strokes,
                    initialContentHeightPx = snapshot.contentHeightPx,
                    initialScrollOffsetY = snapshot.scrollOffsetY
                )
            }
        }
    }

    override fun onStrokeCommitted(stroke: Stroke, contentHeightPx: Float, scrollOffsetY: Float) {
        latestContentHeightPx = contentHeightPx
        latestScrollOffsetY = scrollOffsetY
        historyManager.push(HistoryOperation.AddStroke(stroke))
        updateHistoryFlags()
        notebookRepository.saveStrokeAsync(stroke, contentHeightPx, scrollOffsetY)
    }

    override fun onStrokesErased(removed: List<Stroke>, contentHeightPx: Float, scrollOffsetY: Float) {
        if (removed.isEmpty()) return
        latestContentHeightPx = contentHeightPx
        latestScrollOffsetY = scrollOffsetY
        historyManager.push(HistoryOperation.EraseStrokes(removed))
        updateHistoryFlags()
        notebookRepository.replaceStrokesAsync(
            deleteIds = removed.map { it.id },
            insertStrokes = emptyList(),
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    override fun onPartialEraseCommitted(
        removedOriginal: List<Stroke>,
        addedSplit: List<Stroke>,
        contentHeightPx: Float,
        scrollOffsetY: Float
    ) {
        if (removedOriginal.isEmpty()) return
        latestContentHeightPx = contentHeightPx
        latestScrollOffsetY = scrollOffsetY
        historyManager.push(HistoryOperation.PartialErase(removedOriginal, addedSplit))
        updateHistoryFlags()
        notebookRepository.replaceStrokesAsync(
            deleteIds = removedOriginal.map { it.id },
            insertStrokes = addedSplit,
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    override fun onScrollSettled(scrollOffsetY: Float, contentHeightPx: Float) {
        latestScrollOffsetY = scrollOffsetY
        latestContentHeightPx = contentHeightPx
        notebookRepository.saveViewportStateAsync(
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    override fun onTemporaryEraserChanged(active: Boolean) {
        _uiState.update { it.copy(isTemporaryEraserActive = active) }
    }

    override fun onCanvasTappedWhileUnpinned() {
        _uiState.update {
            if (!it.preferences.isToolbarPinned && it.isToolbarTemporarilyExpanded) {
                it.copy(isToolbarTemporarilyExpanded = false)
            } else {
                it
            }
        }
    }

    fun selectPencil() {
        viewModelScope.launch { preferencesRepository.setActiveTool(ActiveTool.PENCIL) }
    }

    fun selectEraser() {
        viewModelScope.launch { preferencesRepository.setActiveTool(ActiveTool.ERASER) }
    }

    fun selectPencilColor(colorArgb: Int, isCustom: Boolean = false) {
        viewModelScope.launch {
            preferencesRepository.setPencilColor(colorArgb, isCustom)
            preferencesRepository.setActiveTool(ActiveTool.PENCIL)
        }
    }

    fun selectPencilWidth(widthPx: Float) {
        viewModelScope.launch {
            preferencesRepository.setPencilWidth(widthPx)
            preferencesRepository.setActiveTool(ActiveTool.PENCIL)
        }
    }

    fun selectEraserMode(mode: EraserMode) {
        viewModelScope.launch {
            preferencesRepository.setEraserMode(mode)
            preferencesRepository.setActiveTool(ActiveTool.ERASER)
        }
    }

    fun selectEraserRadius(radiusPx: Float) {
        viewModelScope.launch {
            preferencesRepository.setEraserRadius(radiusPx)
            preferencesRepository.setActiveTool(ActiveTool.ERASER)
        }
    }

    fun toggleToolbarPin() {
        val currentPinned = _uiState.value.preferences.isToolbarPinned
        val nextPinned = !currentPinned
        viewModelScope.launch {
            preferencesRepository.setToolbarPinned(nextPinned)
        }
        _uiState.update {
            it.copy(isToolbarTemporarilyExpanded = !nextPinned && false)
        }
    }

    fun expandToolbarTemporarily() {
        _uiState.update { it.copy(isToolbarTemporarilyExpanded = true) }
    }

    fun undo() {
        val op = historyManager.popUndo() ?: return
        val mutation = when (op) {
            is HistoryOperation.AddStroke -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = listOf(op.stroke.id),
                    insertStrokes = emptyList(),
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = listOf(op.stroke), add = emptyList())
            }
            is HistoryOperation.EraseStrokes -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = emptyList(),
                    insertStrokes = op.removed,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = emptyList(), add = op.removed)
            }
            is HistoryOperation.PartialErase -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.added.map { it.id },
                    insertStrokes = op.removed,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = op.added, add = op.removed)
            }
            is HistoryOperation.EraseAll -> {
                latestContentHeightPx = op.previousContentHeightPx
                latestScrollOffsetY = op.previousScrollOffsetY
                notebookRepository.replaceStrokesAsync(
                    deleteIds = emptyList(),
                    insertStrokes = op.removed,
                    contentHeightPx = op.previousContentHeightPx,
                    scrollOffsetY = op.previousScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(
                    remove = emptyList(),
                    add = op.removed,
                    overrideContentHeight = op.previousContentHeightPx,
                    overrideScrollY = op.previousScrollOffsetY
                )
            }
        }
        _uiState.update {
            it.copy(
                canUndo = historyManager.canUndo,
                canRedo = historyManager.canRedo,
                pendingMutation = mutation
            )
        }
    }

    fun redo() {
        val op = historyManager.popRedo() ?: return
        val mutation = when (op) {
            is HistoryOperation.AddStroke -> {
                notebookRepository.saveStrokeAsync(op.stroke, latestContentHeightPx, latestScrollOffsetY)
                CanvasMutation.ReplaceStrokes(remove = emptyList(), add = listOf(op.stroke))
            }
            is HistoryOperation.EraseStrokes -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.removed.map { it.id },
                    insertStrokes = emptyList(),
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = op.removed, add = emptyList())
            }
            is HistoryOperation.PartialErase -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.removed.map { it.id },
                    insertStrokes = op.added,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = op.removed, add = op.added)
            }
            is HistoryOperation.EraseAll -> {
                latestScrollOffsetY = 0f
                notebookRepository.deleteAllStrokesAsync(contentHeightPx = 0f)
                CanvasMutation.ClearAll()
            }
        }
        _uiState.update {
            it.copy(
                canUndo = historyManager.canUndo,
                canRedo = historyManager.canRedo,
                pendingMutation = mutation
            )
        }
    }

    fun requestEraseAll() {
        _uiState.update { it.copy(showEraseAllConfirmation = true) }
    }

    fun dismissEraseAll() {
        _uiState.update { it.copy(showEraseAllConfirmation = false) }
    }

    fun confirmEraseAll(currentStrokes: List<Stroke>, contentHeightPx: Float, scrollOffsetY: Float) {
        if (currentStrokes.isNotEmpty()) {
            historyManager.push(
                HistoryOperation.EraseAll(
                    removed = currentStrokes,
                    previousContentHeightPx = contentHeightPx,
                    previousScrollOffsetY = scrollOffsetY
                )
            )
        }
        latestScrollOffsetY = 0f
        notebookRepository.deleteAllStrokesAsync(contentHeightPx = 0f)
        _uiState.update {
            it.copy(
                showEraseAllConfirmation = false,
                canUndo = historyManager.canUndo,
                canRedo = historyManager.canRedo,
                pendingMutation = CanvasMutation.ClearAll()
            )
        }
    }

    fun consumePendingMutation() {
        _uiState.update { it.copy(pendingMutation = null) }
    }

    fun persistViewportOnPause(scrollOffsetY: Float, contentHeightPx: Float) {
        latestScrollOffsetY = scrollOffsetY
        latestContentHeightPx = contentHeightPx
        notebookRepository.saveViewportStateAsync(
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    private fun updateHistoryFlags() {
        _uiState.update {
            it.copy(
                canUndo = historyManager.canUndo,
                canRedo = historyManager.canRedo
            )
        }
    }

    class Factory(
        private val notebookRepository: NotebookRepository,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotesViewModel(notebookRepository, preferencesRepository) as T
        }
    }
}
