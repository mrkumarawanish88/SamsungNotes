package com.notes.handwriting.ui.canvas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.notes.handwriting.engine.PartialEraserEngine
import com.notes.handwriting.engine.SpatialStrokeIndex
import com.notes.handwriting.engine.StrokeGeometry
import com.notes.handwriting.engine.StrokeRenderer
import com.notes.handwriting.engine.TileBitmapCache
import com.notes.handwriting.model.ActiveTool
import com.notes.handwriting.model.EraserMode
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class HandwritingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onStrokeCommitted(stroke: Stroke, contentHeightPx: Float, scrollOffsetY: Float)
        fun onStrokesErased(removed: List<Stroke>, contentHeightPx: Float, scrollOffsetY: Float)
        fun onPartialEraseCommitted(
            removedOriginal: List<Stroke>,
            addedSplit: List<Stroke>,
            contentHeightPx: Float,
            scrollOffsetY: Float
        )
        fun onScrollSettled(scrollOffsetY: Float, contentHeightPx: Float)
        fun onTemporaryEraserChanged(active: Boolean)
        fun onCanvasTappedWhileUnpinned()
        fun onReadOnlyWriteAttempted() {}
    }

    var listener: Listener? = null
    var isReadOnly: Boolean = false

    private val spatialIndex = SpatialStrokeIndex(bandHeightPx = 512f)
    private val renderer = StrokeRenderer()
    private val tileCache = TileBitmapCache(bandHeightPx = 1024, maxCachedBands = 8)

    private var currentNotebookId: String = Stroke.DEFAULT_NOTEBOOK_ID
    private var activeTool: ActiveTool = ActiveTool.PENCIL
    private var pencilColorArgb: Int = 0xFF111111.toInt()
    private var pencilWidthPx: Float = 4.5f
    private var eraserMode: EraserMode = EraserMode.STROKE
    private var eraserRadiusPx: Float = 34f

    var scrollOffsetY: Float = 0f
        private set
    var contentHeightPx: Float = 0f
        private set

    // Active stroke state (reused buffer to avoid allocations during drawing)
    private val activeRawPoints = ArrayList<StrokePoint>(256)
    private var isDrawingStroke = false
    private var isErasingGesture = false
    private var isTemporaryEraserActive = false
    private var lastEraseDocX = 0f
    private var lastEraseDocY = 0f

    // Track changes during a single eraser gesture for atomic undo/redo
    private val gestureErasedStrokes = ArrayList<Stroke>()
    private val gesturePartialOriginalMap = LinkedHashMap<String, Stroke>()
    private val gesturePartialCurrentIds = HashSet<String>()

    // Stylus / hover / palm rejection state
    private var activeStylusId = MotionEvent.INVALID_POINTER_ID
    private val isStylusDown get() = activeStylusId != MotionEvent.INVALID_POINTER_ID
    private var isStylusHovering = false
    private var lastStylusEventTimeMs = 0L
    private var hoverViewX = -1f
    private var hoverViewY = -1f
    private var activeViewX = -1f
    private var activeViewY = -1f

    // Single-finger scrolling state
    private val scroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private val palmMajorThresholdPx = 48f * resources.displayMetrics.density
    private var isFingerScrolling = false
    private var fingerDownY = 0f
    private var lastFingerY = 0f
    private var activeFingerPointerId = MotionEvent.INVALID_POINTER_ID

    private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
        color = 0x88333333.toInt()
    }
    private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x18000000
    }

    init {
        setBackgroundColor(Color.WHITE)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun updateToolConfig(
        activeTool: ActiveTool,
        pencilColorArgb: Int,
        pencilWidthPx: Float,
        eraserMode: EraserMode,
        eraserRadiusPx: Float
    ) {
        if (this.activeTool == activeTool &&
            this.pencilColorArgb == pencilColorArgb &&
            this.pencilWidthPx == pencilWidthPx &&
            this.eraserMode == eraserMode &&
            this.eraserRadiusPx == eraserRadiusPx
        ) {
            return
        }
        this.activeTool = activeTool
        this.pencilColorArgb = pencilColorArgb
        this.pencilWidthPx = pencilWidthPx
        this.eraserMode = eraserMode
        this.eraserRadiusPx = eraserRadiusPx
        invalidate()
    }

    fun loadNotebookState(
        strokes: List<Stroke>,
        savedContentHeightPx: Float,
        savedScrollOffsetY: Float,
        notebookId: String = Stroke.DEFAULT_NOTEBOOK_ID
    ) {
        scroller.abortAnimation()
        isDrawingStroke = false
        isErasingGesture = false
        activeRawPoints.clear()
        gestureErasedStrokes.clear()
        gesturePartialOriginalMap.clear()
        gesturePartialCurrentIds.clear()
        activeStylusId = MotionEvent.INVALID_POINTER_ID
        activeFingerPointerId = MotionEvent.INVALID_POINTER_ID
        isFingerScrolling = false

        currentNotebookId = notebookId
        spatialIndex.clear()
        spatialIndex.addAll(strokes)
        tileCache.invalidateAll()

        val minHeight = max(height.toFloat(), 1f)
        val maxStrokeY = spatialIndex.getMaxY()
        contentHeightPx = max(minHeight, max(savedContentHeightPx, maxStrokeY + minHeight * 0.5f))
        scrollOffsetY = savedScrollOffsetY.coerceIn(0f, max(0f, contentHeightPx - minHeight))
        invalidate()
    }

    fun commitActiveStrokeIfAny() {
        if (isErasingGesture) {
            commitEraserGesture()
            invalidate()
        } else if (isDrawingStroke) {
            commitPencilStroke()
        }
    }

    fun applyExternalStrokesReplaced(
        strokesToRemove: List<Stroke>,
        strokesToAdd: List<Stroke>,
        overrideContentHeight: Float? = null,
        overrideScrollY: Float? = null
    ) {
        var minDirtyY = Float.POSITIVE_INFINITY
        var maxDirtyY = Float.NEGATIVE_INFINITY

        for (i in strokesToRemove.indices) {
            val s = strokesToRemove[i]
            spatialIndex.remove(s.id)
            minDirtyY = min(minDirtyY, s.minY)
            maxDirtyY = max(maxDirtyY, s.maxY)
        }
        for (i in strokesToAdd.indices) {
            val s = strokesToAdd[i]
            spatialIndex.add(s)
            minDirtyY = min(minDirtyY, s.minY)
            maxDirtyY = max(maxDirtyY, s.maxY)
        }

        if (minDirtyY <= maxDirtyY) {
            tileCache.invalidateRange(minDirtyY, maxDirtyY)
        }

        if (overrideContentHeight != null) {
            contentHeightPx = max(height.toFloat(), overrideContentHeight)
        }
        if (overrideScrollY != null) {
            scrollOffsetY = overrideScrollY.coerceIn(0f, max(0f, contentHeightPx - height.toFloat()))
        }
        invalidate()
    }

    fun clearAllStrokes(resetScroll: Boolean = true) {
        spatialIndex.clear()
        tileCache.invalidateAll()
        contentHeightPx = max(height.toFloat(), 1f)
        if (resetScroll) {
            scroller.abortAnimation()
            scrollOffsetY = 0f
        }
        invalidate()
    }

    fun currentStrokesSnapshot(): List<Stroke> = spatialIndex.allStrokes()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        tileCache.configureWidth(w)
        if (contentHeightPx < h.toFloat()) {
            contentHeightPx = h.toFloat()
        }
        scrollOffsetY = scrollOffsetY.coerceIn(0f, max(0f, contentHeightPx - h.toFloat()))
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            val maxScroll = max(0f, contentHeightPx - height.toFloat())
            scrollOffsetY = scroller.currY.toFloat().coerceIn(0f, maxScroll)
            postInvalidateOnAnimation()
            if (scroller.isFinished) {
                listener?.onScrollSettled(scrollOffsetY, contentHeightPx)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val viewWidth = width
        val viewHeight = height
        if (viewWidth <= 0 || viewHeight <= 0) return

        // 1. Draw cached committed stroke bands covering [scrollOffsetY, scrollOffsetY + viewHeight]
        val topDocY = scrollOffsetY
        val bottomDocY = scrollOffsetY + viewHeight
        val bandHeight = tileCache.bandHeight()
        val firstBand = tileCache.bandForY(topDocY).coerceAtLeast(0)
        val lastBand = tileCache.bandForY(bottomDocY).coerceAtLeast(firstBand)

        for (band in firstBand..lastBand) {
            val bitmap = tileCache.getOrRenderBand(band, spatialIndex, renderer)
            if (bitmap != null && !bitmap.isRecycled) {
                val bandTopDocY = band * bandHeight.toFloat()
                val screenY = bandTopDocY - scrollOffsetY
                canvas.drawBitmap(bitmap, 0f, screenY, null)
            }
        }

        // 2. Draw active in-progress stroke directly on top for zero-lag ink
        if (isDrawingStroke && activeRawPoints.isNotEmpty()) {
            renderer.drawPoints(
                canvas = canvas,
                points = activeRawPoints,
                colorArgb = pencilColorArgb,
                baseWidthPx = pencilWidthPx,
                offsetY = scrollOffsetY
            )
        }

        // 3. Draw eraser cursor if hovering or actively erasing
        val showEraserCursor = (isErasingGesture && activeViewX >= 0f) ||
            (isStylusHovering && (activeTool == ActiveTool.ERASER || isTemporaryEraserActive) && hoverViewX >= 0f)

        if (showEraserCursor) {
            val cx = if (isErasingGesture) activeViewX else hoverViewX
            val cy = if (isErasingGesture) activeViewY else hoverViewY
            canvas.drawCircle(cx, cy, eraserRadiusPx, cursorFillPaint)
            canvas.drawCircle(cx, cy, eraserRadiusPx, cursorStrokePaint)
        }
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)
        if (toolType != MotionEvent.TOOL_TYPE_STYLUS && toolType != MotionEvent.TOOL_TYPE_ERASER) {
            return super.onHoverEvent(event)
        }

        lastStylusEventTimeMs = SystemClock.uptimeMillis()
        val sideButtonHeld = isStylusSideButtonHeld(event) || toolType == MotionEvent.TOOL_TYPE_ERASER

        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE -> {
                isStylusHovering = true
                hoverViewX = event.x
                hoverViewY = event.y
                updateTemporaryEraserState(sideButtonHeld && activeTool != ActiveTool.ERASER)
                if (activeTool == ActiveTool.ERASER || isTemporaryEraserActive) {
                    invalidate()
                }
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                isStylusHovering = false
                hoverViewX = -1f
                hoverViewY = -1f
                if (!isStylusDown) {
                    updateTemporaryEraserState(false)
                }
                invalidate()
            }
        }
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)
        if (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER) {
            val action = event.actionMasked
            if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) {
                lastStylusEventTimeMs = SystemClock.uptimeMillis()
                val sideButtonHeld = isStylusSideButtonHeld(event) || toolType == MotionEvent.TOOL_TYPE_ERASER
                updateTemporaryEraserState(sideButtonHeld && activeTool != ActiveTool.ERASER)
                invalidate()
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val toolType = event.getToolType(pointerIndex)

        if (isStylusDown) {
            val index = event.findPointerIndex(activeStylusId)
            if (index < 0) return true
            // A finger may enter or leave while the pen is still writing.
            if ((action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) &&
                pointerIndex != index) return true
            return handleStylusEvent(event, index)
        }

        if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) &&
            (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER)) {
            if (isReadOnly) {
                listener?.onReadOnlyWriteAttempted()
                return true
            }
            activeStylusId = event.getPointerId(pointerIndex)
            return handleStylusEvent(event, pointerIndex)
        }

        if (toolType == MotionEvent.TOOL_TYPE_FINGER) {
            return handleFingerEvent(event, action)
        }

        // Ignore palm or unknown tool types
        return false
    }

    private fun handleStylusEvent(event: MotionEvent, index: Int): Boolean {
        lastStylusEventTimeMs = SystemClock.uptimeMillis()
        val action = event.actionMasked

        // Cancel any ongoing finger scroll immediately when stylus touches the screen
        if (activeFingerPointerId != MotionEvent.INVALID_POINTER_ID || !scroller.isFinished) {
            isFingerScrolling = false
            activeFingerPointerId = MotionEvent.INVALID_POINTER_ID
            scroller.abortAnimation()
            recycleVelocityTracker()
        }

        val sideButtonOrEraserEnd = isStylusSideButtonHeld(event) || event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
        val effectiveEraser = activeTool == ActiveTool.ERASER || sideButtonOrEraserEnd
        updateTemporaryEraserState(sideButtonOrEraserEnd && activeTool != ActiveTool.ERASER)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    requestUnbufferedDispatch(event)
                }
                listener?.onCanvasTappedWhileUnpinned()

                activeViewX = event.getX(index)
                activeViewY = event.getY(index)

                if (effectiveEraser) {
                    beginEraserGesture(event.getX(index), event.getY(index) + scrollOffsetY)
                } else {
                    beginPencilStroke(event, index)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                activeViewX = event.getX(index)
                activeViewY = event.getY(index)

                if (effectiveEraser) {
                    if (!isErasingGesture) {
                        // Switched mid-stroke via side button press
                        if (isDrawingStroke) {
                            commitPencilStroke()
                        }
                        beginEraserGesture(event.getX(index), event.getY(index) + scrollOffsetY)
                    }
                    continueEraserGesture(event, index)
                } else {
                    if (isErasingGesture) {
                        // Side button released mid-drag -> switch back to pencil seamlessly
                        commitEraserGesture()
                        beginPencilStroke(event, index)
                    } else if (isDrawingStroke) {
                        appendPencilSamples(event, index)
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                activeStylusId = MotionEvent.INVALID_POINTER_ID
                activeViewX = -1f
                activeViewY = -1f

                if (isErasingGesture) {
                    commitEraserGesture()
                } else if (isDrawingStroke) {
                    appendPencilSamples(event, index)
                    commitPencilStroke()
                }

                if (!isStylusHovering) {
                    updateTemporaryEraserState(false)
                }
                invalidate()
                return true
            }
        }
        return true
    }

    private fun handleFingerEvent(event: MotionEvent, action: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val isCanceled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (event.flags and MotionEvent.FLAG_CANCELED) != 0
        val isPalmSize = event.touchMajor > palmMajorThresholdPx

        // Robust palm & accidental touch rejection
        if (isStylusDown ||
            isStylusHovering ||
            (now - lastStylusEventTimeMs) < 220L ||
            isCanceled ||
            event.pointerCount > 1 ||
            isPalmSize
        ) {
            if (isFingerScrolling) {
                isFingerScrolling = false
                activeFingerPointerId = MotionEvent.INVALID_POINTER_ID
                recycleVelocityTracker()
            }
            return false
        }

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(event)

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) {
                    scroller.abortAnimation()
                }
                activeFingerPointerId = event.getPointerId(0)
                fingerDownY = event.y
                lastFingerY = event.y
                isFingerScrolling = false
                listener?.onCanvasTappedWhileUnpinned()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val pointerIdx = event.findPointerIndex(activeFingerPointerId)
                if (pointerIdx < 0) return false
                val y = event.getY(pointerIdx)
                val dy = lastFingerY - y

                if (!isFingerScrolling && abs(y - fingerDownY) > touchSlop) {
                    isFingerScrolling = true
                }

                if (isFingerScrolling) {
                    scrollByVerticalDelta(dy)
                }
                lastFingerY = y
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (isFingerScrolling) {
                    velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val vy = velocityTracker?.getYVelocity(activeFingerPointerId)?.toInt() ?: 0
                    if (abs(vy) > minFlingVelocity) {
                        val maxScroll = max(0f, contentHeightPx - height.toFloat()).toInt()
                        scroller.fling(
                            0,
                            scrollOffsetY.toInt(),
                            0,
                            -vy,
                            0,
                            0,
                            0,
                            maxScroll
                        )
                        postInvalidateOnAnimation()
                    } else {
                        listener?.onScrollSettled(scrollOffsetY, contentHeightPx)
                    }
                }
                isFingerScrolling = false
                activeFingerPointerId = MotionEvent.INVALID_POINTER_ID
                recycleVelocityTracker()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                isFingerScrolling = false
                activeFingerPointerId = MotionEvent.INVALID_POINTER_ID
                recycleVelocityTracker()
                return false
            }
        }
        return false
    }

    private fun scrollByVerticalDelta(dy: Float) {
        val maxScroll = max(0f, contentHeightPx - height.toFloat())
        val newScroll = (scrollOffsetY + dy).coerceIn(0f, maxScroll)
        if (newScroll != scrollOffsetY) {
            scrollOffsetY = newScroll
            invalidate()
        }
    }

    private fun beginPencilStroke(event: MotionEvent, index: Int) {
        isDrawingStroke = true
        activeRawPoints.clear()
        appendPencilSamples(event, index)
        invalidate()
    }

    private fun appendPencilSamples(event: MotionEvent, index: Int) {
        val historySize = event.historySize
        for (h in 0 until historySize) {
            val hx = event.getHistoricalX(index, h).coerceIn(0f, width.toFloat())
            val hy = (event.getHistoricalY(index, h) + scrollOffsetY).coerceAtLeast(0f)
            val hp = event.getHistoricalPressure(index, h)
            val ht = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, index, h)
            activeRawPoints.add(StrokePoint(x = hx, y = hy, pressure = hp, tilt = ht))
        }
        val x = event.getX(index).coerceIn(0f, width.toFloat())
        val y = (event.getY(index) + scrollOffsetY).coerceAtLeast(0f)
        val p = event.getPressure(index)
        val t = event.getAxisValue(MotionEvent.AXIS_TILT, index)
        activeRawPoints.add(StrokePoint(x = x, y = y, pressure = p, tilt = t))
        invalidate()
    }

    private fun commitPencilStroke() {
        isDrawingStroke = false
        if (activeRawPoints.isEmpty()) return

        val smoothed = StrokeGeometry.smoothAndInterpolate(activeRawPoints)
        activeRawPoints.clear()

        val stroke = Stroke.fromPoints(
            id = UUID.randomUUID().toString(),
            points = smoothed,
            colorArgb = pencilColorArgb,
            baseWidthPx = pencilWidthPx,
            notebookId = currentNotebookId
        )

        spatialIndex.add(stroke)
        tileCache.invalidateRange(stroke.minY, stroke.maxY)

        // Automatically extend infinite canvas downward as user writes near bottom
        val thresholdY = contentHeightPx - height * 0.6f
        if (stroke.maxY > thresholdY) {
            contentHeightPx = max(contentHeightPx, stroke.maxY + height * 0.85f)
        }

        listener?.onStrokeCommitted(stroke, contentHeightPx, scrollOffsetY)
        invalidate()
    }

    private fun beginEraserGesture(docX: Float, docY: Float) {
        isErasingGesture = true
        gestureErasedStrokes.clear()
        gesturePartialOriginalMap.clear()
        gesturePartialCurrentIds.clear()
        lastEraseDocX = docX
        lastEraseDocY = docY
        performEraseAt(docX, docY)
        invalidate()
    }

    private fun continueEraserGesture(event: MotionEvent, index: Int) {
        val historySize = event.historySize
        for (h in 0 until historySize) {
            val hx = event.getHistoricalX(index, h)
            val hy = event.getHistoricalY(index, h) + scrollOffsetY
            interpolateErase(lastEraseDocX, lastEraseDocY, hx, hy)
            lastEraseDocX = hx
            lastEraseDocY = hy
        }
        val currX = event.getX(index)
        val currY = event.getY(index) + scrollOffsetY
        interpolateErase(lastEraseDocX, lastEraseDocY, currX, currY)
        lastEraseDocX = currX
        lastEraseDocY = currY
        invalidate()
    }

    private fun interpolateErase(x0: Float, y0: Float, x1: Float, y1: Float) {
        val step = max(6f, eraserRadiusPx * 0.4f)
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist <= step) {
            performEraseAt(x1, y1)
            return
        }
        val steps = (dist / step).toInt().coerceIn(1, 20)
        for (i in 1..steps) {
            val t = i.toFloat() / steps.toFloat()
            performEraseAt(x0 + dx * t, y0 + dy * t)
        }
    }

    private fun performEraseAt(docX: Float, docY: Float) {
        if (eraserMode == EraserMode.STROKE) {
            val hits = spatialIndex.hitTest(docX, docY, eraserRadiusPx)
            for (i in hits.indices) {
                val stroke = hits[i]
                spatialIndex.remove(stroke.id)
                tileCache.invalidateRange(stroke.minY, stroke.maxY)
                gestureErasedStrokes.add(stroke)
            }
        } else {
            val candidates = spatialIndex.queryRange(docY - eraserRadiusPx, docY + eraserRadiusPx)
            val result = PartialEraserEngine.erase(candidates, docX, docY, eraserRadiusPx) ?: return
            for (i in result.removedStrokes.indices) {
                val rem = result.removedStrokes[i]
                spatialIndex.remove(rem.id)
                tileCache.invalidateRange(rem.minY, rem.maxY)
                if (!gesturePartialCurrentIds.remove(rem.id)) {
                    // Original stroke from before this gesture started
                    gesturePartialOriginalMap.putIfAbsent(rem.id, rem)
                }
            }
            for (i in result.addedStrokes.indices) {
                val add = result.addedStrokes[i]
                spatialIndex.add(add)
                tileCache.invalidateRange(add.minY, add.maxY)
                gesturePartialCurrentIds.add(add.id)
            }
        }
    }

    private fun commitEraserGesture() {
        isErasingGesture = false
        if (eraserMode == EraserMode.STROKE) {
            if (gestureErasedStrokes.isNotEmpty()) {
                listener?.onStrokesErased(
                    removed = gestureErasedStrokes.toList(),
                    contentHeightPx = contentHeightPx,
                    scrollOffsetY = scrollOffsetY
                )
                gestureErasedStrokes.clear()
            }
        } else {
            if (gesturePartialOriginalMap.isNotEmpty()) {
                val addedFinal = ArrayList<Stroke>(gesturePartialCurrentIds.size)
                for (id in gesturePartialCurrentIds) {
                    spatialIndex.getById(id)?.let { addedFinal.add(it) }
                }
                listener?.onPartialEraseCommitted(
                    removedOriginal = gesturePartialOriginalMap.values.toList(),
                    addedSplit = addedFinal,
                    contentHeightPx = contentHeightPx,
                    scrollOffsetY = scrollOffsetY
                )
                gesturePartialOriginalMap.clear()
                gesturePartialCurrentIds.clear()
            }
        }
    }

    private fun isStylusSideButtonHeld(event: MotionEvent): Boolean {
        val state = event.buttonState
        return (state and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0 ||
            (state and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0
    }

    private fun updateTemporaryEraserState(active: Boolean) {
        if (isTemporaryEraserActive != active) {
            isTemporaryEraserActive = active
            listener?.onTemporaryEraserChanged(active)
        }
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        recycleVelocityTracker()
        tileCache.clearAll()
    }
}
