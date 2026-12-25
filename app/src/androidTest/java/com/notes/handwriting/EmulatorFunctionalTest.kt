package com.notes.handwriting

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notes.handwriting.ui.canvas.HandwritingView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Automated functional and stress instrumentation tests using synthetic MotionEvents
 * (TOOL_TYPE_STYLUS with varying pressure/tilt/buttonState and TOOL_TYPE_FINGER).
 *
 * NOTE: Synthetic MotionEvents verify app-level input routing and UI logic on an emulator,
 * NOT physical Samsung S Pen latency, hardware pressure curves, real palm rejection, or
 * One UI side-button event delivery.
 */
@RunWith(AndroidJUnit4::class)
class EmulatorFunctionalTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchDisplaysFullScreenWhiteCanvasAndCompactToolbar() {
        ensureToolbarExpandedAndPinned()
        composeRule.waitForIdle()

        val view = getHandwritingView()
        var decorWidth = 0
        var decorHeight = 0
        var viewWidth = 0
        var viewHeight = 0
        var bgColor = Color.TRANSPARENT

        composeRule.activityRule.scenario.onActivity { activity ->
            decorWidth = activity.window.decorView.width
            decorHeight = activity.window.decorView.height
            viewWidth = view.width
            viewHeight = view.height
            bgColor = (view.background as? ColorDrawable)?.color ?: Color.TRANSPARENT
        }

        val toolbarBounds = composeRule.onNodeWithTag("compact_top_toolbar")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        Log.i(
            TAG,
            "Screen=${decorWidth}x${decorHeight} Canvas=${viewWidth}x${viewHeight} " +
                "ToolbarHeightPx=${toolbarBounds.height} ToolbarWidthPx=${toolbarBounds.width}"
        )

