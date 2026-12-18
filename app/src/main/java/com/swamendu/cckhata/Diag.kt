package com.swamendu.cckhata

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale

/**
 * What happened, in the shop's own words.
 *
 * A crash file answers "why did it close". It does not answer the question a shopkeeper actually
 * asks: *"the bill would not save, and I pressed it three times"*. Nothing crashed there - the app
 * kept running, and nothing was written down.
 *
 * This keeps a short trail of ordinary events and writes each one to a file as it happens, so it
 * survives the phone being killed. It is capped, so it cannot fill the phone.
 */
object Diag {

    data class Event(val ms: Long, val kind: String, val text: String) {
        fun line(): String =
            SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH).format(Date(ms)) + "  " + kind + "  " + text
    }

    private const val MAX = 400
    private val ring = ArrayList<Event>()

    @Volatile private var logFile: File? = null

    fun install(ctx: Context) {
        try {
            val dir = File(ctx.filesDir, "diagnostics").apply { mkdirs() }
            logFile = File(dir, "events.log")
            note("app", "started")
        } catch (e: Exception) {
            Log.w("cckhata", "diagnostics could not start: " + e.message)
        }
    }

    fun note(kind: String, text: String) {
        val e = Event(System.currentTimeMillis(), kind, text.replace('\n', ' '))
        synchronized(ring) {
            ring.add(e)
            while (ring.size > MAX) ring.removeAt(0)
        }
        try { logFile?.appendText(e.line() + "\n") } catch (ignored: Exception) { }
        Log.i("cckhata", e.line())
    }

    /** Most recent first: the last thing that happened is the thing being asked about. */
    fun recent(n: Int = 120): List<Event> {
        val copy: List<Event>
        synchronized(ring) { copy = ArrayList(ring) }
        return copy.takeLast(n).reversed()
    }

    fun count(): Int { synchronized(ring) { return ring.size } }

    fun clear() {
        synchronized(ring) { ring.clear() }
        try { logFile?.writeText("") } catch (ignored: Exception) { }
    }

    /**
     * Everything a person would need, in one file the phone can share or mail, so nobody has to
     * find four folders on a phone.
     */
    fun export(ctx: Context, version: String): File {
        val out = File(File(ctx.filesDir, "diagnostics"), "what-happened.txt")
        val sb = StringBuilder()
        sb.appendLine("cc khata diagnostics (phone)")
        sb.appendLine("version: " + version)
        sb.appendLine("written: " + SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH).format(Date()))
        sb.appendLine("android: " + android.os.Build.VERSION.RELEASE + " sdk " + android.os.Build.VERSION.SDK_INT)
        sb.appendLine("device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
        sb.appendLine()
        sb.appendLine("--- last events ---")
        val all = recent(MAX)
        if (all.isEmpty()) sb.appendLine("(nothing recorded)") else all.forEach { sb.appendLine(it.line()) }
        out.writeText(sb.toString())
        return out
    }
}
