package com.spectrumspotter.app.debug

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

object DebugLog {
    const val FILE_NAME = "spectrumspotter-debug.log"
    const val ENABLED = false
    private const val TAG = "SpectrumSpotter"
    private const val MAX_FILE_BYTES = 512 * 1024
    private const val MAX_VISIBLE_LINES = 40

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.UK)
    private var logFile: File? = null

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    fun init(context: Context) {
        if (!ENABLED) return
        synchronized(lock) {
            if (logFile != null) return
            val directory = context.getExternalFilesDir(null) ?: context.filesDir
            logFile = File(directory, FILE_NAME)
            log("Debug log started. File: ${logFile?.absolutePath}")
        }
    }

    fun file(): File? = logFile

    fun log(message: String) {
        if (!ENABLED) return
        val line = "${timeFormat.format(Date())}  $message"
        Log.i(TAG, message)
        synchronized(lock) {
            val file = logFile
            if (file != null) {
                try {
                    if (file.exists() && file.length() > MAX_FILE_BYTES) {
                        val kept = file.readLines().takeLast(400)
                        file.writeText(kept.joinToString("\n", postfix = "\n"))
                    }
                    file.appendText(line + "\n")
                } catch (error: Exception) {
                    Log.w(TAG, "Could not write debug log: ${error.message}")
                }
            }
        }
        _lines.update { current -> (current + line).takeLast(MAX_VISIBLE_LINES) }
    }

    fun hex(data: ByteArray, limit: Int = 24): String {
        val shown = data.take(limit).joinToString(" ") { byte -> "%02X".format(byte.toInt() and 0xFF) }
        return if (data.size > limit) "$shown … (${data.size} bytes)" else "$shown (${data.size} bytes)"
    }

    fun commandText(data: ByteArray): String {
        if (data.size < 3) return hex(data)
        val payload = data.copyOfRange(2, data.size)
        val ascii = payload.toString(Charsets.US_ASCII).map { char ->
            if (char.code in 32..126) char else '.'
        }.joinToString("")
        return "$ascii  ${hex(data)}"
    }
}
