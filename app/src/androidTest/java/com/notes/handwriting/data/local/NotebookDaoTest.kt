package com.notes.handwriting.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotebookDaoTest {

    private lateinit var db: NotesDatabase
    private lateinit var dao: NotebookDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.notebookDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun saveAndRestoreNotebookAndStrokes() = runBlocking {
        val stroke = Stroke.fromPoints(
            id = "st1",
            points = listOf(StrokePoint(10f, 20f, 0.5f), StrokePoint(30f, 40f, 0.8f)),
            colorArgb = 0xFF111111.toInt(),
            baseWidthPx = 4.5f
        )
        dao.insertStroke(StrokeEntity.fromDomain(stroke))
        dao.upsertNotebook(NotebookEntity(Stroke.DEFAULT_NOTEBOOK_ID, 3000f, 450f, 12345L))

        val loadedNotebook = dao.getNotebook(Stroke.DEFAULT_NOTEBOOK_ID)
        val loadedStrokes = dao.getAllStrokes(Stroke.DEFAULT_NOTEBOOK_ID).map { it.toDomain() }

        assertNotNull(loadedNotebook)
        assertEquals(3000f, loadedNotebook!!.contentHeightPx)
        assertEquals(450f, loadedNotebook.scrollOffsetY)
        assertEquals(1, loadedStrokes.size)
        assertEquals(stroke.points, loadedStrokes[0].points)
    }

    @Test
    fun multiNotebookSummaryPreservesTitleAndDeletesOnlyTargetNotebook() = runBlocking {
        val n1 = NotebookEntity("n1", 1000f, 0f, 100L, title = "Work", createdAt = 100L)
        val n2 = NotebookEntity("n2", 2000f, 250f, 200L, title = "Personal", createdAt = 200L)
        dao.upsertNotebook(n1)
        dao.upsertNotebook(n2)

        val s1 = Stroke.fromPoints("s1", listOf(StrokePoint(1f, 2f, 0.5f)), 0xFF111111.toInt(), 4f, notebookId = "n1")
        val s2 = Stroke.fromPoints("s2", listOf(StrokePoint(3f, 4f, 0.6f)), 0xFF1A73E8.toInt(), 5f, notebookId = "n2")
        dao.insertStrokes(listOf(StrokeEntity.fromDomain(s1), StrokeEntity.fromDomain(s2)))

        dao.upsertViewportPreservingMetadata("n2", contentHeightPx = 2800f, scrollOffsetY = 400f, updatedAt = 300L)
        val summaries = dao.getNotebookSummaries()
        assertEquals(2, summaries.size)
        assertEquals("Personal", summaries[0].title)
        assertEquals(1, summaries[0].strokeCount)
        assertEquals(400f, summaries[0].scrollOffsetY)

        dao.deleteNotebookAndStrokes("n2")
        val remaining = dao.getNotebookSummaries()
        assertEquals(1, remaining.size)
        assertEquals("n1", remaining[0].id)
        assertEquals(1, dao.getStrokesPage("n1", limit = 50, offset = 0).size)
        assertEquals(0, dao.getStrokesPage("n2", limit = 50, offset = 0).size)
    }
}
