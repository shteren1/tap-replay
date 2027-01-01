package com.tapreplay

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as WindowParams
import android.widget.LinearLayout
import android.widget.TextView

@SuppressLint("ViewConstructor", "ClickableViewAccessibility", "SetTextI18n")
class FloatingBar(private val service: RecorderService) : LinearLayout(service) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val density = resources.displayMetrics.density
    private val params = overlayParams(
        WindowParams.WRAP_CONTENT, WindowParams.WRAP_CONTENT,
        WindowParams.FLAG_NOT_TOUCH_MODAL,
    ).apply { x = (24 * density).toInt(); y = (80 * density).toInt() }

    var attached = false
        private set
    private var stopButton: TextView? = null
    var shown = false
        private set
    private var grabX = 0f
    private var grabY = 0f

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.argb(225, 38, 50, 56))
            cornerRadius = 22 * density
        }
        showIdle()
    }

    /** Adds the window above all others of this app, also when it was there already. */
    fun attachOnTop() {
        detach()
        windowManager.addView(this, params)
        attached = true
    }

    fun detach() {
        if (attached) windowManager.removeViewImmediate(this)
        attached = false
    }

    /** A hidden bar keeps its window, which is what keeps the screen on during a replay. */
    fun setShown(on: Boolean) {
        shown = on
        params.alpha = if (on) 1f else 0f
        params.flags = if (on) params.flags and WindowParams.FLAG_NOT_TOUCHABLE.inv()
        else params.flags or WindowParams.FLAG_NOT_TOUCHABLE
        if (attached) windowManager.updateViewLayout(this, params)
    }

    fun showIdle() = rebuild(keepScreenOn = false) {
        button("●", "Record", Color.rgb(239, 83, 80)) { service.startRecording() }
        button("▶", "Play", Color.rgb(129, 199, 132)) { service.startPlaying() }
        button("☰", "Recordings") { service.openApp() }
        button("✕", "Hide the bar") { service.hideBar() }
    }

    fun showRecording(count: Int) =
        showStop("■  $count", "Stop recording", Color.rgb(239, 83, 80)) { service.stopRecording() }

    fun showPlaying(loop: Int, repeat: Int) =
        showStop("■  $loop/${if (repeat == 0) "∞" else repeat}", "Stop playing", Color.rgb(129, 199, 132)) {
            service.stopPlaying()
        }

    /** Acts as soon as the finger lands: a replayed tap would cancel a normal click halfway. */
    private fun showStop(label: String, description: String, color: Int, onStop: () -> Unit) {
        stopButton?.let { it.text = label; return }
        rebuild(keepScreenOn = true) {
            stopButton = button(label, description, color, onStop).apply {
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) onStop()
                    true
                }
            }
        }
    }

    /** Moves the bar if a replayed touch would land on it and press its buttons. */
    fun moveAwayFrom(touches: List<Point>) {
        val screen = service.screenSize()
        measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val spot = findFreeSpot(
            params.x.toFloat(), params.y.toFloat(), measuredWidth.toFloat(), measuredHeight.toFloat(),
            screen.x.toFloat(), screen.y.toFloat(), 12 * density, touches,
        )
        if (spot == null) {
            service.toast("The bar covers one of the taps. Move it if the replay goes wrong.")
        } else {
            moveTo(spot.x.toInt(), spot.y.toInt())
        }
    }

    fun keepOnScreen() = moveTo(params.x, params.y)

    private fun moveTo(x: Int, y: Int) {
        val screen = service.screenSize()
        params.x = x.coerceIn(0, (screen.x - measuredWidth).coerceAtLeast(0))
        params.y = y.coerceIn(0, (screen.y - measuredHeight).coerceAtLeast(0))
        if (attached) windowManager.updateViewLayout(this, params)
    }

    private fun rebuild(keepScreenOn: Boolean, content: () -> Unit) {
        removeAllViews()
        stopButton = null
        button("⠿", "Move the bar", Color.LTGRAY) {}.setOnTouchListener { _, event -> drag(event) }
        content()
        this.keepScreenOn = keepScreenOn
    }

    private fun drag(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { grabX = event.rawX - params.x; grabY = event.rawY - params.y }
            MotionEvent.ACTION_MOVE -> moveTo((event.rawX - grabX).toInt(), (event.rawY - grabY).toInt())
        }
        return true
    }

    private fun button(label: String, description: String, color: Int = Color.WHITE, onClick: () -> Unit): TextView {
        val view = TextView(context).apply {
            text = label
            contentDescription = description
            textSize = 18f
            setTextColor(color)
            gravity = Gravity.CENTER
            minWidth = (44 * density).toInt()
            minHeight = (44 * density).toInt()
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            setOnClickListener { onClick() }
        }
        addView(view)
        return view
    }
}

/** The current spot if no touch lands there, else the first free one along the screen edges, else null. */
fun findFreeSpot(
    x: Float, y: Float, w: Float, h: Float, screenW: Float, screenH: Float, margin: Float, touches: List<Point>,
): Point? {
    val right = screenW - w - margin
    val bottom = screenH - h - margin
    val middleX = (screenW - w) / 2
    val middleY = (screenH - h) / 2
    val spots = listOf(
        Point(x, y),
        Point(margin, margin), Point(middleX, margin), Point(right, margin),
        Point(margin, middleY), Point(right, middleY),
        Point(margin, bottom), Point(middleX, bottom), Point(right, bottom),
    )
    return spots.firstOrNull { spot ->
        val area = Area(spot.x - margin, spot.y - margin, spot.x + w + margin, spot.y + h + margin)
        touches.none { area.contains(it) }
    }
}

private class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(p: Point) = p.x in left..right && p.y in top..bottom
}
