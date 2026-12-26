package com.notes.handwriting.qa

import com.notes.handwriting.data.local.NotebookDao
import com.notes.handwriting.data.local.NotebookEntity
import com.notes.handwriting.data.local.NotebookRepository
import com.notes.handwriting.data.local.NotebookSummary
import com.notes.handwriting.data.local.StrokeEntity
import com.notes.handwriting.engine.HistoryManager
import com.notes.handwriting.engine.HistoryOperation
import com.notes.handwriting.engine.PartialEraserEngine
import com.notes.handwriting.engine.StrokeRenderer
import com.notes.handwriting.model.EraserThicknessPreset
import com.notes.handwriting.model.PencilThicknessPreset
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Non-destructive QA audit tests verifying persistence round-trip integrity,
 * HistoryManager completeness, and reproducing static-analysis defects in existing code.
 */
class QaDefectAndPersistenceAuditTest {

    private class FakeNotebookDao : NotebookDao {
        val notebooks = ConcurrentHashMap<String, NotebookEntity>()
        val strokes = ConcurrentHashMap<String, StrokeEntity>()
        @Volatile var lastLatch: CountDownLatch? = null

        override suspend fun getNotebook(notebookId: String): NotebookEntity? = notebooks[notebookId]

        override suspend fun getNotebookSummaries(): List<NotebookSummary> =
            notebooks.values
                .sortedByDescending { it.updatedAt }
                .map { n ->
                    NotebookSummary(
                        id = n.id,
                        title = n.title,
                        contentHeightPx = n.contentHeightPx,
                        scrollOffsetY = n.scrollOffsetY,
                        createdAt = n.createdAt,
                        updatedAt = n.updatedAt,
                        strokeCount = strokes.values.count { it.notebookId == n.id }
                    )
                }

        override suspend fun upsertNotebook(notebook: NotebookEntity) {
            notebooks[notebook.id] = notebook
            lastLatch?.countDown()
        }

        override suspend fun updateNotebookViewport(
            notebookId: String,
            contentHeightPx: Float,
            scrollOffsetY: Float,
            updatedAt: Long
        ): Int {
            val existing = notebooks[notebookId] ?: return 0
            notebooks[notebookId] = existing.copy(
                contentHeightPx = contentHeightPx,
                scrollOffsetY = scrollOffsetY,
                updatedAt = updatedAt
            )
            lastLatch?.countDown()
            return 1
        }

        override suspend fun updateNotebookTitle(notebookId: String, title: String, updatedAt: Long) {
            val existing = notebooks[notebookId] ?: return
            notebooks[notebookId] = existing.copy(title = title, updatedAt = updatedAt)
        }

        override suspend fun deleteNotebookById(notebookId: String) {
            notebooks.remove(notebookId)
        }

        override suspend fun getAllStrokes(notebookId: String): List<StrokeEntity> =
            strokes.values.filter { it.notebookId == notebookId }.sortedBy { it.createdAt }

        override suspend fun getStrokesPage(notebookId: String, limit: Int, offset: Int): List<StrokeEntity> =
            strokes.values
                .filter { it.notebookId == notebookId }
                .sortedWith(compareBy<StrokeEntity> { it.createdAt }.thenBy { it.id })
                .drop(offset)
                .take(limit)

        override suspend fun getStrokesInRange(notebookId: String, topY: Float, bottomY: Float): List<StrokeEntity> =
            strokes.values
                .filter { it.notebookId == notebookId && it.maxY >= topY && it.minY <= bottomY }
                .sortedBy { it.createdAt }

        override suspend fun insertStroke(stroke: StrokeEntity) {
            strokes[stroke.id] = stroke
        }

        override suspend fun insertStrokes(strokes: List<StrokeEntity>) {
            for (s in strokes) this.strokes[s.id] = s
        }

        override suspend fun deleteStrokesByIds(strokeIds: List<String>) {
            for (id in strokeIds) strokes.remove(id)
        }

        override suspend fun deleteAllStrokes(notebookId: String) {
            val keys = strokes.values.filter { it.notebookId == notebookId }.map { it.id }
            for (k in keys) strokes.remove(k)
        }

        override suspend fun replaceStrokes(deleteIds: List<String>, insertStrokes: List<StrokeEntity>) {
            if (deleteIds.isNotEmpty()) deleteStrokesByIds(deleteIds)
            if (insertStrokes.isNotEmpty()) insertStrokes(insertStrokes)
        }
    }

