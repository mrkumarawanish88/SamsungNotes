package com.notes.handwriting

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.notes.handwriting.ui.CanvasMutation
import com.notes.handwriting.ui.NotesViewModel
import com.notes.handwriting.ui.canvas.HandwritingView
import com.notes.handwriting.ui.toolbar.CompactTopToolbar
import com.notes.handwriting.ui.toolbar.EraseAllConfirmationDialog

class MainActivity : ComponentActivity() {

    private val viewModel: NotesViewModel by viewModels {
        val app = application as NotesApplication
        NotesViewModel.Factory(app.notebookRepository, app.preferencesRepository)
    }

    private var handwritingViewRef: HandwritingView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        setContent {
            HandwritingAppScreen(
                viewModel = viewModel,
                onViewCreated = { handwritingViewRef = it }
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveFullscreen()
        }
    }

    override fun onPause() {
        super.onPause()
        handwritingViewRef?.let { view ->
            viewModel.persistViewportOnPause(
                scrollOffsetY = view.scrollOffsetY,
                contentHeightPx = view.contentHeightPx
            )
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
    }
}

@Composable
private fun HandwritingAppScreen(
    viewModel: NotesViewModel,
    onViewCreated: (HandwritingView) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var handwritingView by remember { mutableStateOf<HandwritingView?>(null) }
    var hasLoadedInitial by remember { mutableStateOf(false) }

    // Load initial notebook strokes once DB read completes and View is attached
    LaunchedEffect(uiState.isLoaded, handwritingView) {
        val view = handwritingView
        if (uiState.isLoaded && view != null && !hasLoadedInitial) {
            hasLoadedInitial = true
            view.loadNotebookState(
                strokes = uiState.initialStrokes,
                savedContentHeightPx = uiState.initialContentHeightPx,
                savedScrollOffsetY = uiState.initialScrollOffsetY
            )
        }
    }

    // Apply Undo / Redo / EraseAll mutations to HandwritingView
    LaunchedEffect(uiState.pendingMutation) {
        val mutation = uiState.pendingMutation ?: return@LaunchedEffect
        val view = handwritingView ?: return@LaunchedEffect
        when (mutation) {
            is CanvasMutation.ReplaceStrokes -> {
                view.applyExternalStrokesReplaced(
                    strokesToRemove = mutation.remove,
                    strokesToAdd = mutation.add,
                    overrideContentHeight = mutation.overrideContentHeight,
                    overrideScrollY = mutation.overrideScrollY
                )
            }
            is CanvasMutation.ClearAll -> {
                view.clearAllStrokes(resetScroll = true)
            }
        }
        viewModel.consumePendingMutation()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                HandwritingView(context).apply {
                    listener = viewModel
                    handwritingView = this
                    onViewCreated(this)
                }
            },
            update = { view ->
                val prefs = uiState.preferences
                view.updateToolConfig(
                    activeTool = prefs.activeTool,
                    pencilColorArgb = prefs.pencilColorArgb,
                    pencilWidthPx = prefs.pencilWidthPx,
                    eraserMode = prefs.eraserMode,
                    eraserRadiusPx = prefs.eraserRadiusPx
                )
            }
        )

        CompactTopToolbar(
            preferences = uiState.preferences,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            isTemporaryEraserActive = uiState.isTemporaryEraserActive,
            isTemporarilyExpanded = uiState.isToolbarTemporarilyExpanded,
            onSelectPencil = viewModel::selectPencil,
            onSelectColor = viewModel::selectPencilColor,
            onSelectPencilWidth = viewModel::selectPencilWidth,
            onSelectEraser = viewModel::selectEraser,
            onSelectEraserMode = viewModel::selectEraserMode,
            onSelectEraserRadius = viewModel::selectEraserRadius,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onRequestEraseAll = viewModel::requestEraseAll,
            onTogglePin = viewModel::toggleToolbarPin,
            onExpandTemporarily = viewModel::expandToolbarTemporarily,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (uiState.showEraseAllConfirmation) {
            EraseAllConfirmationDialog(
                onConfirm = {
                    val view = handwritingView
                    viewModel.confirmEraseAll(
                        currentStrokes = view?.currentStrokesSnapshot().orEmpty(),
                        contentHeightPx = view?.contentHeightPx ?: 0f,
                        scrollOffsetY = view?.scrollOffsetY ?: 0f
                    )
                },
                onDismiss = viewModel::dismissEraseAll
            )
        }
    }
}
