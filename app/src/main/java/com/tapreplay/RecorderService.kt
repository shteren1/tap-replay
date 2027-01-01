package com.tapreplay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

enum class GestureResult { DONE, CANCELLED, FAILED }

class RecorderService : AccessibilityService() {
    lateinit var store: Store
        private set
    private val handler = Handler(Looper.getMainLooper())
    private var bar: FloatingBar? = null
    val barShown get() = bar?.let { it.attached && it.shown } == true
    private var overlay: RecordOverlay? = null
    private var player: Player? = null

    override fun onServiceConnected() {
        store = Store(this)
        instance = this
        startIfConsented()
    }

    /** The service can be turned on without opening the app first. It does nothing until the user agrees. */
    fun startIfConsented() {
        if (bar == null && store.consented) {
            bar = FloatingBar(this).apply { setShown(!store.barHidden); attachOnTop() }
        }
        BarTile.refresh(this)
    }

    override fun onDestroy() {
        instance = null
        player?.stop()
        overlay?.close()
        overlay = null
        bar?.detach()
        bar = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        bar?.keepOnScreen()
    }

    fun showBar() = setBarShown(true)
    fun hideBar() = setBarShown(false)

    private fun setBarShown(on: Boolean) {
        bar?.setShown(on)
        store.barHidden = !on
        BarTile.refresh(this)
    }

    /** A replay carries on while the bar is hidden. A recording needs the bar for its Stop button. */
    fun toggleBar() = when {
        !store.consented -> openApp()
        overlay != null -> toast("Stop the recording first")
        barShown -> hideBar()
        else -> showBar()
    }

    fun openApp() = startActivity(
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    fun startRecording() {
        val bar = bar ?: return
        if (overlay != null || player != null) return
        overlay = RecordOverlay(this) { count -> bar.showRecording(count) }.also { it.show() }
        // The window added last is on top, and the bar has to stay above the recording layer.
        bar.showRecording(0)
        bar.attachOnTop()
    }

    fun stopRecording() {
        val finished = overlay ?: return
        val length = finished.length
        overlay = null
        finished.close()
        bar?.showIdle()
        if (finished.strokes.isEmpty()) {
            toast("Nothing was recorded")
        } else {
            val saved = store.addNew(finished.strokes, length)
            toast("Saved as ${saved.name}. Press ▶ to play it.")
        }
    }

    fun startPlaying() {
        val bar = bar ?: return
        if (overlay != null || player != null) return
        val recording = store.active()
        if (recording == null) {
            toast("Record something first, or choose a recording in the app")
            return
        }
        bar.showPlaying(1, recording.repeat)
        bar.moveAwayFrom(recording.strokes.flatMap { it.points })
        player = Player(
            this, handler, recording,
            onLoop = { loop -> bar.showPlaying(loop, recording.repeat) },
            onFinished = { message ->
                player = null
                bar.showIdle()
                message?.let(::toast)
            },
        ).also { it.start() }
    }

    fun stopPlaying() = player?.stop() ?: Unit

    /** Performs [stroke] on whatever is on the screen now, and reports how it ended. */
    fun perform(stroke: Stroke, onResult: (GestureResult) -> Unit) {
        val path = Path().apply {
            moveTo(stroke.points[0].x, stroke.points[0].y)
            stroke.points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val duration = stroke.duration.coerceIn(1, GestureDescription.getMaxGestureDuration())
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(description: GestureDescription?) = onResult(GestureResult.DONE)
            override fun onCancelled(description: GestureDescription?) = onResult(GestureResult.CANCELLED)
        }
        if (!dispatchGesture(gesture, callback, handler)) onResult(GestureResult.FAILED)
    }

    @Suppress("DEPRECATION")
    fun screenSize() = android.graphics.Point().also {
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(it)
    }

    fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        /** Set while the user has the service turned on. */
        var instance: RecorderService? = null
            private set
    }
}
