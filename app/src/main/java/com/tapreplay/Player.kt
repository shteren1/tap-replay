package com.tapreplay

import android.os.Handler

/** Replays one recording. Everything runs on the main thread. */
class Player(
    private val service: RecorderService,
    private val handler: Handler,
    private val recording: Recording,
    private val onLoop: (loop: Int) -> Unit,
    private val onFinished: (message: String?) -> Unit,
) {
    private var index = 0
    private var loop = 1
    private var running = false
    private val next = Runnable { playStroke() }

    fun start() {
        running = true
        onLoop(loop)
        schedule(recording.gapBefore(0))
    }

    fun stop(message: String? = null) {
        if (!running) return
        running = false
        handler.removeCallbacks(next)
        onFinished(message)
    }

    private fun schedule(gap: Long) {
        handler.postDelayed(next, gap.coerceAtLeast(MIN_GAP_MS))
    }

    private fun playStroke() {
        val stroke = recording.strokes[index]
        val screen = service.screenSize()
        if ((stroke.screenW > stroke.screenH) != (screen.x > screen.y)) {
            stop("Stopped: this step was recorded with the screen turned the other way")
            return
        }
        service.perform(fit(stroke, screen.x, screen.y)) { result ->
            if (!running) return@perform
            when (result) {
                GestureResult.DONE -> advance()
                // The user touched the screen at the same moment, and Android lets the real finger win.
                // A cancelled tap did nothing, so it is repeated. A swipe may have done half its work.
                GestureResult.CANCELLED -> if (stroke.isTap) handler.postDelayed(next, RETRY_MS) else advance()
                GestureResult.FAILED -> stop("Stopped: Android refused the touch")
            }
        }
    }

    private fun advance() {
        index++
        if (index < recording.strokes.size) {
            schedule(recording.gapBefore(index))
            return
        }
        if (recording.repeat != 0 && loop >= recording.repeat) {
            stop("Finished")
            return
        }
        index = 0
        loop++
        onLoop(loop)
        schedule(recording.gapAfterLast() + recording.gapBefore(0))
    }

    private fun fit(stroke: Stroke, w: Int, h: Int): Stroke {
        val scaleX = w.toFloat() / stroke.screenW
        val scaleY = h.toFloat() / stroke.screenH
        return stroke.copy(points = stroke.points.map {
            Point((it.x * scaleX).coerceIn(0f, w - 1f), (it.y * scaleY).coerceIn(0f, h - 1f))
        })
    }

    private companion object {
        const val MIN_GAP_MS = 10L
        const val RETRY_MS = 100L
    }
}
