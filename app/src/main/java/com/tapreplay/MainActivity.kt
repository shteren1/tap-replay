package com.tapreplay

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Activity
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

@SuppressLint("SetTextI18n")
class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        content = column().apply { setPadding(dp(20), dp(16), dp(20), dp(24)) }
        val scroll = ScrollView(this).apply { addView(content) }
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    // Also runs when the user comes back from the accessibility settings.
    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        content.removeAllViews()
        content.addView(text("Tap Replay", 26f))
        if (!store.consented) {
            showConsent()
            return
        }
        val service = RecorderService.instance
        if (service == null) showSetup() else showControls(service)
        showRecordings()
    }

    private fun showConsent() {
        content.addView(text("Before you start", 20f))
        content.addView(text(getString(R.string.consent)))
        content.addView(button("Agree and continue") {
            store.consented = true
            RecorderService.instance?.startIfConsented()
            refresh()
        })
        content.addView(button("No thanks") { finish() })
    }

    private fun showSetup() {
        content.addView(text("Turn on Tap Replay in the accessibility settings. It needs this to perform taps in other apps."))
        content.addView(button("Open accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        if (Build.VERSION.SDK_INT >= 33) {
            content.addView(text("If the switch is greyed out: open App info below, tap ⋮ at the top right, then “Allow restricted settings”. Android shows this option only after you have tried the switch once."))
            content.addView(button("Open App info") {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))
                )
            })
        }
    }

    private fun showControls(service: RecorderService) {
        content.addView(text("In the app you want to automate, press ● on the floating bar, do your taps one at a time, then press ■. Press ▶ to replay, and ■ to stop. You can tap the screen yourself during a replay."))
        content.addView(button("Show the floating bar") { service.showBar() })
        if (Build.VERSION.SDK_INT >= 33) {
            content.addView(button("Add the show/hide button to the swipe-down panel") { addTile() })
        } else {
            content.addView(text("To show or hide the bar from the swipe-down panel, edit the panel and add “Tap Replay”."))
        }
    }

    @SuppressLint("UseRequiresApi") // That annotation would be this app's only library.
    @TargetApi(33)
    private fun addTile() = getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(this, BarTile::class.java), getString(R.string.tile_label),
        Icon.createWithResource(this, R.drawable.ic_tile), mainExecutor,
    ) { result ->
        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
            Toast.makeText(this, "It is already in the panel", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRecordings() {
        content.addView(text("Recordings", 20f))
        val recordings = store.all()
        if (recordings.isEmpty()) content.addView(text("None yet."))
        val activeId = store.activeId
        for (recording in recordings) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(RadioButton(this).apply {
                text = "${recording.name}\n${summary(recording)}"
                isChecked = recording.id == activeId
                setOnClickListener { store.activeId = recording.id; refresh() }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            row.addView(button("Edit") { edit(recording) }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            content.addView(row)
        }
    }

    private fun summary(r: Recording): String {
        val seconds = r.length / 1000
        val count = if (r.strokes.size == 1) "1 touch" else "${r.strokes.size} touches"
        val repeat = if (r.repeat == 0) "until stopped" else "${r.repeat}×"
        return String.format(Locale.ROOT, "%s, %d:%02d, %s", count, seconds / 60, seconds % 60, repeat)
    }

    private fun edit(recording: Recording) {
        val number = InputType.TYPE_CLASS_NUMBER
        val decimal = number or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val form = column().apply { setPadding(dp(24), dp(8), dp(24), 0) }
        val name = form.field("Name", recording.name, InputType.TYPE_CLASS_TEXT)
        val repeat = form.field("Repeat (0 = until stopped)", recording.repeat.toString(), number)
        val delay = form.field("Extra seconds between repeats", (recording.loopDelayMs / 1000f).toString(), decimal)
        val speed = form.field("Speed (1 = as recorded, 2 = half the waiting)", recording.speed.toString(), decimal)

        AlertDialog.Builder(this)
            .setTitle("Edit recording")
            .setView(ScrollView(this).apply { addView(form) })
            .setPositiveButton("Save") { _, _ ->
                store.save(
                    recording.copy(
                        name = name.text.toString().trim().ifEmpty { recording.name },
                        repeat = repeat.text.toString().toIntOrNull() ?: recording.repeat,
                        loopDelayMs = delay.text.toString().toDoubleOrNull()?.let { (it * 1000).toLong() }
                            ?: recording.loopDelayMs,
                        speed = speed.text.toString().toFloatOrNull()?.coerceIn(0.1f, 20f) ?: recording.speed,
                    )
                )
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete") { _, _ -> confirmDelete(recording) }
            .show()
    }

    private fun confirmDelete(recording: Recording) {
        AlertDialog.Builder(this)
            .setMessage("Delete “${recording.name}”?")
            .setPositiveButton("Delete") { _, _ -> store.delete(recording.id); refresh() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun LinearLayout.field(label: String, value: String, type: Int): EditText {
        addView(text(label, 13f))
        return EditText(context).apply { inputType = type; setText(value) }.also { addView(it) }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun text(value: String, size: Float = 15f) = TextView(this).apply {
        text = value
        textSize = size
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun button(label: String, onClick: (View) -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        setOnClickListener(onClick)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
