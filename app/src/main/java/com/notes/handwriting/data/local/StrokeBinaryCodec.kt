package com.notes.handwriting.data.local

import com.notes.handwriting.model.StrokePoint
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Compact binary codec for [StrokePoint] lists.
 * Format: [version: Int = 1][count: Int][x: Float, y: Float, pressure: Float, tilt: Float] * count
 */
object StrokeBinaryCodec {
    private const val VERSION = 1
    private const val HEADER_BYTES = 8
    private const val FLOATS_PER_POINT = 4
    private const val BYTES_PER_POINT = FLOATS_PER_POINT * 4

    fun encode(points: List<StrokePoint>): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_BYTES + points.size * BYTES_PER_POINT)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(VERSION)
        buffer.putInt(points.size)
        for (i in points.indices) {
            val p = points[i]
            buffer.putFloat(p.x)
            buffer.putFloat(p.y)
            buffer.putFloat(p.pressure)
            buffer.putFloat(p.tilt)
        }
        return buffer.array()
    }

    fun decode(bytes: ByteArray): List<StrokePoint> {
        if (bytes.size < HEADER_BYTES) return emptyList()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val version = buffer.getInt()
        if (version != VERSION) return emptyList()
        val count = buffer.getInt()
        if (count <= 0 || bytes.size < HEADER_BYTES + count * BYTES_PER_POINT) {
            return emptyList()
        }
        val result = ArrayList<StrokePoint>(count)
        for (i in 0 until count) {
            val x = buffer.getFloat()
            val y = buffer.getFloat()
            val pressure = buffer.getFloat()
            val tilt = buffer.getFloat()
            result.add(StrokePoint(x = x, y = y, pressure = pressure, tilt = tilt))
        }
        return result
    }
}
