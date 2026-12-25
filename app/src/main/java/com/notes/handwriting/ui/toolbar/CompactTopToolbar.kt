package com.notes.handwriting.ui.toolbar

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notes.handwriting.model.ActiveTool
import com.notes.handwriting.model.EraserMode
import com.notes.handwriting.model.EraserThicknessPreset
import com.notes.handwriting.model.PencilColorPreset
import com.notes.handwriting.model.PencilThicknessPreset
import com.notes.handwriting.model.UserPreferences
import kotlinx.coroutines.launch

@Composable
fun CompactTopToolbar(
    preferences: UserPreferences,
    canUndo: Boolean,
    canRedo: Boolean,
    isTemporaryEraserActive: Boolean,
    isTemporarilyExpanded: Boolean,
    onSelectPencil: () -> Unit,
    onSelectColor: (Int, Boolean) -> Unit,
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

    var showColorMenu by remember { mutableStateOf(false) }
    var showPencilWidthMenu by remember { mutableStateOf(false) }
    var showEraserModeMenu by remember { mutableStateOf(false) }
    var showEraserWidthMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it }
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .height(44.dp)
                    .testTag("compact_top_toolbar"),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xF5FFFFFF),
                shadowElevation = 4.dp,
                tonalElevation = 1.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    // Left scroll arrow
                    ToolbarIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Scroll tools left",
                        selected = false,
                        enabled = scrollState.value > 0,
                        onClick = {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value - 180).coerceAtLeast(0))
                            }
                        }
                    )

                    // Scrollable tools row
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .horizontalScroll(scrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 1. Pencil
                        ToolbarIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Pencil",
                            selected = preferences.activeTool == ActiveTool.PENCIL && !isTemporaryEraserActive,
                            onClick = onSelectPencil,
                            testTag = "tool_pencil"
                        )

                        // 2. Pencil colour selector
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { showColorMenu = true }
                                    .testTag("tool_color"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(preferences.pencilColorArgb))
                                        .border(1.5.dp, Color(0x33000000), CircleShape)
                                )
                            }

                            PencilColorPopover(
                                expanded = showColorMenu,
                                selectedColorArgb = preferences.pencilColorArgb,
                                customColorArgb = preferences.customColorArgb,
                                onSelectColor = { argb, isCustom ->
                                    onSelectColor(argb, isCustom)
                                },
                                onDismiss = { showColorMenu = false }
                            )
                        }

                        // 3. Pencil thickness selector
                        Box {
                            ToolbarIconButton(
                                icon = Icons.Rounded.LineWeight,
                                contentDescription = "Pencil thickness",
                                selected = false,
                                onClick = { showPencilWidthMenu = true },
                                testTag = "tool_pencil_thickness"
                            )
                            PencilThicknessPopover(
                                expanded = showPencilWidthMenu,
                                currentWidthPx = preferences.pencilWidthPx,
                                onSelectWidth = onSelectPencilWidth,
                                onDismiss = { showPencilWidthMenu = false }
                            )
                        }

                        // 4. Eraser
                        ToolbarIconButton(
                            icon = Icons.Rounded.AutoFixNormal,
                            contentDescription = "Eraser",
                            selected = preferences.activeTool == ActiveTool.ERASER || isTemporaryEraserActive,
                            onClick = onSelectEraser,
                            testTag = "tool_eraser"
                        )

                        // 5. Eraser mode selector
                        Box {
                            ToolbarIconButton(
                                icon = if (preferences.eraserMode == EraserMode.PARTIAL) {
                                    Icons.Rounded.ContentCut
                                } else {
                                    Icons.Rounded.Tune
                                },
                                contentDescription = "Eraser mode",
                                selected = false,
                                onClick = { showEraserModeMenu = true },
                                testTag = "tool_eraser_mode"
                            )
                            EraserModePopover(
                                expanded = showEraserModeMenu,
                                currentMode = preferences.eraserMode,
                                onSelectMode = {
                                    onSelectEraserMode(it)
                                    showEraserModeMenu = false
                                },
                                onDismiss = { showEraserModeMenu = false }
                            )
                        }

                        // 6. Eraser thickness selector
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { showEraserWidthMenu = true }
                                    .testTag("tool_eraser_thickness"),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(20.dp)) {
                                    val r = (preferences.eraserRadiusPx / 100f)
                                        .coerceIn(0.25f, 0.9f) * (size.minDimension / 2f)
                                    drawCircle(
                                        color = Color(0xFF444444),
                                        radius = r,
                                        center = Offset(size.width / 2f, size.height / 2f),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                                    )
                                }
                            }
                            EraserThicknessPopover(
                                expanded = showEraserWidthMenu,
                                currentRadiusPx = preferences.eraserRadiusPx,
                                onSelectRadius = onSelectEraserRadius,
                                onDismiss = { showEraserWidthMenu = false }
                            )
                        }

                        // 7. Undo
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo",
                            selected = false,
                            enabled = canUndo,
                            onClick = onUndo,
                            testTag = "tool_undo"
                        )

                        // 8. Redo
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo",
                            selected = false,
                            enabled = canRedo,
                            onClick = onRedo,
                            testTag = "tool_redo"
                        )

                        // 9. Erase all
                        ToolbarIconButton(
                            icon = Icons.Rounded.DeleteSweep,
                            contentDescription = "Erase all",
                            selected = false,
                            onClick = onRequestEraseAll,
                            testTag = "tool_erase_all"
                        )

                        // 10. Pin / Unpin
                        ToolbarIconButton(
                            icon = Icons.Rounded.PushPin,
                            contentDescription = if (preferences.isToolbarPinned) "Unpin toolbar" else "Pin toolbar",
                            selected = preferences.isToolbarPinned,
                            iconRotation = if (preferences.isToolbarPinned) 0f else 45f,
                            onClick = onTogglePin,
                            testTag = "tool_pin"
                        )
                    }

                    // Right scroll arrow
                    ToolbarIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Scroll tools right",
                        selected = false,
                        enabled = scrollState.value < scrollState.maxValue,
                        onClick = {
                            coroutineScope.launch {
                                scrollState.animateScrollTo(
                                    (scrollState.value + 180).coerceAtMost(scrollState.maxValue)
                                )
                            }
                        }
                    )
                }
            }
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
private fun PencilColorPopover(
    expanded: Boolean,
    selectedColorArgb: Int,
    customColorArgb: Int,
    onSelectColor: (Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var showCustomPicker by remember { mutableStateOf(false) }
    val initialHsv = remember(customColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(customColorArgb, it) }
    }
    var hue by remember(customColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(customColorArgb) { mutableFloatStateOf(initialHsv[1].coerceAtLeast(0.5f)) }
    var value by remember(customColorArgb) { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.5f)) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = {
            showCustomPicker = false
            onDismiss()
        },
        modifier = Modifier.background(Color.White)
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
                                onDismiss()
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

                // Custom color toggle
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F3F4))
                        .border(1.dp, Color(0x33000000), CircleShape)
                        .clickable { showCustomPicker = !showCustomPicker },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Custom color",
                        tint = Color(0xFF333333),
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
                            onDismiss()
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
                onValueChange = {
                    sliderWidth = it
                    onSelectWidth(it)
                },
                valueRange = 1.5f..28f,
                modifier = Modifier.width(200.dp)
            )
        }
    }
}

@Composable
private fun EraserModePopover(
    expanded: Boolean,
    currentMode: EraserMode,
    onSelectMode: (EraserMode) -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Color.White)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (currentMode == EraserMode.STROKE) Color(0x1A1A73E8) else Color.Transparent)
                    .clickable { onSelectMode(EraserMode.STROKE) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stroke eraser", fontSize = 13.sp, color = Color(0xFF222222))
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (currentMode == EraserMode.PARTIAL) Color(0x1A1A73E8) else Color.Transparent)
                    .clickable { onSelectMode(EraserMode.PARTIAL) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
private fun EraserThicknessPopover(
    expanded: Boolean,
    currentRadiusPx: Float,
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
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Radius: ${sliderRadius.toInt()} px",
                fontSize = 11.sp,
                color = Color(0xFF555555)
            )
            Slider(
                value = sliderRadius,
                onValueChange = {
                    sliderRadius = it
                    onSelectRadius(it)
                },
                valueRange = 10f..120f,
                modifier = Modifier.width(200.dp)
            )
        }
    }
}

@Composable
fun EraseAllConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Clear notebook?", fontSize = 17.sp, color = Color(0xFF111111)) },
        text = {
            Text(
                "All handwritten strokes will be cleared. You can undo this action.",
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
