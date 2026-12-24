package com.personal.cameracoach

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% offline local crash logger so on-device crashes can be inspected directly on the phone
 * without ADB or any network permission.
 */
object CrashReporter {
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_STACK_CHARS = 6000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val sw = StringWriter()
                    PrintWriter(sw).use { pw ->
                        pw.println("CameraCoach ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        pw.println("Time: $timestamp")
                        pw.println("Thread: ${thread.name}")
                        pw.println()
                        throwable.printStackTrace(pw)
                    }
                    val text = sw.toString().take(MAX_STACK_CHARS)
                    crashFile(appContext).writeText(text)
                }
                previous?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = crashFile(context.applicationContext)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = crashFile(context.applicationContext)
            if (file.exists()) file.delete()
        }
    }

    private fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)
}
