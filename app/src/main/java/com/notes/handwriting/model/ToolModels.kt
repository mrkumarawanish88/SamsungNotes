package com.notes.handwriting.model

enum class ActiveTool {
    PENCIL,
    ERASER
}

enum class EraserMode {
    STROKE,
    PARTIAL
}

enum class PencilColorPreset(val label: String, val argb: Int) {
    BLACK("Black", 0xFF111111.toInt()),
    BLUE("Blue", 0xFF1A73E8.toInt()),
    RED("Red", 0xFFD93025.toInt()),
    GREEN("Green", 0xFF1E8E3E.toInt()),
    PURPLE("Purple", 0xFF8E24AA.toInt()),
    ORANGE("Orange", 0xFFF57C00.toInt())
}

enum class PencilThicknessPreset(val label: String, val widthPx: Float) {
    EXTRA_FINE("Extra Fine", 2.5f),
    FINE("Fine", 4.5f),
    MEDIUM("Medium", 7.5f),
    THICK("Thick", 12.0f),
    EXTRA_THICK("Extra Thick", 18.0f)
}

enum class EraserThicknessPreset(val label: String, val radiusPx: Float) {
    SMALL("Small", 18f),
    MEDIUM("Medium", 34f),
    LARGE("Large", 56f),
    EXTRA_LARGE("Extra Large", 84f)
}

data class UserPreferences(
    val activeTool: ActiveTool = ActiveTool.PENCIL,
    val pencilColorArgb: Int = PencilColorPreset.BLACK.argb,
    val customColorArgb: Int = 0xFF00897B.toInt(),
    val pencilWidthPx: Float = PencilThicknessPreset.FINE.widthPx,
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserRadiusPx: Float = EraserThicknessPreset.MEDIUM.radiusPx,
    val isToolbarPinned: Boolean = true,
    val activeNotebookId: String = Stroke.DEFAULT_NOTEBOOK_ID
)
