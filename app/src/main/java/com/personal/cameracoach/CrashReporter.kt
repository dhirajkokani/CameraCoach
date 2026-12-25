package com.personal.cameracoach

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% offline local crash logger + native-stage breadcrumb guard so both Java/Kotlin exceptions
 * and native crashes (`SIGSEGV`/`SIGABRT`/LMK kills) can be diagnosed directly on the phone
 * without ADB or any network permission — and prevented from crash-looping on launch.
 */
object CrashReporter {
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val STAGE_FILE_NAME = "active_native_stage.txt"
    private const val PREFS_NAME = "cameracoach_safety"
    private const val KEY_DISABLED_STAGES = "disabled_stages_v"
    private const val MAX_STACK_CHARS = 6000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext

            // Detect if the previous process died natively while inside a guarded stage.
            checkInterruptedNativeStage(appContext)

            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val stage = readActiveStage(appContext)
                    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val sw = StringWriter()
                    PrintWriter(sw).use { pw ->
                        pw.println("CameraCoach ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        pw.println("Time: $timestamp")
                        pw.println("Thread: ${thread.name}")
                        if (!stage.isNullOrBlank()) pw.println("Stage: $stage")
                        pw.println()
                        throwable.printStackTrace(pw)
                    }
                    crashFile(appContext).writeText(sw.toString().take(MAX_STACK_CHARS))
                    clearActiveStage(appContext)
                }
                previous?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    private fun checkInterruptedNativeStage(context: Context) {
        runCatching {
            val sf = stageFile(context)
            if (!sf.exists()) return
            val raw = sf.readText().trim()
            sf.delete()
            if (raw.isBlank()) return

            // Format: "<versionCode>:<stageName>"
            val parts = raw.split(":", limit = 2)
            val recordedVer = parts.getOrNull(0)?.toIntOrNull()
            val stageName = parts.getOrNull(1).orEmpty()
            if (recordedVer != BuildConfig.VERSION_CODE || stageName.isBlank()) return

            // Permanently disable this native stage for this version so the app never crash-loops.
            disableStage(context, stageName)

            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val msg = buildString {
                appendLine("CameraCoach ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Time: $timestamp")
                appendLine("Type: Native crash / OOM kill (process terminated)")
                appendLine("Interrupted stage: $stageName")
                appendLine()
                appendLine("Safe mode: disabled '$stageName' automatically for v${BuildConfig.VERSION_NAME} and switched to fallback.")
            }
            crashFile(context).writeText(msg)
        }
    }

    fun markStage(context: Context, stage: String) {
        runCatching {
            stageFile(context.applicationContext).writeText("${BuildConfig.VERSION_CODE}:$stage")
        }
    }

    fun clearActiveStage(context: Context) {
        runCatching {
            val f = stageFile(context.applicationContext)
            if (f.exists()) f.delete()
        }
    }

    fun isStageDisabled(context: Context, stage: String): Boolean = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("${KEY_DISABLED_STAGES}_${BuildConfig.VERSION_CODE}", emptySet())
        set?.contains(stage) == true
    }.getOrDefault(false)

    fun disableStage(context: Context, stage: String) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = "${KEY_DISABLED_STAGES}_${BuildConfig.VERSION_CODE}"
            val updated = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
            updated.add(stage)
            prefs.edit().putStringSet(key, updated).commit()
        }
    }

    private fun readActiveStage(context: Context): String? = runCatching {
        val f = stageFile(context)
        if (f.exists()) f.readText().trim().takeIf { it.isNotBlank() } else null
    }.getOrNull()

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
    private fun stageFile(context: Context): File = File(context.filesDir, STAGE_FILE_NAME)
}
