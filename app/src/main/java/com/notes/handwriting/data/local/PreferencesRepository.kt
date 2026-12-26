package com.notes.handwriting.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.notes.handwriting.model.ActiveTool
import com.notes.handwriting.model.EraserMode
import com.notes.handwriting.model.EraserThicknessPreset
import com.notes.handwriting.model.PencilColorPreset
import com.notes.handwriting.model.PencilThicknessPreset
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "handwriting_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_TOOL = stringPreferencesKey("active_tool")
        val PENCIL_COLOR = intPreferencesKey("pencil_color")
        val CUSTOM_COLOR = intPreferencesKey("custom_color")
        val PENCIL_WIDTH = floatPreferencesKey("pencil_width")
        val ERASER_MODE = stringPreferencesKey("eraser_mode")
        val ERASER_RADIUS = floatPreferencesKey("eraser_radius")
        val TOOLBAR_PINNED = booleanPreferencesKey("toolbar_pinned")
        val ACTIVE_NOTEBOOK_ID = stringPreferencesKey("active_notebook_id")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            activeTool = prefs[Keys.ACTIVE_TOOL]?.let { runCatching { ActiveTool.valueOf(it) }.getOrNull() }
                ?: ActiveTool.PENCIL,
            pencilColorArgb = prefs[Keys.PENCIL_COLOR] ?: PencilColorPreset.BLACK.argb,
            customColorArgb = prefs[Keys.CUSTOM_COLOR] ?: 0xFF00897B.toInt(),
            pencilWidthPx = prefs[Keys.PENCIL_WIDTH] ?: PencilThicknessPreset.FINE.widthPx,
            eraserMode = prefs[Keys.ERASER_MODE]?.let { runCatching { EraserMode.valueOf(it) }.getOrNull() }
                ?: EraserMode.STROKE,
            eraserRadiusPx = prefs[Keys.ERASER_RADIUS] ?: EraserThicknessPreset.MEDIUM.radiusPx,
            isToolbarPinned = prefs[Keys.TOOLBAR_PINNED] ?: true,
            activeNotebookId = prefs[Keys.ACTIVE_NOTEBOOK_ID] ?: Stroke.DEFAULT_NOTEBOOK_ID
        )
    }

    suspend fun getActiveNotebookId(): String {
        return context.dataStore.data.first()[Keys.ACTIVE_NOTEBOOK_ID] ?: Stroke.DEFAULT_NOTEBOOK_ID
    }

    suspend fun setActiveNotebookId(notebookId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_NOTEBOOK_ID] = notebookId }
    }

    suspend fun setActiveTool(tool: ActiveTool) {
        context.dataStore.edit { it[Keys.ACTIVE_TOOL] = tool.name }
    }

    suspend fun setPencilColor(colorArgb: Int, isCustom: Boolean = false) {
        context.dataStore.edit {
            it[Keys.PENCIL_COLOR] = colorArgb
            if (isCustom) {
                it[Keys.CUSTOM_COLOR] = colorArgb
            }
        }
    }

    suspend fun setPencilWidth(widthPx: Float) {
        context.dataStore.edit { it[Keys.PENCIL_WIDTH] = widthPx }
    }

    suspend fun setEraserMode(mode: EraserMode) {
        context.dataStore.edit { it[Keys.ERASER_MODE] = mode.name }
    }

    suspend fun setEraserRadius(radiusPx: Float) {
        context.dataStore.edit { it[Keys.ERASER_RADIUS] = radiusPx }
    }

    suspend fun setToolbarPinned(pinned: Boolean) {
        context.dataStore.edit { it[Keys.TOOLBAR_PINNED] = pinned }
    }
}
