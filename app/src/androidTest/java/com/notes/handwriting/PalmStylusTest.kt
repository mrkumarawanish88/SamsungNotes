package com.notes.handwriting

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notes.handwriting.ui.canvas.HandwritingView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PalmStylusTest {
    @Test
    fun restingFingerDoesNotStealPenCoordinatesOrRelease() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val view = HandwritingView(instrumentation.targetContext)
            view.layout(0, 0, 800, 1000)
            val start = SystemClock.uptimeMillis()
            val finger = MotionEvent.PointerProperties().apply {
                id = 2
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
            val pen = MotionEvent.PointerProperties().apply {
                id = 7
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            var time = start
            fun send(action: Int, penX: Float? = null) {
                val props = if (penX == null) arrayOf(finger) else arrayOf(finger, pen)
                val coords = Array(props.size) { index ->
                    MotionEvent.PointerCoords().apply {
                        x = if (index == 0) 12f else requireNotNull(penX)
                        y = if (index == 0) 15f else 150f
                        pressure = if (index == 0) 0.1f else 0.8f
                    }
                }
                val event = MotionEvent.obtain(start, time++, action, props.size, props,
                    coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
                try {
                    view.onTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
            val secondPointer = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
            send(MotionEvent.ACTION_DOWN)
            send(MotionEvent.ACTION_POINTER_DOWN or secondPointer, 100f)
            send(MotionEvent.ACTION_MOVE, 140f)
            send(MotionEvent.ACTION_POINTER_UP or secondPointer, 175f)
            val stroke = view.currentStrokesSnapshot().single()
            assertTrue(stroke.points.all { it.x >= 100f && it.pressure > 0.6f })
            assertTrue(stroke.maxX >= 140f)
            send(MotionEvent.ACTION_UP)
            assertEquals(1, view.currentStrokesSnapshot().size)
            assertEquals(0f, view.scrollOffsetY, 0f)
        }
    }
}
