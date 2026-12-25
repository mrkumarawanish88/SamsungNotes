package com.notes.handwriting.data.local

import com.notes.handwriting.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeBinaryCodecTest {

    @Test
    fun `encode and decode preserves all stroke point fields`() {
        val points = listOf(
            StrokePoint(12.5f, 34.25f, 0.42f, 0.15f),
            StrokePoint(99.75f, 180.5f, 0.91f, 0.30f)
        )
        val bytes = StrokeBinaryCodec.encode(points)
        val decoded = StrokeBinaryCodec.decode(bytes)
        assertEquals(points, decoded)
    }

    @Test
    fun `decode handles empty or malformed bytes safely`() {
        assertTrue(StrokeBinaryCodec.decode(ByteArray(0)).isEmpty())
        assertTrue(StrokeBinaryCodec.decode(ByteArray(4)).isEmpty())
    }
}
