package com.notes.handwriting.ui.toolbar

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notes.handwriting.billing.BillingUiStatus
import com.notes.handwriting.billing.EntitlementState
import com.notes.handwriting.data.local.NotebookSummary
import com.notes.handwriting.model.ActiveTool
import com.notes.handwriting.model.EraserMode
import com.notes.handwriting.model.EraserThicknessPreset
import com.notes.handwriting.model.PencilColorPreset
import com.notes.handwriting.model.PencilThicknessPreset
import com.notes.handwriting.model.UserPreferences
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CompactTopToolbar(
    preferences: UserPreferences,
    canUndo: Boolean,
    canRedo: Boolean,
    isTemporaryEraserActive: Boolean,
    isTemporarilyExpanded: Boolean,
    showPencilColorBar: Boolean,
    showEraserActionBar: Boolean,
    onOpenNotebooks: () -> Unit,
    onSelectPencil: () -> Unit,
    onSelectColor: (Int, Boolean) -> Unit,
    onDismissInlineBars: () -> Unit,
    onSelectPencilWidth: (Float) -> Unit,
    onSelectEraser: () -> Unit,
    onSelectEraserMode: (EraserMode) -> Unit,
    onSelectEraserRadius: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRequestEraseAll: () -> Unit,
    onTogglePin: () -> Unit,
    onExpandTemporarily: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isExpanded = preferences.isToolbarPinned || isTemporarilyExpanded
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { 108.dp.roundToPx() }

    var showPencilWidthMenu by remember { mutableStateOf(false) }
    var showEraserSettingsMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it }
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // 8 tools * 36.dp + 7 * 2.dp gaps + 24.dp outer/inner padding = 326.dp
                val isScrollable = maxWidth < 326.dp

                Surface(
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .height(44.dp)
                        .testTag("compact_top_toolbar"),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xF5FFFFFF),
                    shadowElevation = 4.dp,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        // Left scroll arrow (only shown if screen is narrow enough to need horizontal scroll)
                        if (isScrollable) {
                            ToolbarIconButton(
                                icon = Icons.Rounded.ChevronLeft,
                                contentDescription = "Scroll tools left",
                                selected = false,
                                enabled = scrollState.value > 0,
                                onClick = {
                                    coroutineScope.launch {
                                        scrollState.animateScrollTo((scrollState.value - scrollStepPx).coerceAtLeast(0))
                                    }
                                }
                            )
                        }

                    // Scrollable tools row
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .horizontalScroll(scrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 0. Notebooks switcher (open existing / create new)
                        ToolbarIconButton(
                            icon = Icons.Rounded.FolderOpen,
                            contentDescription = "Notebooks",
                            selected = false,
                            onClick = onOpenNotebooks,
                            testTag = "tool_notebooks"
                        )

                        // 1. Pencil (includes active ink color dot; tapping opens non-blocking color strip)
                        val isPencilSelected = preferences.activeTool == ActiveTool.PENCIL && !isTemporaryEraserActive
                        Box(contentAlignment = Alignment.Center) {
                            ToolbarIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = "Pencil",
                                selected = isPencilSelected,
                                onClick = onSelectPencil,
                                testTag = "tool_pencil"
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 6.dp, bottom = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(preferences.pencilColorArgb))
                                    .border(1.dp, Color.White, CircleShape)
                            )
                        }

                        // 2. Eraser (right next to Pencil; tapping activates Eraser & opens non-blocking Erase all option)
                        ToolbarIconButton(
                            icon = Icons.Rounded.AutoFixNormal,
                            contentDescription = "Eraser",
                            selected = preferences.activeTool == ActiveTool.ERASER || isTemporaryEraserActive,
                            onClick = onSelectEraser,
                            testTag = "tool_eraser"
                        )

                        // 3. Undo
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo",
                            selected = false,
                            enabled = canUndo,
                            onClick = {
                                onDismissInlineBars()
                                onUndo()
                            },
                            testTag = "tool_undo"
                        )

                        // 4. Redo
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo",
                            selected = false,
                            enabled = canRedo,
                            onClick = {
                                onDismissInlineBars()
                                onRedo()
                            },
                            testTag = "tool_redo"
                        )

                        // 5. Pencil thickness selector
                        Box {
                            ToolbarIconButton(
                                icon = Icons.Rounded.LineWeight,
                                contentDescription = "Pencil thickness",
                                selected = false,
                                onClick = {
                                    onDismissInlineBars()
                                    showPencilWidthMenu = true
                                },
                                testTag = "tool_pencil_thickness"
                            )
                            PencilThicknessPopover(
                                expanded = showPencilWidthMenu,
                                currentWidthPx = preferences.pencilWidthPx,
                                onSelectWidth = onSelectPencilWidth,
                                onDismiss = { showPencilWidthMenu = false }
                            )
                        }

                        // 6. Eraser settings (Radius presets & slider + Stroke/Partial eraser mode)
                        Box {
                            ToolbarIconButton(
                                icon = if (preferences.eraserMode == EraserMode.PARTIAL) {
                                    Icons.Rounded.ContentCut
                                } else {
                                    Icons.Rounded.Tune
                                },
                                contentDescription = "Eraser settings",
                                selected = false,
                                onClick = {
                                    onDismissInlineBars()
                                    showEraserSettingsMenu = true
                                },
                                testTag = "tool_eraser_mode"
                            )
                            EraserSettingsPopover(
                                expanded = showEraserSettingsMenu,
                                currentMode = preferences.eraserMode,
                                currentRadiusPx = preferences.eraserRadiusPx,
                                onSelectMode = {
                                    onSelectEraserMode(it)
                                    showEraserSettingsMenu = false
                                },
                                onSelectRadius = onSelectEraserRadius,
                                onDismiss = { showEraserSettingsMenu = false }
                            )
                        }

                        // 7. Pin / Unpin
                        ToolbarIconButton(
                            icon = Icons.Rounded.PushPin,
                            contentDescription = if (preferences.isToolbarPinned) "Unpin toolbar" else "Pin toolbar",
                            selected = preferences.isToolbarPinned,
                            iconRotation = if (preferences.isToolbarPinned) 0f else 45f,
                            onClick = onTogglePin,
                            testTag = "tool_pin"
                        )
                    }

                    // Right scroll arrow (only shown if screen is narrow enough to need horizontal scroll)
                    if (isScrollable) {
                        ToolbarIconButton(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "Scroll tools right",
                            selected = false,
                            enabled = scrollState.value < scrollState.maxValue,
                            onClick = {
                                coroutineScope.launch {
                                    scrollState.animateScrollTo(
                                        (scrollState.value + scrollStepPx).coerceAtMost(scrollState.maxValue)
                                    )
                                }
                            }
                        )
                    }
                }
            }
            }
        }

        // Non-blocking inline pencil color strip: lets user pick a color or immediately start writing
        AnimatedVisibility(
            visible = isExpanded && showPencilColorBar && !isTemporaryEraserActive,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 }
        ) {
            PencilColorStrip(
                selectedColorArgb = preferences.pencilColorArgb,
                customColorArgb = preferences.customColorArgb,
                onSelectColor = onSelectColor
            )
        }

        // Non-blocking inline eraser action bar: lets user tap Erase all or immediately start erasing
        AnimatedVisibility(
            visible = isExpanded && showEraserActionBar && !isTemporaryEraserActive,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 }
        ) {
            EraserActionStrip(onRequestEraseAll = onRequestEraseAll)
        }

        // Collapsed expandable arrow when unpinned
        if (!isExpanded) {
            Surface(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onExpandTemporarily)
                    .testTag("toolbar_expand_arrow"),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xEBFFFFFF),
                shadowElevation = 3.dp
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand toolbar",
                    tint = Color(0xFF333333),
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .size(20.dp)
                )
            }
        }

        // Subtle temporary S Pen side-button eraser indicator
        AnimatedVisibility(
            visible = isTemporaryEraserActive,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                modifier = Modifier.padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xDD222222)
            ) {
                Text(
                    text = if (preferences.eraserMode == EraserMode.STROKE) {
                        "Stroke Eraser • S Pen"
                    } else {
                        "Partial Eraser • S Pen"
                    },
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val bgColor = if (selected) Color(0x1F1A73E8) else Color.Transparent
    val tint = when {
        !enabled -> Color(0x44000000)
        selected -> Color(0xFF1A73E8)
        else -> Color(0xFF222222)
    }

    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bgColor)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(20.dp)
                .rotate(iconRotation)
        )
    }
}

