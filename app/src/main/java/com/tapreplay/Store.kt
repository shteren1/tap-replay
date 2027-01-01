package com.tapreplay

import android.content.Context
import android.util.Log
import java.io.File

/** Recordings, one JSON file each, plus the few app-wide settings. */
class Store(context: Context) {
    private val dir = File(context.filesDir, "recordings").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var activeId: String?
        get() = prefs.getString("active", null)
        set(value) = prefs.edit().putString("active", value).apply()

    /** The user has read what the accessibility permission is for, and agreed. */
    var consented: Boolean
        get() = prefs.getBoolean("consented", false)
        set(value) = prefs.edit().putBoolean("consented", value).apply()

    var barHidden: Boolean
        get() = prefs.getBoolean("barHidden", false)
        set(value) = prefs.edit().putBoolean("barHidden", value).apply()

    /** Newest first. */
    fun all(): List<Recording> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .sortedByDescending { it.nameWithoutExtension }
        .mapNotNull(::read)

    fun active(): Recording? = activeId?.let { File(dir, "$it.json") }?.takeIf { it.exists() }?.let(::read)

    fun save(recording: Recording) {
        // Written to the side first, so a crash cannot leave a half-written recording.
        val temp = File(dir, "${recording.id}.tmp")
        temp.writeText(recording.toJson())
        check(temp.renameTo(File(dir, "${recording.id}.json"))) { "Could not save ${recording.id}" }
    }

    fun delete(id: String) {
        File(dir, "$id.json").delete()
        if (activeId == id) activeId = null
    }

    fun addNew(strokes: List<Stroke>, length: Long): Recording {
        val number = prefs.getInt("counter", 0) + 1
        prefs.edit().putInt("counter", number).apply()
        val recording = Recording.create(System.currentTimeMillis().toString(), "Recording $number", strokes, length)
        save(recording)
        activeId = recording.id
        return recording
    }

    private fun read(file: File): Recording? = try {
        Recording.fromJson(file.nameWithoutExtension, file.readText())
    } catch (e: Exception) {
        Log.e("TapReplay", "Unreadable recording ${file.name}", e)
        null
    }
}
