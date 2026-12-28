package com.haifeng.motionhub.core.log

import android.os.Process
import android.util.Log
import com.haifeng.motionhub.BuildConfig
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.storage.MotionStorage
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 模块日志，写到宿主私有目录 MotionHub/log 下。 */
object MotionLog {
    private const val TAG = "MotionHub"
    private const val MAX_ERROR_LOG_BYTES = 1L shl 20

    private val lock = Any()
    private val timeFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    private val fullFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)

    @Volatile
    private var cleaned = false

    private fun crashFile(): File = File(MotionStorage.crashLogDir, "motion-${dayFmt.format(Date())}.log")

    fun i(msg: String) = write("I", msg, null)
    fun verbose(msg: String) {
        val enabled = runCatching {
            com.haifeng.motionhub.core.config.Config.getBoolean("spark_verbose_log", true)
        }.getOrDefault(true)
        if (enabled) i(msg)
    }
    fun w(msg: String, tr: Throwable? = null) = write("W", msg, tr)
    fun e(msg: String, tr: Throwable? = null) = write("E", msg, tr)

    private fun write(level: String, msg: String, tr: Throwable?) {
        val line = buildString {
            append(timeFmt.format(Date())).append(' ')
            append(Process.myPid()).append(' ')
            append(Thread.currentThread().name).append(' ')
            append(level).append(' ').append(msg)
            if (tr != null) append('\n').append(stackOf(tr))
        }
        if (level == "E") Log.e(TAG, line) else Log.i(TAG, line)
        if (!HookEnv.isHostAppReady) return
        synchronized(lock) {
            runCatching { FileWriter(crashFile(), true).use { it.append(line).append('\n') } }
            if (!cleaned) {
                cleaned = true
                cleanOld()
            }
        }
    }

    fun featureError(featureName: String, msg: String, tr: Throwable?) {
        val text = buildString {
            append("[").append(fullFmt.format(Date())).append("] ").append(msg).append('\n')
            if (tr != null) append(stackOf(tr))
            append('\n')
        }
        Log.e(TAG, "[$featureName] $text")
        if (!HookEnv.isHostAppReady) return
        synchronized(lock) {
            runCatching {
                val file = File(MotionStorage.errorLogDir, "${safeFileName(featureName)}.log")
                val append = file.length() < MAX_ERROR_LOG_BYTES
                FileWriter(file, append).use { it.append(text) }
            }
        }
    }

    fun installCrashHandler() {
        val current = Thread.getDefaultUncaughtExceptionHandler()
        if (current is CrashHandler) return
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(current))
    }

    private class CrashHandler(private val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching { featureError("Crash", "uncaught in ${thread.name}: ${throwable.message}", throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun cleanupOnVersionChange(version: String) {
        if (!HookEnv.isHostAppReady) return
        val marker = File(MotionStorage.dir, "log_version")
        synchronized(lock) {
            val previous = runCatching { marker.readText().trim() }.getOrNull()
            if (previous == version) return
            runCatching { MotionStorage.logDir.deleteRecursively() }
            runCatching { marker.writeText(version) }
        }
    }

    fun cleanupDaily() {
        if (!HookEnv.isHostAppReady) return
        val marker = File(MotionStorage.dir, "log_clean_date")
        synchronized(lock) {
            val today = dayFmt.format(Date())
            val previous = runCatching { marker.readText().trim() }.getOrNull().orEmpty()
            if (previous.isBlank()) {
                runCatching { marker.writeText(today) }
                return
            }
            if (previous == today) return
            runCatching { MotionStorage.logDir.deleteRecursively() }
            runCatching { marker.writeText(today) }
        }
    }

    private fun cleanOld() {
        runCatching {
            val expire = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000
            MotionStorage.crashLogDir.listFiles()?.forEach { if (it.lastModified() < expire) it.delete() }
        }
    }

    fun writeStartInfo() {
        if (!HookEnv.isHostAppReady) return
        runCatching {
            val file = File(MotionStorage.runLogDir, "start.log")
            file.writeText(
                "time=${fullFmt.format(Date())}\n" +
                    "module=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                    "host=${HookEnv.hostVersionName} (${HookEnv.hostVersionCode})\n"
            )
        }
    }

    private fun safeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(80).ifEmpty { "feature" }

    private fun stackOf(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