    @Test
    fun immediateReloadObservesEveryPreviouslyQueuedWriteInOrder() = runBlocking {
        val repository = NotebookRepository(FakeNotebookDao())
        val first = Stroke.fromPoints("first", listOf(StrokePoint(1f, 1f, 0.5f)), 0, 1f)
        val last = Stroke.fromPoints("last", listOf(StrokePoint(2f, 2f, 0.5f)), 0, 1f)

        repeat(25) {
            repository.saveStrokeAsync(first, 1000f, 100f)
            repository.deleteAllStrokesAsync(contentHeightPx = 0f)
            repository.saveStrokeAsync(last, 1800f, 400f)
            repository.saveViewportStateAsync(contentHeightPx = 2400f, scrollOffsetY = 520f)
            val snapshot = repository.loadNotebook(defaultHeightPx = 0f)
            assertEquals(listOf(last.id), snapshot.strokes.map { it.id })
            assertEquals(2400f, snapshot.contentHeightPx, 0f)
            assertEquals(520f, snapshot.scrollOffsetY, 0f)
        }
    }

    @Test
    fun persistenceRoundTripPreservesMetadataAndHandlesDeleteAll() = runBlocking {
        val dao = FakeNotebookDao()
        val repo = NotebookRepository(dao)

        val original = Stroke.fromPoints(
            id = "qa_s1",
            points = listOf(
                StrokePoint(10.5f, 25.25f, 0.35f, 0.12f),
                StrokePoint(80.75f, 95.5f, 0.88f, 0.45f),
                StrokePoint(150.0f, 120.0f, 0.62f, 0.31f)
            ),
            colorArgb = 0xFFD93025.toInt(),
            baseWidthPx = 7.5f,
            createdAt = 1000L
        )

        dao.lastLatch = CountDownLatch(1)
        repo.saveStrokeAsync(original, contentHeightPx = 3500f, scrollOffsetY = 420f)
        assertTrue("saveStrokeAsync timed out", dao.lastLatch!!.await(3, TimeUnit.SECONDS))

        val loaded1 = repo.loadNotebook(defaultHeightPx = 1000f)
        assertEquals(3500f, loaded1.contentHeightPx, 0.001f)
        assertEquals(420f, loaded1.scrollOffsetY, 0.001f)
        assertEquals(1, loaded1.strokes.size)
        val restored = loaded1.strokes[0]
        assertEquals(original.id, restored.id)
        assertEquals(original.colorArgb, restored.colorArgb)
        assertEquals(original.baseWidthPx, restored.baseWidthPx, 0.001f)
        assertEquals(original.points, restored.points)
        assertEquals(original.minX, restored.minX, 0.001f)
        assertEquals(original.maxY, restored.maxY, 0.001f)

        // Simulate partial erase replacement
        val splitLeft = Stroke.fromPoints("qa_s1_l", listOf(original.points[0]), original.colorArgb, original.baseWidthPx, createdAt = 1000L)
        val splitRight = Stroke.fromPoints("qa_s1_r", listOf(original.points[2]), original.colorArgb, original.baseWidthPx, createdAt = 1001L)
        dao.lastLatch = CountDownLatch(1)
        repo.replaceStrokesAsync(listOf("qa_s1"), listOf(splitLeft, splitRight), contentHeightPx = 3500f, scrollOffsetY = 500f)
        assertTrue("replaceStrokesAsync timed out", dao.lastLatch!!.await(3, TimeUnit.SECONDS))

        val loaded2 = repo.loadNotebook(defaultHeightPx = 1000f)
        assertEquals(2, loaded2.strokes.size)
        assertEquals(500f, loaded2.scrollOffsetY, 0.001f)
        println("[QA_AUDIT] persistence_roundtrip=PASS partial_replace_count=${loaded2.strokes.size} scroll=${loaded2.scrollOffsetY}")

        // Viewport update
        dao.lastLatch = CountDownLatch(1)
        repo.saveViewportStateAsync(contentHeightPx = 4200f, scrollOffsetY = 900f)
        assertTrue("saveViewportStateAsync timed out", dao.lastLatch!!.await(3, TimeUnit.SECONDS))
        val loaded3 = repo.loadNotebook(defaultHeightPx = 1000f)
        assertEquals(4200f, loaded3.contentHeightPx, 0.001f)
        assertEquals(900f, loaded3.scrollOffsetY, 0.001f)

        // Delete all resets scroll to 0
        dao.lastLatch = CountDownLatch(1)
        repo.deleteAllStrokesAsync(contentHeightPx = 0f)
        assertTrue("deleteAllStrokesAsync timed out", dao.lastLatch!!.await(3, TimeUnit.SECONDS))
        val loaded4 = repo.loadNotebook(defaultHeightPx = 1000f)
        assertTrue(loaded4.strokes.isEmpty())
        assertEquals(0f, loaded4.scrollOffsetY, 0.001f)
        println("[QA_AUDIT] delete_all_reset_scroll=PASS remaining=${loaded4.strokes.size} scroll=${loaded4.scrollOffsetY}")
    }

