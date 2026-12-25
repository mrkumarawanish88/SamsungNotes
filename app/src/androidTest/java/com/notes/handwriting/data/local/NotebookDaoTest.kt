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
}
