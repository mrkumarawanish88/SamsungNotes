package com.notes.handwriting.qa

import com.notes.handwriting.data.local.StrokeBinaryCodec
import com.notes.handwriting.engine.PartialEraserEngine
import com.notes.handwriting.engine.SpatialStrokeIndex
import com.notes.handwriting.engine.StrokeGeometry
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import org.junit.Test
import kotlin.math.sin
import kotlin.system.measureNanoTime

/**
 * Non-destructive JVM stress benchmark measuring actual latency and memory growth
 * across 100, 1,000, 10,000, and 50,000 strokes.
 */
class QaStressBenchmarkTest {

    @Test
    fun benchmarkScaleTiers() {
        val tiers = listOf(100, 1_000, 10_000, 50_000)
        val rawPointsPerStroke = 40
        val viewportHeightPx = 3120f // Samsung Galaxy S24 Ultra QHD+ height
        val docWidthPx = 1440f       // Samsung Galaxy S24 Ultra QHD+ width
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)

        println("[QA_BENCHMARK] JVM maxHeapMb=%.1f rawPointsPerStroke=%d".format(maxHeapMb, rawPointsPerStroke))

        // Measure StrokeGeometry smoothing & point expansion on 100 realistic strokes
        val rawBatch = (0 until 100).map { i -> buildRawPoints(i, rawPointsPerStroke, docWidthPx) }
        var totalRawPts = 0L
        var totalSmoothedPts = 0L
        val smoothNs = measureNanoTime {
            for (raw in rawBatch) {
                totalRawPts += raw.size
                val smoothed = StrokeGeometry.smoothAndInterpolate(raw)
                totalSmoothedPts += smoothed.size
            }
        }
        val expansionRatio = totalSmoothedPts.toDouble() / totalRawPts.coerceAtLeast(1L)
        println(
            "[QA_BENCHMARK] StrokeGeometry.smoothAndInterpolate(100 strokes): totalMs=%.2f perStrokeMs=%.3f rawPts=%d smoothedPts=%d expansion=%.2fx"
                .format(smoothNs / 1e6, (smoothNs / 1e6) / 100.0, totalRawPts, totalSmoothedPts, expansionRatio)
        )

        // Note: SQLite CursorWindow limit on Android is 2 MiB (2,097,152 bytes)
        val cursorWindowBytes = 2L * 1024L * 1024L