@Composable
private fun PencilColorStrip(
    selectedColorArgb: Int,
    customColorArgb: Int,
    onSelectColor: (Int, Boolean) -> Unit
) {
    var showCustomPicker by remember { mutableStateOf(false) }
    val initialHsv = remember(customColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(customColorArgb, it) }
    }
    var hue by remember(customColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(customColorArgb) { mutableFloatStateOf(initialHsv[1].coerceAtLeast(0.5f)) }
    var value by remember(customColorArgb) { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.5f)) }

    Surface(
        modifier = Modifier
            .padding(top = 2.dp, start = 12.dp, end = 12.dp)
            .testTag("pencil_color_bar"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xF8FFFFFF),
        shadowElevation = 4.dp,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PencilColorPreset.entries.forEach { preset ->
                    val isSelected = selectedColorArgb == preset.argb
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(preset.argb))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF1A73E8) else Color(0x33000000),
                                shape = CircleShape
                            )
                            .clickable {
                                onSelectColor(preset.argb, false)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Custom color toggle (shows saved custom swatch & active border)
                val isCustomSelected = PencilColorPreset.entries.none { it.argb == selectedColorArgb }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isCustomSelected) Color(selectedColorArgb) else Color(customColorArgb).copy(alpha = 0.22f))
                        .border(
                            width = if (isCustomSelected) 2.5.dp else 1.dp,
                            color = if (isCustomSelected) Color(0xFF1A73E8) else Color(0x33000000),
                            shape = CircleShape
                        )
                        .clickable { showCustomPicker = !showCustomPicker },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Custom color",
                        tint = if (isCustomSelected) Color.White else Color(0xFF333333),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (showCustomPicker) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x1F000000))
                Spacer(Modifier.height(8.dp))

                val previewArgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(previewArgb))
                            .border(1.dp, Color(0x33000000), CircleShape)
                    )
                    Text("Custom", fontSize = 12.sp, color = Color(0xFF444444))
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            onSelectColor(previewArgb, true)
                            showCustomPicker = false
                        }
                    ) {
                        Text("Apply", fontSize = 12.sp)
                    }
                }

                Text("Hue", fontSize = 11.sp, color = Color(0xFF666666))
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    modifier = Modifier.width(220.dp)
                )
                Text("Saturation", fontSize = 11.sp, color = Color(0xFF666666))
                Slider(
                    value = sat,
                    onValueChange = { sat = it },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.width(220.dp)
                )
                Text("Brightness", fontSize = 11.sp, color = Color(0xFF666666))
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.width(220.dp)
                )
            }
        }
    }
}

