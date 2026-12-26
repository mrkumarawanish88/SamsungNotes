package com.notes.handwriting

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.notes.handwriting.ui.CanvasMutation
import com.notes.handwriting.ui.NotesViewModel
import com.notes.handwriting.ui.canvas.HandwritingView
import com.notes.handwriting.ui.toolbar.CompactTopToolbar
import com.notes.handwriting.ui.toolbar.EraseAllConfirmationDialog
import com.notes.handwriting.ui.toolbar.NotebooksPickerDialog
import com.notes.handwriting.ui.toolbar.UnlockFullVersionDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: NotesViewModel by viewModels {
        val app = application as NotesApplication
        val installTimeMs = runCatching {
            packageManager.getPackageInfo(packageName, 0).firstInstallTime
        }.getOrDefault(0L)
        NotesViewModel.Factory(
            notebookRepository = app.notebookRepository,
            preferencesRepository = app.preferencesRepository,
            playBillingManager = app.playBillingManager,
            firstInstallTimeMs = installTimeMs
        )
    }

    private var handwritingViewRef: HandwritingView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        setContent {
            val app = application as NotesApplication
            HandwritingAppScreen(
                viewModel = viewModel,
                onViewCreated = { handwritingViewRef = it },
                onLaunchUnlockPurchase = {
                    app.playBillingManager.launchUnlockPurchase(this@MainActivity)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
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
            view.commitActiveStrokeIfAny()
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
    onViewCreated: (HandwritingView) -> Unit,
    onLaunchUnlockPurchase: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var handwritingView by remember { mutableStateOf<HandwritingView?>(null) }
    var hasLoadedInitial by remember { mutableStateOf(false) }
    var hasLayout by remember { mutableStateOf(false) }

    LaunchedEffect(handwritingView, hasLayout) {
        val view = handwritingView ?: return@LaunchedEffect
        if (!hasLayout || hasLoadedInitial) return@LaunchedEffect
        withContext(Dispatchers.Main.immediate) {
            val snapshot = viewModel.loadCanvas()
            view.loadNotebookState(
                strokes = snapshot.strokes,
                savedContentHeightPx = snapshot.contentHeightPx,
                savedScrollOffsetY = snapshot.scrollOffsetY,
                notebookId = snapshot.notebookId
            )
            view.listener = viewModel
            view.visibility = View.VISIBLE
            hasLoadedInitial = true
            onViewCreated(view)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { hasLayout = it.height > 0 },
            factory = { context ->
                HandwritingView(context).apply {
                    visibility = View.INVISIBLE
                    handwritingView = this
                }
            },
            update = { view ->
                val prefs = uiState.preferences
                view.isReadOnly = !uiState.entitlementState.canEdit
                view.updateToolConfig(
                    activeTool = prefs.activeTool,
                    pencilColorArgb = prefs.pencilColorArgb,
                    pencilWidthPx = prefs.pencilWidthPx,
                    eraserMode = prefs.eraserMode,
                    eraserRadiusPx = prefs.eraserRadiusPx
                )
            }
        )

        if (!hasLoadedInitial) return@Box

        CompactTopToolbar(
            preferences = uiState.preferences,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            isTemporaryEraserActive = uiState.isTemporaryEraserActive,
            isTemporarilyExpanded = uiState.isToolbarTemporarilyExpanded,
            showPencilColorBar = uiState.showPencilColorBar,
            showEraserActionBar = uiState.showEraserActionBar,
            onOpenNotebooks = viewModel::openNotebooksDialog,
            onSelectPencil = viewModel::selectPencil,
            onSelectColor = viewModel::selectPencilColor,
            onDismissInlineBars = viewModel::dismissInlineToolBars,
            onSelectPencilWidth = viewModel::selectPencilWidth,
            onSelectEraser = viewModel::selectEraser,
            onSelectEraserMode = viewModel::selectEraserMode,
            onSelectEraserRadius = viewModel::selectEraserRadius,
            onUndo = { handwritingView?.applyMutation(viewModel.undo()) },
            onRedo = { handwritingView?.applyMutation(viewModel.redo()) },
            onRequestEraseAll = viewModel::requestEraseAll,
            onTogglePin = viewModel::toggleToolbarPin,
            onExpandTemporarily = viewModel::expandToolbarTemporarily,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (uiState.showNotebooksDialog) {
            NotebooksPickerDialog(
                notebooks = uiState.notebooks,
                activeNotebookId = uiState.activeNotebookId,
                entitlementState = uiState.entitlementState,
                formattedPrice = uiState.billingStatus.formattedPrice,
                onSelectNotebook = { targetId ->
                    val view = handwritingView ?: return@NotebooksPickerDialog
                    view.commitActiveStrokeIfAny()
                    coroutineScope.launch {
                        val snapshot = viewModel.switchNotebook(
                            targetNotebookId = targetId,
                            currentScrollOffsetY = view.scrollOffsetY,
                            currentContentHeightPx = view.contentHeightPx
                        )
                        if (snapshot != null) {
                            view.loadNotebookState(
                                strokes = snapshot.strokes,
                                savedContentHeightPx = snapshot.contentHeightPx,
                                savedScrollOffsetY = snapshot.scrollOffsetY,
                                notebookId = snapshot.notebookId
                            )
                        }
                    }
                },
                onCreateNotebook = { title ->
                    val view = handwritingView ?: return@NotebooksPickerDialog
                    view.commitActiveStrokeIfAny()
                    coroutineScope.launch {
                        val snapshot = viewModel.createNewNotebook(
                            title = title,
                            currentScrollOffsetY = view.scrollOffsetY,
                            currentContentHeightPx = view.contentHeightPx
                        )
                        if (snapshot != null) {
                            view.loadNotebookState(
                                strokes = snapshot.strokes,
                                savedContentHeightPx = snapshot.contentHeightPx,
                                savedScrollOffsetY = snapshot.scrollOffsetY,
                                notebookId = snapshot.notebookId
                            )
                        }
                    }
                },
                onRenameNotebook = viewModel::renameNotebook,
                onDeleteNotebook = { targetId ->
                    val view = handwritingView ?: return@NotebooksPickerDialog
                    view.commitActiveStrokeIfAny()
                    coroutineScope.launch {
                        val replacement = viewModel.deleteNotebook(targetId)
                        if (replacement != null) {
                            view.loadNotebookState(
                                strokes = replacement.strokes,
                                savedContentHeightPx = replacement.contentHeightPx,
                                savedScrollOffsetY = replacement.scrollOffsetY,
                                notebookId = replacement.notebookId
                            )
                        }
                    }
                },
                onOpenUnlock = viewModel::openUnlockDialog,
                onDismiss = viewModel::dismissNotebooksDialog
            )
        }

        if (uiState.showUnlockDialog) {
            UnlockFullVersionDialog(
                entitlementState = uiState.entitlementState,
                billingStatus = uiState.billingStatus,
                onPurchaseUnlock = onLaunchUnlockPurchase,
                onRestorePurchase = viewModel::restorePurchases,
                onDismiss = viewModel::dismissUnlockDialog
            )
        }

        if (uiState.showEraseAllConfirmation) {
            EraseAllConfirmationDialog(
                notebookTitle = uiState.activeNotebookTitle,
                onConfirm = {
                    val view = handwritingView
                    view?.commitActiveStrokeIfAny()
                    viewModel.confirmEraseAll()
                    view?.clearAllStrokes(resetScroll = true)
                },
                onDismiss = viewModel::dismissEraseAll
            )
        }

        val errorMsg = uiState.persistenceError
        if (errorMsg != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xE6D93025),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Save failed: $errorMsg",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = viewModel::dismissPersistenceError) {
                        Text("Dismiss", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun HandwritingView.applyMutation(mutation: CanvasMutation?) {
    when (mutation) {
        is CanvasMutation.ReplaceStrokes -> applyExternalStrokesReplaced(
            mutation.remove, mutation.add, mutation.overrideContentHeight, mutation.overrideScrollY
        )
        CanvasMutation.ClearAll -> clearAllStrokes(resetScroll = true)
        null -> Unit
    }
}