        for (count in tiers) {
            try {
                runTier(count, rawPointsPerStroke, docWidthPx, viewportHeightPx, cursorWindowBytes)
            } catch (oom: OutOfMemoryError) {
                val usedMb = usedHeapMb()
                println("[QA_BENCHMARK] tier=%d OOM_REACHED usedHeapMb=%.1f maxHeapMb=%.1f msg=%s".format(count, usedMb, maxHeapMb, oom.message))
                System.gc()
            }
        }
    }

    private fun runTier(
        count: Int,
        pointsPerStroke: Int,
        docWidthPx: Float,
        viewportHeightPx: Float,
        cursorWindowBytes: Long
    ) {
        System.gc()
        Thread.sleep(50)
        val baselineMb = usedHeapMb()

        val strokes = ArrayList<Stroke>(count)
        for (i in 0 until count) {
            val pts = buildRawPoints(i, pointsPerStroke, docWidthPx)
            strokes.add(
                Stroke.fromPoints(
                    id = "s_$i",
                    points = pts,
                    colorArgb = 0xFF111111.toInt(),
                    baseWidthPx = 4.5f,
                    createdAt = 1_000_000L + i
                )
            )
        }
        val afterGenMb = usedHeapMb()

        val index = SpatialStrokeIndex(bandHeightPx = 512f)
        val addAllNs = measureNanoTime {
            index.addAll(strokes)
        }
        val afterIndexMb = usedHeapMb()
        val maxY = index.getMaxY()
        val midY = (maxY * 0.5f).coerceAtLeast(0f)

        // Warm up JIT slightly
        repeat(10) {
            index.queryRange(midY, midY + viewportHeightPx)
            index.hitTest(docWidthPx * 0.5f, midY + viewportHeightPx * 0.5f, 34f)
        }

        // queryRange averaged over 100 calls
        var visibleCount = 0
        val queryNs = measureNanoTime {
            repeat(100) {
                visibleCount = index.queryRange(midY, midY + viewportHeightPx).size
            }
        }

        // hitTest averaged over 100 calls
        val hitNs = measureNanoTime {
            repeat(100) {
                index.hitTest(docWidthPx * 0.5f, midY + viewportHeightPx * 0.5f, 34f)
            }
        }

        // allStrokes() (called on UI thread by HandwritingView.commitEraserGesture line 633)
        val allStrokeIters = if (count >= 50_000) 5 else 10
        var allCount = 0
        val allStrokesNs = measureNanoTime {
            repeat(allStrokeIters) {
                allCount = index.allStrokes().size
            }
        }

        // PartialEraserEngine on visible viewport candidates
        val candidates = index.queryRange(midY + viewportHeightPx * 0.5f - 34f, midY + viewportHeightPx * 0.5f + 34f)
        val partialEraseNs = measureNanoTime {
            repeat(20) {
                PartialEraserEngine.erase(candidates, docWidthPx * 0.5f, midY + viewportHeightPx * 0.5f, 34f)
            }
        }

        // StrokeBinaryCodec encode & decode across all strokes (simulating eager loadNotebook)
        var totalEncodedBytes = 0L
        val encodedBlobs = ArrayList<ByteArray>(count)
        val encodeNs = measureNanoTime {
            for (s in strokes) {
                val blob = StrokeBinaryCodec.encode(s.points)
                totalEncodedBytes += blob.size.toLong()
                encodedBlobs.add(blob)
            }
        }
        val decodeNs = measureNanoTime {
            for (blob in encodedBlobs) {
                StrokeBinaryCodec.decode(blob)
            }
        }
        val totalBlobMb = totalEncodedBytes / (1024.0 * 1024.0)
        val cursorWindowMultiple = totalEncodedBytes.toDouble() / cursorWindowBytes.toDouble()

        println(
            String.format(
                "[QA_BENCHMARK] tier=%d docHeightPx=%.0f baseHeapMb=%.1f genHeapMb=%.1f idxHeapMb=%.1f deltaIdxMb=%.1f " +
                    "addAllMs=%.2f queryAvgUs=%.1f visibleStrokes=%d hitTestAvgUs=%.1f allStrokesAvgMs=%.2f (n=%d) " +
                    "partialEraseAvgUs=%.1f encodeMs=%.2f decodeMs=%.2f blobMb=%.2f cursorWindowX=%.2fx",
                count,
                maxY,
                baselineMb,
                afterGenMb,
                afterIndexMb,
                afterIndexMb - baselineMb,
                addAllNs / 1e6,
                (queryNs / 1e3) / 100.0,
                visibleCount,
                (hitNs / 1e3) / 100.0,
                (allStrokesNs / 1e6) / allStrokeIters.toDouble(),
                allCount,
                (partialEraseNs / 1e3) / 20.0,
                encodeNs / 1e6,
                decodeNs / 1e6,
                totalBlobMb,
                cursorWindowMultiple
            )
        )

        encodedBlobs.clear()
        index.clear()
        strokes.clear()
    }

    private fun buildRawPoints(strokeIdx: Int, pointCount: Int, docWidthPx: Float): List<StrokePoint> {
        val baseY = strokeIdx * 25f
        val startX = 40f + (strokeIdx % 10) * 60f
        val spanX = (docWidthPx - startX - 40f).coerceAtMost(500f)
        val pts = ArrayList<StrokePoint>(pointCount)
        for (p in 0 until pointCount) {
            val t = p.toFloat() / (pointCount - 1).coerceAtLeast(1)
            val x = startX + spanX * t
            val y = baseY + sin(t * Math.PI * 3.0).toFloat() * 12f
            val pressure = 0.25f + 0.65f * t
            val tilt = 0.2f
            pts.add(StrokePoint(x = x, y = y, pressure = pressure, tilt = tilt))
        }
        return pts
    }

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }
}