@Composable
private fun PencilThicknessPopover(
    expanded: Boolean,
    currentWidthPx: Float,
    onSelectWidth: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var sliderWidth by remember(currentWidthPx) { mutableFloatStateOf(currentWidthPx) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Color.White)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PencilThicknessPreset.entries.forEach { preset ->
                    val isSelected = kotlin.math.abs(currentWidthPx - preset.widthPx) < 0.4f
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Color(0x1F1A73E8) else Color(0xFFF5F5F5))
                            .semantics { contentDescription = "Pen width ${preset.label}" }
                            .clickable {
                                onSelectWidth(preset.widthPx)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val dotSize = (preset.widthPx * 1.1f).coerceIn(3f, 20f).dp
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(if (isSelected) Color(0xFF1A73E8) else Color(0xFF222222))
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Size: ${sliderWidth.toInt()} px",
                fontSize = 11.sp,
                color = Color(0xFF555555)
            )
            Slider(
                value = sliderWidth,
                onValueChange = { sliderWidth = it },
                onValueChangeFinished = { onSelectWidth(sliderWidth) },
                valueRange = 1.5f..28f,
                modifier = Modifier.width(200.dp)
            )
        }
    }
}

@Composable
private fun EraserSettingsPopover(
    expanded: Boolean,
    currentMode: EraserMode,
    currentRadiusPx: Float,
    onSelectMode: (EraserMode) -> Unit,
    onSelectRadius: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var sliderRadius by remember(currentRadiusPx) { mutableFloatStateOf(currentRadiusPx) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Color.White)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Top section: Eraser radius presets + fine slider
            Text(
                text = "Radius: ${sliderRadius.toInt()} px",
                fontSize = 11.sp,
                color = Color(0xFF555555)
            )
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EraserThicknessPreset.entries.forEach { preset ->
                    val isSelected = kotlin.math.abs(currentRadiusPx - preset.radiusPx) < 2f
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Color(0x1F1A73E8) else Color(0xFFF5F5F5))
                            .semantics { contentDescription = "Eraser radius ${preset.label}" }
                            .clickable {
                                onSelectRadius(preset.radiusPx)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val sizeDp = (preset.radiusPx / 4f).coerceIn(5f, 22f).dp
                        Box(
                            modifier = Modifier
                                .size(sizeDp)
                                .clip(CircleShape)
                                .border(
                                    1.5.dp,
                                    if (isSelected) Color(0xFF1A73E8) else Color(0xFF444444),
                                    CircleShape
                                )
                        )
                    }
                }
            }
            Slider(
                value = sliderRadius,
                onValueChange = { sliderRadius = it },
                onValueChangeFinished = { onSelectRadius(sliderRadius) },
                valueRange = 10f..120f,
                modifier = Modifier.width(200.dp)
            )

            HorizontalDivider(color = Color(0x1F000000))
            Spacer(Modifier.height(6.dp))

            // Bottom section: Eraser mode (Stroke vs Partial)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (currentMode == EraserMode.STROKE) Color(0x1A1A73E8) else Color.Transparent)
                    .clickable { onSelectMode(EraserMode.STROKE) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stroke eraser", fontSize = 13.sp, color = Color(0xFF222222))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (currentMode == EraserMode.PARTIAL) Color(0x1A1A73E8) else Color.Transparent)
                    .clickable { onSelectMode(EraserMode.PARTIAL) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Partial eraser", fontSize = 13.sp, color = Color(0xFF222222))
            }
        }
    }
}

