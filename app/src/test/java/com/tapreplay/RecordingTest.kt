package com.tapreplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingTest {
    private fun tap(start: Long, duration: Long = 80) =
        Stroke(start, duration, listOf(Point(100.5f, 200f)), 2400, 1080)

    private val recording = Recording.create("1", "Test", listOf(tap(5000), tap(6080), tap(9160, 1000)), 12160)

    @Test fun `lead-in is trimmed and the other timing is kept`() {
        assertEquals(300, recording.gapBefore(0))
        assertEquals(1000, recording.gapBefore(1))
        assertEquals(3000, recording.gapBefore(2))
        assertEquals(2000, recording.gapAfterLast())
    }

    @Test fun `a short lead-in is left alone`() {
        assertEquals(100, Recording.create("1", "Test", listOf(tap(100)), 500).gapBefore(0))
    }

    @Test fun `speed scales the waits but not the extra loop delay or the hold`() {
        val fast = recording.copy(speed = 2f, loopDelayMs = 700)
        assertEquals(500, fast.gapBefore(1))
        assertEquals(1700, fast.gapAfterLast())
        assertEquals(1000, fast.strokes[2].duration)
    }

    @Test fun `saving and loading gives the same recording`() {
        val swipe = Stroke(20, 300, listOf(Point(1f, 2f), Point(50.25f, 60f)), 1080, 2400)
        val original = recording.copy(
            strokes = recording.strokes + swipe, repeat = 7, loopDelayMs = 5, speed = 1.5f,
        )
        assertEquals(original, Recording.fromJson("1", original.toJson()))
    }

    @Test fun `a recording from version 1_1 still loads`() {
        val old = recording.toJson().replaceFirst("{", "{\"randomize\":true,")
        assertEquals(recording, Recording.fromJson("1", old))
    }

    @Test fun `finger wobble is a tap and real movement is a swipe`() {
        val start = Point(10f, 10f)
        assertEquals(listOf(start), simplify(listOf(start, Point(14f, 7f)), 8f))
        assertEquals(2, simplify(listOf(start, Point(40f, 10f)), 8f).size)
    }

    @Test fun `bar moves only when a tap is under it`() {
        fun spot(vararg touches: Point) = findFreeSpot(50f, 50f, 200f, 80f, 2400f, 1080f, 10f, touches.toList())
        assertEquals(Point(50f, 50f), spot(Point(1000f, 500f)))
        assertNotEquals(Point(50f, 50f), spot(Point(100f, 80f)))
        val everywhere = (0..2400 step 40).flatMap { x -> (0..1080 step 40).map { Point(x.toFloat(), it.toFloat()) } }
        assertNull(spot(*everywhere.toTypedArray()))
    }
}
