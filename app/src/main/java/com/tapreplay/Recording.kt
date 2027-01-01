package com.tapreplay

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class Point(val x: Float, val y: Float)

/** One touch, finger down to finger up. A tap has one point, a swipe has several. Times are in ms. */
data class Stroke(
    val start: Long,
    val duration: Long,
    val points: List<Point>,
    val screenW: Int,
    val screenH: Int,
) {
    val end get() = start + duration
    val isTap get() = points.size == 1
}

data class Recording(
    val id: String,
    val name: String,
    val strokes: List<Stroke>,
    /** Time from the start to pressing Stop, so a loop also waits as long as the user did. */
    val length: Long,
    /** 0 = until stopped. */
    val repeat: Int = 0,
    val loopDelayMs: Long = 0,
    val speed: Float = 1f,
) {
    /** Wait before stroke [i], counted from the end of the previous one. */
    fun gapBefore(i: Int): Long {
        val previousEnd = if (i == 0) 0 else strokes[i - 1].end
        return scaled(strokes[i].start - previousEnd)
    }

    /** Wait between the last stroke and the next loop. */
    fun gapAfterLast(): Long = scaled(length - strokes.last().end) + loopDelayMs

    // Speed changes the waits only: a faster hold or swipe would become a different gesture.
    private fun scaled(ms: Long) = (ms.coerceAtLeast(0) / speed).toLong()

    fun toJson(): String = JSONObject()
        .put("name", name).put("length", length).put("repeat", repeat)
        .put("loopDelayMs", loopDelayMs).put("speed", speed.toDouble())
        .put("strokes", JSONArray().also { array ->
            strokes.forEach { s ->
                array.put(
                    JSONObject().put("start", s.start).put("duration", s.duration)
                        .put("w", s.screenW).put("h", s.screenH)
                        .put("points", JSONArray().also { p ->
                            s.points.forEach { p.put(it.x.toDouble()).put(it.y.toDouble()) }
                        })
                )
            }
        }).toString()

    companion object {
        /** Reaching for the first tap is not part of the sequence, so it is shortened to this. */
        const val MAX_LEAD_IN = 300L

        fun create(id: String, name: String, raw: List<Stroke>, rawLength: Long): Recording {
            val trim = (raw.first().start - MAX_LEAD_IN).coerceAtLeast(0)
            return Recording(id, name, raw.map { it.copy(start = it.start - trim) }, rawLength - trim)
        }

        fun fromJson(id: String, text: String): Recording {
            val o = JSONObject(text)
            val array = o.getJSONArray("strokes")
            val strokes = List(array.length()) { i ->
                val s = array.getJSONObject(i)
                val p = s.getJSONArray("points")
                Stroke(
                    s.getLong("start"), s.getLong("duration"),
                    List(p.length() / 2) { Point(p.getDouble(it * 2).toFloat(), p.getDouble(it * 2 + 1).toFloat()) },
                    s.getInt("w"), s.getInt("h"),
                )
            }
            return Recording(
                id, o.getString("name"), strokes, o.getLong("length"), o.getInt("repeat"),
                o.getLong("loopDelayMs"), o.getDouble("speed").toFloat(),
            )
        }
    }
}

/** A finger always wobbles a little: movement within [slop] pixels is a tap where it first landed. */
fun simplify(points: List<Point>, slop: Float): List<Point> {
    val first = points.first()
    val moved = points.any { abs(it.x - first.x) > slop || abs(it.y - first.y) > slop }
    return if (moved) points else listOf(first)
}