@Composable
private fun EraserActionStrip(
    onRequestEraseAll: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(top = 2.dp, start = 12.dp, end = 12.dp)
            .testTag("eraser_action_bar"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xF8FFFFFF),
        shadowElevation = 4.dp,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onRequestEraseAll)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("tool_erase_all"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = "Erase all",
                tint = Color(0xFFD93025),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Erase all",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFD93025)
            )
        }
    }
}

@Composable
fun EraseAllConfirmationDialog(
    notebookTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Clear \"$notebookTitle\"?", fontSize = 17.sp, color = Color(0xFF111111)) },
        text = {
            Text(
                "This will completely reset this notebook like a new note. The notebook title will be kept.",
                fontSize = 14.sp,
                color = Color(0xFF444444)
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Erase all", color = Color(0xFFD93025))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFF333333))
            }
        }
    )
}

@Composable
fun NotebooksPickerDialog(
    notebooks: List<NotebookSummary>,
    activeNotebookId: String,
    entitlementState: EntitlementState,
    formattedPrice: String,
    onSelectNotebook: (String) -> Unit,
    onCreateNotebook: (String?) -> Unit,
    onRenameNotebook: (String, String) -> Unit,
    onDeleteNotebook: (String) -> Unit,
    onOpenUnlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    var renamingTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newNotebookTitle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Notebooks",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF111111)
                )
                TextButton(
                    onClick = {
                        if (!entitlementState.canEdit) {
                            onOpenUnlock()
                        } else {
                            newNotebookTitle = ""
                            showCreateDialog = true
                        }
                    },
                    modifier = Modifier.testTag("notebooks_create_new")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color(0xFF1A73E8),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("New Note", color = Color(0xFF1A73E8), fontSize = 13.sp)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Subtle trial / lifetime unlock status strip
                when (entitlementState) {
                    is EntitlementState.TrialActive -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF1F5FE))
                                .clickable(onClick = onOpenUnlock)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val dayText = if (entitlementState.daysRemaining == 1) "1 day left" else "${entitlementState.daysRemaining} days left"
                            Text(
                                text = "Free trial • $dayText",
                                fontSize = 12.sp,
                                color = Color(0xFF333333)
                            )
                            Text(
                                text = "Unlock $formattedPrice",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1A73E8)
                            )
                        }
                    }
                    is EntitlementState.TrialExpired -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFDECEB))
                                .clickable(onClick = onOpenUnlock)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Trial ended • Read-only",
                                fontSize = 12.sp,
                                color = Color(0xFFB3261E)
                            )
                            Text(
                                text = "Unlock $formattedPrice",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1A73E8)
                            )
                        }
                    }
                    is EntitlementState.Unlocked -> Unit
                }

                if (notebooks.isEmpty()) {
                    Text(
                        text = "No saved notes yet. Tap New Note to start one.",
                        fontSize = 14.sp,
                        color = Color(0xFF555555)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                    items(notebooks, key = { it.id }) { item ->
                        val isActive = item.id == activeNotebookId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) Color(0x141A73E8) else Color(0xFFF6F7F8))
                                .border(
                                    width = if (isActive) 1.dp else 0.dp,
                                    color = if (isActive) Color(0x661A73E8) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectNotebook(item.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("notebook_item_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isActive) Color(0xFF1A73E8) else Color(0xFF111111),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                val strokeLabel = if (item.strokeCount == 1) "1 stroke" else "${item.strokeCount} strokes"
                                val timeLabel = dateFormatter.format(Date(item.updatedAt))
                                Text(
                                    text = "$strokeLabel • $timeLabel",
                                    fontSize = 11.sp,
                                    color = Color(0xFF666666)
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingTarget = item
                                    renameText = item.title
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DriveFileRenameOutline,
                                    contentDescription = "Rename ${item.title}",
                                    tint = Color(0xFF555555),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { deletingTarget = item },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete ${item.title}",
                                    tint = Color(0xFFD93025),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF333333))
            }
        }
    )

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = Color.White,
            title = { Text("New Note", fontSize = 17.sp, color = Color(0xFF111111)) },
            text = {
                OutlinedTextField(
                    value = newNotebookTitle,
                    onValueChange = { newNotebookTitle = it },
                    placeholder = { Text("Optional title (e.g. Meeting Notes)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_notebook_title_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCreateDialog = false
                        onCreateNotebook(newNotebookTitle.trim().ifEmpty { null })
                    },
                    modifier = Modifier.testTag("confirm_create_notebook")
                ) {
                    Text("Create", color = Color(0xFF1A73E8))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = Color(0xFF333333))
                }
            }
        )
    }

    val targetToRename = renamingTarget
    if (targetToRename != null) {
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            containerColor = Color.White,
            title = { Text("Rename notebook", fontSize = 17.sp, color = Color(0xFF111111)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = renameText.trim()
                        if (updated.isNotEmpty()) {
                            onRenameNotebook(targetToRename.id, updated)
                        }
                        renamingTarget = null
                    }
                ) {
                    Text("Save", color = Color(0xFF1A73E8))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) {
                    Text("Cancel", color = Color(0xFF333333))
                }
            }
        )
    }

    val targetToDelete = deletingTarget
    if (targetToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            containerColor = Color.White,
            title = { Text("Delete \"${targetToDelete.title}\"?", fontSize = 17.sp, color = Color(0xFF111111)) },
            text = {
                Text(
                    "This permanently deletes this notebook and all its strokes.",
                    fontSize = 14.sp,
                    color = Color(0xFF444444)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTarget = null
                        onDeleteNotebook(targetToDelete.id)
                    }
                ) {
                    Text("Delete", color = Color(0xFFD93025))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) {
                    Text("Cancel", color = Color(0xFF333333))
                }
            }
        )
    }
}