    @Test
    fun historyManagerSupportsAllFourOperationTypesAndCap150() {
        val history = HistoryManager(maxOperations = 150)
        val s1 = Stroke.fromPoints("h1", listOf(StrokePoint(0f, 0f, 0.5f), StrokePoint(10f, 10f, 0.5f)), 0xFF000000.toInt(), 4f)
        val s2 = Stroke.fromPoints("h2", listOf(StrokePoint(20f, 0f, 0.5f), StrokePoint(30f, 10f, 0.5f)), 0xFF1A73E8.toInt(), 6f)

        history.push(HistoryOperation.AddStroke(s1))
        history.push(HistoryOperation.EraseStrokes(listOf(s1)))
        history.push(HistoryOperation.PartialErase(listOf(s1), listOf(s2)))
        history.push(HistoryOperation.EraseAll(listOf(s2), previousContentHeightPx = 4000f, previousScrollOffsetY = 800f))

        assertTrue(history.popUndo() is HistoryOperation.EraseAll)
        assertTrue(history.popUndo() is HistoryOperation.PartialErase)
        assertTrue(history.popUndo() is HistoryOperation.EraseStrokes)
        assertTrue(history.popUndo() is HistoryOperation.AddStroke)
        assertFalse(history.canUndo)
        assertEquals(4, history.redoCount)

        assertTrue(history.popRedo() is HistoryOperation.AddStroke)
        assertTrue(history.popRedo() is HistoryOperation.EraseStrokes)
        assertTrue(history.popRedo() is HistoryOperation.PartialErase)
        assertTrue(history.popRedo() is HistoryOperation.EraseAll)
        assertFalse(history.canRedo)

        // Cap check
        repeat(200) { idx ->
            history.push(HistoryOperation.AddStroke(s1.copy(id = "cap_$idx")))
        }
        assertEquals(150, history.undoCount)
        println("[QA_AUDIT] history_all_ops_and_cap_150=PASS undoCount=${history.undoCount}")
    }

    @Test
    fun partialEraserPreservesBothSidesOfSparseTwoPointStroke() {
        val twoPointStroke = Stroke.fromPoints(
            id = "sparse_2pt",
            points = listOf(StrokePoint(0f, 100f, 0.5f), StrokePoint(200f, 100f, 0.5f)),
            colorArgb = 0xFF000000.toInt(),
            baseWidthPx = 4f,
            createdAt = 500L
        )
        val result = PartialEraserEngine.erase(listOf(twoPointStroke), cx = 100f, cy = 100f, radius = 15f)
        assertNotNull(result)
        assertEquals(listOf("sparse_2pt"), result!!.removedStrokes.map { it.id })
        assertEquals(2, result.addedStrokes.size)
        val (left, right) = result.addedStrokes
        assertEquals(twoPointStroke.points.first(), left.points.first())
        assertEquals(83.6f, left.points.last().x, 0.001f)
        assertEquals(116.4f, right.points.first().x, 0.001f)
        assertEquals(twoPointStroke.points.last(), right.points.last())
    }

    @Test
    fun partialEraserPreservesOriginalCreatedAtWithoutCollision() {
        val pts = (0..20).map { i -> StrokePoint(i * 10f, 100f, 0.6f) }
        val strokeA = Stroke.fromPoints("stroke_A", pts, 0xFF000000.toInt(), 4f, createdAt = 1000L)
        val strokeB = Stroke.fromPoints("stroke_B", pts, 0xFFD93025.toInt(), 4f, createdAt = 1001L)

        val result = PartialEraserEngine.erase(listOf(strokeA), cx = 100f, cy = 100f, radius = 15f)
        assertNotNull(result)
        assertEquals(2, result!!.addedStrokes.size)
        assertTrue(result.addedStrokes.all { it.createdAt == strokeA.createdAt })
        assertNotEquals(strokeB.createdAt, result.addedStrokes[1].createdAt)
    }

    @Test
    fun strokeEntityEqualsAndHashCodeIncludeAllPersistedFields() {
        val base = Stroke.fromPoints("e1", listOf(StrokePoint(0f, 0f, 0.5f)), 0xFF000000.toInt(), 4f, createdAt = 100L)
        val entity1 = StrokeEntity.fromDomain(base)
        val entitySame = entity1.copy()
        val entityDiffTime = entity1.copy(createdAt = 200L)
        val entityDiffBounds = entity1.copy(minX = -999f, maxX = 999f)

        assertEquals(entity1, entitySame)
        assertEquals(entity1.hashCode(), entitySame.hashCode())
        assertNotEquals(entity1, entityDiffTime)
        assertNotEquals(entity1.hashCode(), entityDiffTime.hashCode())
        assertNotEquals(entity1, entityDiffBounds)
    }