        assertEquals("Canvas should use full screen width", decorWidth, viewWidth)
        assertTrue("Canvas should fill screen height", viewHeight >= decorHeight)
        assertEquals("Canvas background should be plain white", Color.WHITE, bgColor)
    }

    @Test
    fun syntheticStylusDrawsPressureStrokeAndFingerDoesNotDraw() {
        ensureCleanCanvasOnPencil()

        val view = getHandwritingView()
        val beforeCount = view.currentStrokesSnapshot().size
        val startX = view.width * 0.2f
        val endX = view.width * 0.8f
        val y = view.height * 0.35f

        // Single finger drag should NOT produce handwriting
        dispatchSyntheticFingerDrag(view, x = view.width * 0.5f, startY = view.height * 0.5f, endY = view.height * 0.3f)
        composeRule.waitForIdle()
        assertEquals("Finger drag must not draw strokes", beforeCount, view.currentStrokesSnapshot().size)

        // Synthetic stylus stroke with varying pressure and tilt
        val points = (0..15).map { i ->
            val t = i / 15f
            Pair(startX + (endX - startX) * t, y + (if (i % 2 == 0) 0f else 18f))
        }
        val pressures = (0..15).map { i -> 0.2f + 0.7f * (i / 15f) }
        dispatchSyntheticStylusStroke(
            view = view,
            points = points,
            pressures = pressures,
            tilt = 0.35f,
            buttonState = 0
        )
        composeRule.waitForIdle()

        val strokes = view.currentStrokesSnapshot()
        assertEquals("Stylus stroke should add exactly 1 stroke", beforeCount + 1, strokes.size)
        val drawn = strokes.last()
        val minP = drawn.points.minOf { it.pressure }
        val maxP = drawn.points.maxOf { it.pressure }
        assertTrue("Stroke should preserve varying pressure (min=$minP, max=$maxP)", maxP - minP > 0.3f)
        assertTrue("Stroke should preserve tilt", drawn.points.any { it.tilt > 0.2f })
    }

    @Test
    fun toolbarColorThicknessAndEraserPopoversWork() {
        ensureCleanCanvasOnPencil()

        // Color selector + custom HSV color picker
        clickToolbarItem("tool_color")
        composeRule.onNodeWithContentDescription("Custom color").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Apply").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        val view = getHandwritingView()
        val y = view.height * 0.30f
        dispatchSyntheticStylusStroke(
            view = view,
            points = listOf(Pair(view.width * 0.2f, y), Pair(view.width * 0.7f, y)),
            pressures = listOf(0.6f, 0.6f),
            tilt = 0f
        )
        composeRule.waitForIdle()

        val stroke = view.currentStrokesSnapshot().last()
        assertNotEquals(
            "Applied custom color should differ from default black",
            0xFF111111.toInt(),
            stroke.colorArgb
        )

        // Pencil thickness popover
        clickToolbarItem("tool_pencil_thickness")
        composeRule.onNodeWithText("Size:", substring = true).assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitForIdle()

        // Eraser mode popover
        clickToolbarItem("tool_eraser_mode")
        composeRule.onNodeWithText("Stroke eraser").assertIsDisplayed()
        composeRule.onNodeWithText("Partial eraser").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Eraser thickness popover
        clickToolbarItem("tool_eraser_thickness")
        composeRule.onNodeWithText("Radius:", substring = true).assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitForIdle()

        // Reset back to default pencil tool for downstream tests
        clickToolbarItem("tool_pencil")
    }

    @Test
    fun sideButtonTemporaryEraserAndStrokeEraserWork() {
        ensureCleanCanvasOnPencil()

        // Select Partial eraser mode, then re-select Pencil
        clickToolbarItem("tool_eraser_mode")
        composeRule.onNodeWithText("Partial eraser").assertIsDisplayed().performClick()
        clickToolbarItem("tool_pencil")
        composeRule.waitForIdle()

        val view = getHandwritingView()
        val y = view.height * 0.40f
        val leftX = view.width * 0.15f
        val rightX = view.width * 0.85f
        val midX = view.width * 0.50f

        // Draw a long multi-point horizontal stroke (avoids sparse 2-point stroke edge case)
        val longPoints = (0..24).map { i ->
            val t = i / 24f
            Pair(leftX + (rightX - leftX) * t, y)
        }
        val longPressures = List(longPoints.size) { 0.65f }
        dispatchSyntheticStylusStroke(view, longPoints, longPressures, tilt = 0f)
        composeRule.waitForIdle()
        assertEquals(1, view.currentStrokesSnapshot().size)

        // Hold S Pen side button (BUTTON_STYLUS_PRIMARY) across center -> partial erase split
        val erasePoints = listOf(Pair(midX, y - 30f), Pair(midX, y), Pair(midX, y + 30f))
        dispatchSyntheticStylusStroke(
            view = view,
            points = erasePoints,
            pressures = List(erasePoints.size) { 0.5f },
            tilt = 0f,
            buttonState = MotionEvent.BUTTON_STYLUS_PRIMARY
        )
        composeRule.waitForIdle()
        val afterPartialCount = view.currentStrokesSnapshot().size
        assertTrue(
            "Partial erase with side button should split stroke into >=2 pieces (actual=$afterPartialCount)",
            afterPartialCount >= 2
        )

        // Release side button and draw again -> Pencil restored
        val y2 = view.height * 0.52f
        val pencilPoints2 = (0..10).map { i -> Pair(leftX + (rightX - leftX) * (i / 10f), y2) }
        dispatchSyntheticStylusStroke(
            view = view,
            points = pencilPoints2,
            pressures = List(pencilPoints2.size) { 0.6f },
            tilt = 0f,
            buttonState = 0
        )
        composeRule.waitForIdle()
        assertEquals(
            "Pencil should be restored after releasing side button",
            afterPartialCount + 1,
            view.currentStrokesSnapshot().size
        )

        // Switch to Stroke eraser mode and erase the newly drawn second stroke
        clickToolbarItem("tool_eraser_mode")
        composeRule.onNodeWithText("Stroke eraser").assertIsDisplayed().performClick()
        clickToolbarItem("tool_eraser")
        composeRule.waitForIdle()

        dispatchSyntheticStylusStroke(
            view = view,
            points = listOf(Pair(midX, y2), Pair(midX + 10f, y2)),
            pressures = listOf(0.5f, 0.5f),
            tilt = 0f
        )
        composeRule.waitForIdle()
        assertEquals(
            "Stroke eraser should remove the entire targeted stroke",
            afterPartialCount,
            view.currentStrokesSnapshot().size
        )

        clickToolbarItem("tool_pencil")
    }

    @Test
    fun undoRedoAndEraseAllConfirmationAndUndo() {
        ensureCleanCanvasOnPencil()
        val view = getHandwritingView()
        val y1 = view.height * 0.28f
        val y2 = view.height * 0.36f

        dispatchSyntheticStylusStroke(
            view,
            listOf(Pair(view.width * 0.2f, y1), Pair(view.width * 0.6f, y1)),
            listOf(0.5f, 0.5f)
        )
        composeRule.waitForIdle()
        dispatchSyntheticStylusStroke(
            view,
            listOf(Pair(view.width * 0.2f, y2), Pair(view.width * 0.6f, y2)),
            listOf(0.5f, 0.5f)
        )
        composeRule.waitForIdle()
        assertEquals(2, view.currentStrokesSnapshot().size)

        // Undo removes 1 stroke; Redo restores it
        clickToolbarItem("tool_undo")
        composeRule.waitForIdle()
        assertEquals(1, view.currentStrokesSnapshot().size)

        clickToolbarItem("tool_redo")
        composeRule.waitForIdle()
        assertEquals(2, view.currentStrokesSnapshot().size)

        // Erase All -> Cancel keeps strokes
        clickToolbarItem("tool_erase_all")
        composeRule.onNodeWithText("Clear notebook?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(2, view.currentStrokesSnapshot().size)

        // Erase All -> Confirm clears and resets scroll
        clickToolbarItem("tool_erase_all")
        composeRule.onNodeWithText("Erase all").performClick()
        composeRule.waitForIdle()
        assertEquals(0, view.currentStrokesSnapshot().size)
        assertEquals(0f, view.scrollOffsetY, 0.5f)

        // Undo restores cleared strokes
        clickToolbarItem("tool_undo")
        composeRule.waitForIdle()
        assertEquals(2, view.currentStrokesSnapshot().size)
    }

    @Test
    fun toolbarPinAndUnpinCollapsesAndExpands() {
        ensureToolbarExpandedAndPinned()

        // Unpin collapses toolbar into expandable arrow
        clickToolbarItem("tool_pin")
        composeRule.onNodeWithTag("toolbar_expand_arrow").assertIsDisplayed()

        // Tapping arrow reveals toolbar temporarily
        composeRule.onNodeWithTag("toolbar_expand_arrow").performClick()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()

        // Re-pin toolbar to restore default state
        clickToolbarItem("tool_pin")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()
    }

    @Test
    fun infiniteVerticalCanvasAutoExtendsAndSingleFingerScrolls() {
        ensureCleanCanvasOnPencil()
        val view = getHandwritingView()
        val initialHeight = view.contentHeightPx
        val nearBottomY = view.height * 0.80f

        dispatchSyntheticStylusStroke(
            view,
            points = listOf(
                Pair(view.width * 0.25f, nearBottomY),
                Pair(view.width * 0.75f, nearBottomY + 20f)
            ),
            pressures = listOf(0.6f, 0.6f)
        )
        composeRule.waitForIdle()

        assertTrue(
            "Canvas should auto-extend downward (initial=$initialHeight, current=${view.contentHeightPx})",
            view.contentHeightPx > initialHeight
        )
        val strokesBeforeScroll = view.currentStrokesSnapshot().size

        // Wait beyond 220ms stylus cooldown before finger scrolling
        SystemClock.sleep(350L)
        dispatchSyntheticFingerDrag(
            view,
            x = view.width * 0.5f,
            startY = view.height * 0.75f,
            endY = view.height * 0.25f
        )
        composeRule.waitForIdle()

        assertTrue("Single-finger vertical drag should scroll downward (scrollY=${view.scrollOffsetY})", view.scrollOffsetY > 0f)
        assertEquals("Finger scrolling must not create strokes", strokesBeforeScroll, view.currentStrokesSnapshot().size)
    }

    @Test
    fun notebookAndScrollPositionPersistAcrossActivityRecreate() {
        ensureCleanCanvasOnPencil()
        val view = getHandwritingView()
        val nearBottomY = view.height * 0.80f

        dispatchSyntheticStylusStroke(
            view,
            points = listOf(
                Pair(view.width * 0.2f, nearBottomY),
                Pair(view.width * 0.7f, nearBottomY + 30f)
            ),
            pressures = listOf(0.55f, 0.75f),
            tilt = 0.25f
        )
        composeRule.waitForIdle()

        SystemClock.sleep(350L)
        dispatchSyntheticFingerDrag(
            view,
            x = view.width * 0.5f,
            startY = view.height * 0.75f,
            endY = view.height * 0.20f
        )
        composeRule.waitForIdle()
        val expectedScroll = view.scrollOffsetY
        assertTrue("Expected non-zero scroll before recreate", expectedScroll > 0f)

        // Allow async Room writes to flush
        SystemClock.sleep(600L)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        // Wait for async DB reload on recreated activity
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            val reloaded = getHandwritingView()
            reloaded.currentStrokesSnapshot().isNotEmpty()
        }
        val reloadedView = getHandwritingView()
        assertTrue("Strokes should be restored after recreate", reloadedView.currentStrokesSnapshot().isNotEmpty())
        assertTrue(
            "Scroll position should be restored after recreate (actual=${reloadedView.scrollOffsetY})",
            reloadedView.scrollOffsetY > 0f
        )
    }

    @Test
    fun emulatorStressTest200SyntheticStylusStrokes() {
        ensureCleanCanvasOnPencil()
        val view = getHandwritingView()
        val startMs = SystemClock.uptimeMillis()
        val targetStrokes = 200

        for (i in 0 until targetStrokes) {
            val y = ((i % 20) * 0.03f + 0.22f) * view.height
            val xStart = view.width * (0.10f + (i % 5) * 0.05f)
            val xEnd = xStart + view.width * 0.35f
            val pts = listOf(
                Pair(xStart, y),
                Pair((xStart + xEnd) * 0.5f, y + 12f),
                Pair(xEnd, y)
            )
            dispatchSyntheticStylusStroke(
                view = view,
                points = pts,
                pressures = listOf(0.3f, 0.7f, 0.4f),
                tilt = 0.15f
            )
        }
        composeRule.waitForIdle()

        val elapsedMs = SystemClock.uptimeMillis() - startMs
        val nativeHeapMb = Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0)
        val count = view.currentStrokesSnapshot().size
        Log.i(
            TAG,
            "Stress200: strokes=$count contentHeightPx=${view.contentHeightPx} " +
                "elapsedMs=$elapsedMs nativeHeapMb=%.2f".format(nativeHeapMb)
        )
        assertTrue("Expected at least $targetStrokes strokes (actual=$count)", count >= targetStrokes)
        assertTrue("Canvas height should exceed view height after bottom strokes", view.contentHeightPx >= view.height)
    }

    private fun getHandwritingView(): HandwritingView {
        var found: HandwritingView? = null
        composeRule.activityRule.scenario.onActivity { activity ->
            found = findHandwritingView(activity.window.decorView)
        }
        return checkNotNull(found) { "HandwritingView not found in view hierarchy" }
    }

    private fun findHandwritingView(root: View): HandwritingView? {
        if (root is HandwritingView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val child = findHandwritingView(root.getChildAt(i))
                if (child != null) return child
            }
        }
        return null
    }

    private fun clickToolbarItem(tag: String) {
        ensureToolbarExpandedAndPinned()
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun ensureToolbarExpandedAndPinned() {
        val arrowNodes = composeRule.onAllNodesWithTag("toolbar_expand_arrow").fetchSemanticsNodes()
        if (arrowNodes.isNotEmpty()) {
            composeRule.onNodeWithTag("toolbar_expand_arrow").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tool_pin").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
    }

    private fun ensureCleanCanvasOnPencil() {
        ensureToolbarExpandedAndPinned()
        val view = getHandwritingView()
        if (view.currentStrokesSnapshot().isNotEmpty()) {
            composeRule.onNodeWithTag("tool_erase_all").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Erase all").performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("tool_pencil").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun dispatchSyntheticStylusStroke(
        view: HandwritingView,
        points: List<Pair<Float, Float>>,
        pressures: List<Float>,
        tilt: Float = 0f,
        buttonState: Int = 0,
        toolType: Int = MotionEvent.TOOL_TYPE_STYLUS
    ) {
        require(points.isNotEmpty() && points.size == pressures.size)
        val downTime = SystemClock.uptimeMillis()

        composeRule.runOnUiThread {
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    this.toolType = toolType
                }
            )
            for (i in points.indices) {
                val action = when {
                    i == 0 -> MotionEvent.ACTION_DOWN
                    else -> MotionEvent.ACTION_MOVE
                }
                val coords = arrayOf(
                    MotionEvent.PointerCoords().apply {
                        x = points[i].first
                        y = points[i].second
                        pressure = pressures[i]
                        size = 0.2f
                        setAxisValue(MotionEvent.AXIS_TILT, tilt)
                    }
                )
                val event = MotionEvent.obtain(
                    downTime,
                    downTime + i * 8L,
                    action,
                    1,
                    props,
                    coords,
                    0,
                    buttonState,
                    1f,
                    1f,
                    0,
                    0,
                    InputDevice.SOURCE_STYLUS,
                    0
                )
                try {
                    view.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }

            val last = points.last()
            val upCoords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = last.first
                    y = last.second
                    pressure = pressures.last()
                    size = 0.2f
                    setAxisValue(MotionEvent.AXIS_TILT, tilt)
                }
            )
            val upEvent = MotionEvent.obtain(
                downTime,
                downTime + points.size * 8L,
                MotionEvent.ACTION_UP,
                1,
                props,
                upCoords,
                0,
                buttonState,
                1f,
                1f,
                0,
                0,
                InputDevice.SOURCE_STYLUS,
                0
            )
            try {
                view.dispatchTouchEvent(upEvent)
            } finally {
                upEvent.recycle()
            }
        }
    }

    private fun dispatchSyntheticFingerDrag(
        view: HandwritingView,
        x: Float,
        startY: Float,
        endY: Float,
        steps: Int = 12
    ) {
        val downTime = SystemClock.uptimeMillis()
        composeRule.runOnUiThread {
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            )
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val action = when (i) {
                    0 -> MotionEvent.ACTION_DOWN
                    steps -> MotionEvent.ACTION_UP
                    else -> MotionEvent.ACTION_MOVE
                }
                val coords = arrayOf(
                    MotionEvent.PointerCoords().apply {
                        this.x = x
                        this.y = startY + (endY - startY) * t
                        pressure = 0.8f
                        size = 0.4f
                        touchMajor = 18f
                    }
                )
                val event = MotionEvent.obtain(
                    downTime,
                    downTime + i * 16L,
                    action,
                    1,
                    props,
                    coords,
                    0,
                    0,
                    1f,
                    1f,
                    0,
                    0,
                    InputDevice.SOURCE_TOUCHSCREEN,
                    0
                )
                try {
                    view.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
        }
    }

    companion object {
        private const val TAG = "EmulatorFunctionalTest"
    }
}