@Composable
fun UnlockFullVersionDialog(
    entitlementState: EntitlementState,
    billingStatus: BillingUiStatus,
    onPurchaseUnlock: () -> Unit,
    onRestorePurchase: () -> Unit,
    onDismiss: () -> Unit
) {
    val isExpired = entitlementState is EntitlementState.TrialExpired
    val title = if (isExpired) "Your 30-day free trial ended" else "Unlock Quick Notebook"
    val body = if (isExpired) {
        "Unlock unlimited writing and new notebooks forever with a single ${billingStatus.formattedPrice} one-time purchase. You can still view and scroll all your existing notes."
    } else {
        val days = (entitlementState as? EntitlementState.TrialActive)?.daysRemaining ?: 30
        "You have $days day${if (days == 1) "" else "s"} left in your free trial. Unlock lifetime access anytime with a single ${billingStatus.formattedPrice} one-time purchase — no subscription, no ads."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF111111)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = body,
                    fontSize = 14.sp,
                    color = Color(0xFF444444)
                )
                val statusMsg = billingStatus.statusMessage
                if (!statusMsg.isNullOrBlank()) {
                    Text(
                        text = statusMsg,
                        fontSize = 12.sp,
                        color = Color(0xFFB3261E)
                    )
                }
                Button(
                    onClick = onPurchaseUnlock,
                    enabled = !billingStatus.isPurchasePending,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_purchase_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A73E8))
                ) {
                    Text(
                        text = if (billingStatus.isPurchasePending) {
                            "Payment Pending..."
                        } else {
                            "Unlock Forever — ${billingStatus.formattedPrice}"
                        },
                        color = Color.White
                    )
                }
                OutlinedButton(
                    onClick = onRestorePurchase,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_restore_button")
                ) {
                    Text("Restore Purchase", color = Color(0xFF1A73E8))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isExpired) "View Notes (Read-Only)" else "Continue Free Trial",
                    color = Color(0xFF555555)
                )
            }
        }
    )
}