    @Test
    fun multiNotebookCreateListRenameSwitchAndDeleteIsolatesStrokes() = runBlocking {
        val repo = NotebookRepository(FakeNotebookDao())
        val first = repo.loadNotebook(Stroke.DEFAULT_NOTEBOOK_ID, defaultHeightPx = 1000f)
        val s1 = Stroke.fromPoints("s1", listOf(StrokePoint(10f, 20f, 0.5f)), 0xFF111111.toInt(), 4f, notebookId = first.notebookId)
        repo.saveStrokeAsync(s1, contentHeightPx = 1500f, scrollOffsetY = 120f)

        val second = repo.createNotebook("Meeting Notes")
        val s2 = Stroke.fromPoints("s2", listOf(StrokePoint(50f, 60f, 0.7f)), 0xFF1A73E8.toInt(), 6f, notebookId = second.id)
        repo.saveStrokeAsync(s2, contentHeightPx = 2200f, scrollOffsetY = 300f)

        repo.renameNotebook(second.id, "Sprint Review")
        val summaries = repo.listNotebooks()
        assertEquals(2, summaries.size)
        val renamed = summaries.first { it.id == second.id }
        assertEquals("Sprint Review", renamed.title)
        assertEquals(1, renamed.strokeCount)

        // Saving viewport preserves custom title
        repo.saveViewportStateAsync(second.id, contentHeightPx = 2600f, scrollOffsetY = 450f)
        val reloadedSecond = repo.loadNotebook(second.id, defaultHeightPx = 0f)
        assertEquals("Sprint Review", reloadedSecond.title)
        assertEquals(listOf("s2"), reloadedSecond.strokes.map { it.id })
        assertEquals(450f, reloadedSecond.scrollOffsetY, 0.01f)

        // Default notebook remains isolated
        val reloadedFirst = repo.loadNotebook(first.notebookId, defaultHeightPx = 0f)
        assertEquals(listOf("s1"), reloadedFirst.strokes.map { it.id })
        assertEquals(120f, reloadedFirst.scrollOffsetY, 0.01f)

        // Deleting second removes its strokes without affecting default
        repo.deleteNotebook(second.id)
        assertEquals(1, repo.listNotebooks().size)
        assertEquals(listOf("s1"), repo.loadNotebook(first.notebookId, defaultHeightPx = 0f).strokes.map { it.id })
    }

    @Test
    fun auditPhysicalStrokeAndEraserWidthsAtS24UltraPpi() {
        val s24UltraPpi = 505.0
        val pxPerMm = s24UltraPpi / 25.4
        val extraFineMinPx = StrokeRenderer.radiusFor(0.05f, 0f, PencilThicknessPreset.EXTRA_FINE.widthPx) * 2f
        val fineMinPx = StrokeRenderer.radiusFor(0.05f, 0f, PencilThicknessPreset.FINE.widthPx) * 2f
        val fineMidPx = StrokeRenderer.radiusFor(0.5f, 0f, PencilThicknessPreset.FINE.widthPx) * 2f
        val medEraserDiaPx = EraserThicknessPreset.MEDIUM.radiusPx * 2f

        println(
            "[QA_AUDIT] s24_ultra_physical_sizes pxPerMm=%.2f extraFineMin=%.3fmm (%.2fpx) fineMin=%.3fmm (%.2fpx) fineMid=%.3fmm (%.2fpx) medEraserDiameter=%.2fmm (%.0fpx)"
                .format(
                    pxPerMm,
                    extraFineMinPx / pxPerMm, extraFineMinPx,
                    fineMinPx / pxPerMm, fineMinPx,
                    fineMidPx / pxPerMm, fineMidPx,
                    medEraserDiaPx / pxPerMm, medEraserDiaPx
                )
        )
    }

    @Test
    fun strokeRendererPressureAndTiltAreMonotonic() {
        val rLow = StrokeRenderer.radiusFor(0.05f, 0f, 7.5f)
        val rMid = StrokeRenderer.radiusFor(0.5f, 0f, 7.5f)
        val rHigh = StrokeRenderer.radiusFor(1.0f, 0f, 7.5f)
        val rTilted = StrokeRenderer.radiusFor(0.5f, 1.0f, 7.5f)

        assertTrue(rLow < rMid)
        assertTrue(rMid < rHigh)
        assertTrue(rTilted > rMid)
        println("[QA_AUDIT] renderer_pressure_tilt_monotonic=PASS rLow=%.2f rMid=%.2f rHigh=%.2f rTilted=%.2f".format(rLow, rMid, rHigh, rTilted))
    }
}
