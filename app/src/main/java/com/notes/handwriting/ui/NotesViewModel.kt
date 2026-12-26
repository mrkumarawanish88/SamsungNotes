package com.notes.handwriting.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.notes.handwriting.billing.BillingUiStatus
import com.notes.handwriting.billing.EntitlementState
import com.notes.handwriting.billing.PlayBillingManager
import com.notes.handwriting.billing.TrialEntitlementEvaluator
import com.notes.handwriting.data.local.NotebookEntity
import com.notes.handwriting.data.local.NotebookRepository
import com.notes.handwriting.data.local.NotebookSnapshot
import com.notes.handwriting.data.local.NotebookSummary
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
        val remove: List<Stroke>,
        val add: List<Stroke>,
        val overrideContentHeight: Float? = null,
        val overrideScrollY: Float? = null
    ) : CanvasMutation()

    object ClearAll : CanvasMutation()
}

data class NotesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val activeNotebookId: String = Stroke.DEFAULT_NOTEBOOK_ID,
    val activeNotebookTitle: String = NotebookEntity.DEFAULT_NOTEBOOK_TITLE,
    val notebooks: List<NotebookSummary> = emptyList(),
    val showNotebooksDialog: Boolean = false,
    val showPencilColorBar: Boolean = false,
    val showEraserActionBar: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isTemporaryEraserActive: Boolean = false,
    val isToolbarTemporarilyExpanded: Boolean = false,
    val showEraseAllConfirmation: Boolean = false,
    val entitlementState: EntitlementState = EntitlementState.TrialActive(TrialEntitlementEvaluator.TRIAL_DAYS),
    val billingStatus: BillingUiStatus = BillingUiStatus(),
    val showUnlockDialog: Boolean = false,
    val persistenceError: String? = null
)

