package com.tapreplay

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

/**
 * Full-screen invisible layer that catches each touch, saves it, and then performs the same touch on
 * the app underneath. Android gives a touch to one window only, so the layer has to let go of the
 * screen for the moment it repeats the touch. The border is red when ready, amber during that moment.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class RecordOverlay(
    private val service: RecorderService,
    private val onStroke: (count: Int) -> Unit,
) : View(service) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val params = overlayParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    private val slop = ViewConfiguration.get(service).scaledTouchSlop.toFloat()
    private val border = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * resources.displayMetrics.density
    }

    private val startedAt = SystemClock.uptimeMillis()
    val strokes = mutableListOf<Stroke>()
    val length get() = SystemClock.uptimeMillis() - startedAt

    private val points = mutableListOf<Point>()
    private var forwarding = false
    private var dispatching = false
    private var hitOurselves = false
    private var closed = false

    fun show() = windowManager.addView(this, params)

    fun close() {
        closed = true
        windowManager.removeViewImmediate(this)
    }

    override fun onDraw(canvas: Canvas) {
        border.color = if (forwarding) Color.rgb(255, 179, 0) else Color.rgb(229, 57, 53)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), border)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (forwarding) {
            // Our own repeated touch landed here: the system had not yet made this layer untouchable.
            if (dispatching && event.actionMasked == MotionEvent.ACTION_DOWN) hitOurselves = true
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                points.clear()
                points += Point(event.rawX, event.rawY)
            }
            // Raw coordinates belong to the first finger, which is the only one recorded.
            MotionEvent.ACTION_MOVE -> if (points.isNotEmpty() && event.getPointerId(0) == 0) {
                points += Point(event.rawX, event.rawY)
            }
            MotionEvent.ACTION_UP -> if (points.isNotEmpty()) {
                finishStroke(event)
                points.clear()
            }
            // The system took the touch over, for example for a back gesture.
            MotionEvent.ACTION_CANCEL -> points.clear()
        }
        return true
    }

    private fun finishStroke(event: MotionEvent) {
        val screen = service.screenSize()
        val stroke = Stroke(
            start = (event.downTime - startedAt).coerceAtLeast(0),
            duration = event.eventTime - event.downTime,
            points = simplify(points.toList(), slop),
            screenW = screen.x, screenH = screen.y,
        )
        strokes += stroke
        onStroke(strokes.size)

        // A plain tap is repeated as a short one, to give the screen back to the user sooner.
        val quickTap = stroke.isTap && stroke.duration < ViewConfiguration.getLongPressTimeout()
        setForwarding(true)
        postDelayed({ forward(if (quickTap) stroke.copy(duration = QUICK_TAP_MS) else stroke, 1) }, SETTLE_MS)
    }

    private fun forward(stroke: Stroke, attempt: Int) {
        if (closed) return
        dispatching = true
        hitOurselves = false
        service.perform(stroke) { result ->
            dispatching = false
            if (closed) return@perform
            if (result == GestureResult.DONE && hitOurselves && attempt < MAX_ATTEMPTS) {
                postDelayed({ forward(stroke, attempt + 1) }, SETTLE_MS)
                return@perform
            }
            setForwarding(false)
            when {
                result == GestureResult.CANCELLED ->
                    service.toast("Too quick: that last tap was not recorded. Wait for the red border.")
                result == GestureResult.FAILED || hitOurselves ->
                    service.toast("The app underneath did not get that tap")
            }
        }
    }

    private fun setForwarding(on: Boolean) {
        forwarding = on
        params.flags = if (on) params.flags or LayoutParams.FLAG_NOT_TOUCHABLE
        else params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        windowManager.updateViewLayout(this, params)
        invalidate()
    }

    private companion object {
        /** Time for the system to apply the touchable change. If it was too short, the touch is retried. */
        const val SETTLE_MS = 50L
        const val QUICK_TAP_MS = 40L
        const val MAX_ATTEMPTS = 4
    }
}