class NotesViewModel(
    private val notebookRepository: NotebookRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playBillingManager: PlayBillingManager,
    private val firstInstallTimeMs: Long
) : ViewModel(), HandwritingView.Listener {

    private val historyManager = HistoryManager(maxOperations = 150)

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var activeNotebookId: String = Stroke.DEFAULT_NOTEBOOK_ID
    private var latestContentHeightPx: Float = 0f
    private var latestScrollOffsetY: Float = 0f
    private var hasAutoPromptedExpiredTrial: Boolean = false

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            notebookRepository.persistenceErrors.collect { error ->
                _uiState.update { it.copy(persistenceError = error) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.entitlementFlow.collect { ent ->
                val state = TrialEntitlementEvaluator.evaluate(
                    isLifetimeUnlocked = ent.isLifetimeUnlocked,
                    trialStartMs = ent.trialStartMs,
                    lastSeenWallTimeMs = ent.lastSeenWallTimeMs,
                    nowMs = System.currentTimeMillis()
                )
                val shouldAutoPrompt = state is EntitlementState.TrialExpired && !hasAutoPromptedExpiredTrial
                if (shouldAutoPrompt) {
                    hasAutoPromptedExpiredTrial = true
                }
                _uiState.update {
                    it.copy(
                        entitlementState = state,
                        showUnlockDialog = when {
                            state is EntitlementState.Unlocked -> false
                            shouldAutoPrompt -> true
                            else -> it.showUnlockDialog
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            playBillingManager.status.collect { billing ->
                _uiState.update {
                    it.copy(
                        billingStatus = billing,
                        entitlementState = if (billing.isUnlocked) EntitlementState.Unlocked else it.entitlementState,
                        showUnlockDialog = if (billing.isUnlocked) false else it.showUnlockDialog
                    )
                }
            }
        }
        playBillingManager.startConnection()
        onAppResumed()
    }

    fun onAppResumed() {
        viewModelScope.launch {
            preferencesRepository.initializeOrUpdateTrialClock(
                installTimeMs = firstInstallTimeMs,
                nowMs = System.currentTimeMillis()
            )
        }
        playBillingManager.refreshPurchases(showRestoreFeedback = false)
    }

    fun openUnlockDialog() {
        playBillingManager.clearStatusMessage()
        _uiState.update {
            it.copy(
                showUnlockDialog = true,
                showNotebooksDialog = false,
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
    }

    fun dismissUnlockDialog() {
        playBillingManager.clearStatusMessage()
        _uiState.update { it.copy(showUnlockDialog = false) }
    }

    fun restorePurchases() {
        playBillingManager.refreshPurchases(showRestoreFeedback = true)
    }

    override fun onReadOnlyWriteAttempted() {
        openUnlockDialog()
    }

    suspend fun loadCanvas(): NotebookSnapshot {
        val savedId = preferencesRepository.getActiveNotebookId()
        val existing = notebookRepository.listNotebooks()
        val targetId = when {
            existing.any { it.id == savedId } -> savedId
            existing.isNotEmpty() -> existing.first().id
            else -> savedId
        }
        if (targetId != savedId) {
            preferencesRepository.setActiveNotebookId(targetId)
        }
        val snapshot = notebookRepository.loadNotebook(notebookId = targetId, defaultHeightPx = 0f)
        applyLoadedSnapshotMetadata(snapshot)
        refreshNotebookSummaries()
        return snapshot
    }

    private fun applyLoadedSnapshotMetadata(snapshot: NotebookSnapshot) {
        activeNotebookId = snapshot.notebookId
        latestContentHeightPx = snapshot.contentHeightPx
        latestScrollOffsetY = snapshot.scrollOffsetY
        historyManager.clear()
        _uiState.update {
            it.copy(
                activeNotebookId = snapshot.notebookId,
                activeNotebookTitle = snapshot.title,
                canUndo = false,
                canRedo = false
            )
        }
    }

    private suspend fun refreshNotebookSummaries() {
        val summaries = notebookRepository.listNotebooks()
        val activeTitle = summaries.firstOrNull { it.id == activeNotebookId }?.title
            ?: _uiState.value.activeNotebookTitle
        _uiState.update {
            it.copy(
                notebooks = summaries,
                activeNotebookTitle = activeTitle
            )
        }
    }

    fun openNotebooksDialog() {
        _uiState.update {
            it.copy(
                showNotebooksDialog = true,
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch {
            refreshNotebookSummaries()
        }
    }

    fun dismissNotebooksDialog() {
        _uiState.update { it.copy(showNotebooksDialog = false) }
    }

    fun dismissInlineToolBars() {
        _uiState.update {
            if (it.showPencilColorBar || it.showEraserActionBar) {
                it.copy(showPencilColorBar = false, showEraserActionBar = false)
            } else {
                it
            }
        }
    }

    fun dismissPersistenceError() {
        notebookRepository.clearPersistenceError()
    }

    suspend fun switchNotebook(
        targetNotebookId: String,
        currentScrollOffsetY: Float,
        currentContentHeightPx: Float
    ): NotebookSnapshot? {
        _uiState.update { it.copy(showNotebooksDialog = false) }
        if (targetNotebookId == activeNotebookId) return null

        notebookRepository.saveViewportStateAsync(
            notebookId = activeNotebookId,
            contentHeightPx = currentContentHeightPx,
            scrollOffsetY = currentScrollOffsetY
        )
        preferencesRepository.setActiveNotebookId(targetNotebookId)
        val snapshot = notebookRepository.loadNotebook(notebookId = targetNotebookId, defaultHeightPx = 0f)
        applyLoadedSnapshotMetadata(snapshot)
        refreshNotebookSummaries()
        return snapshot
    }

    suspend fun createNewNotebook(
        title: String? = null,
        currentScrollOffsetY: Float,
        currentContentHeightPx: Float
    ): NotebookSnapshot? {
        if (!_uiState.value.entitlementState.canEdit) {
            openUnlockDialog()
            return null
        }
        _uiState.update { it.copy(showNotebooksDialog = false) }
        notebookRepository.saveViewportStateAsync(
            notebookId = activeNotebookId,
            contentHeightPx = currentContentHeightPx,
            scrollOffsetY = currentScrollOffsetY
        )
        val created = notebookRepository.createNotebook(title)
        preferencesRepository.setActiveNotebookId(created.id)
        val snapshot = NotebookSnapshot(
            notebookId = created.id,
            title = created.title,
            contentHeightPx = created.contentHeightPx,
            scrollOffsetY = created.scrollOffsetY,
            strokes = emptyList()
        )
        applyLoadedSnapshotMetadata(snapshot)
        refreshNotebookSummaries()
        return snapshot
    }

    fun renameNotebook(notebookId: String, newTitle: String) {
        viewModelScope.launch {
            notebookRepository.renameNotebook(notebookId, newTitle)
            refreshNotebookSummaries()
        }
    }

    suspend fun deleteNotebook(notebookId: String): NotebookSnapshot? {
        notebookRepository.deleteNotebook(notebookId)
        val remaining = notebookRepository.listNotebooks()
        if (notebookId != activeNotebookId) {
            _uiState.update { it.copy(notebooks = remaining) }
            return null
        }

        val nextSnapshot = if (remaining.isNotEmpty()) {
            val nextId = remaining.first().id
            preferencesRepository.setActiveNotebookId(nextId)
            notebookRepository.loadNotebook(notebookId = nextId, defaultHeightPx = 0f)
        } else {
            val created = notebookRepository.createNotebook(NotebookEntity.DEFAULT_NOTEBOOK_TITLE)
            preferencesRepository.setActiveNotebookId(created.id)
            NotebookSnapshot(
                notebookId = created.id,
                title = created.title,
                contentHeightPx = created.contentHeightPx,
                scrollOffsetY = created.scrollOffsetY,
                strokes = emptyList()
            )
        }
        applyLoadedSnapshotMetadata(nextSnapshot)
        refreshNotebookSummaries()
        return nextSnapshot
    }

    override fun onStrokeCommitted(stroke: Stroke, contentHeightPx: Float, scrollOffsetY: Float) {
        latestContentHeightPx = contentHeightPx
        latestScrollOffsetY = scrollOffsetY
        val scopedStroke = if (stroke.notebookId == activeNotebookId) {
            stroke
        } else {
            stroke.copy(notebookId = activeNotebookId)
        }
        historyManager.push(HistoryOperation.AddStroke(scopedStroke))
        updateHistoryFlags()
        notebookRepository.saveStrokeAsync(scopedStroke, contentHeightPx, scrollOffsetY)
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
            notebookId = activeNotebookId,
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
            notebookId = activeNotebookId,
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    override fun onScrollSettled(scrollOffsetY: Float, contentHeightPx: Float) {
        latestScrollOffsetY = scrollOffsetY
        latestContentHeightPx = contentHeightPx
        notebookRepository.saveViewportStateAsync(
            notebookId = activeNotebookId,
            contentHeightPx = contentHeightPx,
            scrollOffsetY = scrollOffsetY
        )
    }

    override fun onTemporaryEraserChanged(active: Boolean) {
        _uiState.update { it.copy(isTemporaryEraserActive = active) }
    }

    override fun onCanvasTappedWhileUnpinned() {
        _uiState.update {
            val shouldCollapseToolbar = !it.preferences.isToolbarPinned && it.isToolbarTemporarilyExpanded
            val shouldCloseBars = it.showPencilColorBar || it.showEraserActionBar
            if (shouldCollapseToolbar || shouldCloseBars) {
                it.copy(
                    isToolbarTemporarilyExpanded = if (shouldCollapseToolbar) false else it.isToolbarTemporarilyExpanded,
                    showPencilColorBar = false,
                    showEraserActionBar = false
                )
            } else {
                it
            }
        }
    }

    fun selectPencil() {
        _uiState.update {
            val wasPencil = it.preferences.activeTool == ActiveTool.PENCIL
            val nextShowColorBar = if (wasPencil) !it.showPencilColorBar else true
            it.copy(
                preferences = it.preferences.copy(activeTool = ActiveTool.PENCIL),
                showPencilColorBar = nextShowColorBar,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch { preferencesRepository.setActiveTool(ActiveTool.PENCIL) }
    }

    fun selectEraser() {
        _uiState.update {
            val wasEraser = it.preferences.activeTool == ActiveTool.ERASER
            val nextShowEraserBar = if (wasEraser) !it.showEraserActionBar else true
            it.copy(
                preferences = it.preferences.copy(activeTool = ActiveTool.ERASER),
                showPencilColorBar = false,
                showEraserActionBar = nextShowEraserBar
            )
        }
        viewModelScope.launch { preferencesRepository.setActiveTool(ActiveTool.ERASER) }
    }

    fun selectPencilColor(colorArgb: Int, isCustom: Boolean = false) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    pencilColorArgb = colorArgb,
                    customColorArgb = if (isCustom) colorArgb else it.preferences.customColorArgb,
                    activeTool = ActiveTool.PENCIL
                ),
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch {
            preferencesRepository.setPencilColor(colorArgb, isCustom)
            preferencesRepository.setActiveTool(ActiveTool.PENCIL)
        }
    }

    fun selectPencilWidth(widthPx: Float) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    pencilWidthPx = widthPx,
                    activeTool = ActiveTool.PENCIL
                ),
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch {
            preferencesRepository.setPencilWidth(widthPx)
            preferencesRepository.setActiveTool(ActiveTool.PENCIL)
        }
    }

    fun selectEraserMode(mode: EraserMode) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(eraserMode = mode),
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch {
            preferencesRepository.setEraserMode(mode)
        }
    }

    fun selectEraserRadius(radiusPx: Float) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(eraserRadiusPx = radiusPx),
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
        viewModelScope.launch {
            preferencesRepository.setEraserRadius(radiusPx)
        }
    }

    fun toggleToolbarPin() {
        val currentPinned = _uiState.value.preferences.isToolbarPinned
        val nextPinned = !currentPinned
        viewModelScope.launch {
            preferencesRepository.setToolbarPinned(nextPinned)
        }
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(isToolbarPinned = nextPinned),
                isToolbarTemporarilyExpanded = false,
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
    }

    fun expandToolbarTemporarily() {
        _uiState.update { it.copy(isToolbarTemporarilyExpanded = true) }
    }

    fun undo(): CanvasMutation? {
        val op = historyManager.popUndo() ?: return null
        val mutation = when (op) {
            is HistoryOperation.AddStroke -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = listOf(op.stroke.id),
                    insertStrokes = emptyList(),
                    notebookId = activeNotebookId,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = listOf(op.stroke), add = emptyList())
            }
            is HistoryOperation.EraseStrokes -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = emptyList(),
                    insertStrokes = op.removed,
                    notebookId = activeNotebookId,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = emptyList(), add = op.removed)
            }
            is HistoryOperation.PartialErase -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.added.map { it.id },
                    insertStrokes = op.removed,
                    notebookId = activeNotebookId,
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
                    notebookId = activeNotebookId,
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
        updateHistoryFlags()
        return mutation
    }

    fun redo(): CanvasMutation? {
        val op = historyManager.popRedo() ?: return null
        val mutation = when (op) {
            is HistoryOperation.AddStroke -> {
                notebookRepository.saveStrokeAsync(op.stroke, latestContentHeightPx, latestScrollOffsetY)
                CanvasMutation.ReplaceStrokes(remove = emptyList(), add = listOf(op.stroke))
            }
            is HistoryOperation.EraseStrokes -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.removed.map { it.id },
                    insertStrokes = emptyList(),
                    notebookId = activeNotebookId,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = op.removed, add = emptyList())
            }
            is HistoryOperation.PartialErase -> {
                notebookRepository.replaceStrokesAsync(
                    deleteIds = op.removed.map { it.id },
                    insertStrokes = op.added,
                    notebookId = activeNotebookId,
                    contentHeightPx = latestContentHeightPx,
                    scrollOffsetY = latestScrollOffsetY
                )
                CanvasMutation.ReplaceStrokes(remove = op.removed, add = op.added)
            }
            is HistoryOperation.EraseAll -> {
                latestScrollOffsetY = 0f
                notebookRepository.deleteAllStrokesAsync(
                    notebookId = activeNotebookId,
                    contentHeightPx = 0f
                )
                CanvasMutation.ClearAll
            }
        }
        updateHistoryFlags()
        return mutation
    }

    fun requestEraseAll() {
        _uiState.update {
            it.copy(
                showEraseAllConfirmation = true,
                showPencilColorBar = false,
                showEraserActionBar = false
            )
        }
    }

    fun dismissEraseAll() {
        _uiState.update { it.copy(showEraseAllConfirmation = false) }
    }

    fun confirmEraseAll() {
        // Complete reset as a fresh notebook while preserving the notebook's existing title
        historyManager.clear()
        latestContentHeightPx = 0f
        latestScrollOffsetY = 0f
        notebookRepository.deleteAllStrokesAsync(
            notebookId = activeNotebookId,
            contentHeightPx = 0f
        )
        viewModelScope.launch {
            preferencesRepository.setActiveTool(ActiveTool.PENCIL)
            refreshNotebookSummaries()
        }
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(activeTool = ActiveTool.PENCIL),
                showEraseAllConfirmation = false,
                showPencilColorBar = false,
                showEraserActionBar = false,
                canUndo = false,
                canRedo = false
            )
        }
    }

    fun persistViewportOnPause(scrollOffsetY: Float, contentHeightPx: Float) {
        latestScrollOffsetY = scrollOffsetY
        latestContentHeightPx = contentHeightPx
        notebookRepository.saveViewportStateAsync(
            notebookId = activeNotebookId,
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
        private val preferencesRepository: PreferencesRepository,
        private val playBillingManager: PlayBillingManager,
        private val firstInstallTimeMs: Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotesViewModel(
                notebookRepository = notebookRepository,
                preferencesRepository = preferencesRepository,
                playBillingManager = playBillingManager,
                firstInstallTimeMs = firstInstallTimeMs
            ) as T
        }
    }
}
