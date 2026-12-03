package com.mia.hybrid.diagnostics

import android.content.Context
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

/** Stores a small local crash report so the next launch can explain why the previous run stopped. */
object CrashReporter {
    private const val FILE_NAME = "mia-last-crash.txt"
    private const val MAX_REPORT_CHARS = 24_000

    fun install(context: Context) {
        val appContext = context.applicationContext
        val current = Thread.getDefaultUncaughtExceptionHandler()
        if (current is MiaUncaughtExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(MiaUncaughtExceptionHandler(appContext, current))
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = reportFile(context.applicationContext)
        if (!file.isFile || file.length() == 0L) null
        else file.readText().take(MAX_REPORT_CHARS)
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching { reportFile(context.applicationContext).delete() }
    }

    private fun reportFile(context: Context): File {
        val directory = context.getExternalFilesDir("diagnostics")
            ?: File(context.noBackupFilesDir, "diagnostics")
        if (!directory.exists()) directory.mkdirs()
        return File(directory, FILE_NAME)
    }

    private class MiaUncaughtExceptionHandler(
        private val context: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                val report = buildString {
                    appendLine("MIA Hybrid - relatório da falha")
                    appendLine("Horário: ${System.currentTimeMillis()}")
                    appendLine("Thread: ${thread.name}")
                    appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    appendLine("ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
                    appendLine()
                    append(writer.toString().take(MAX_REPORT_CHARS))
                }
                reportFile(context).writeText(report)
            }
            if (previous != null) previous.uncaughtException(thread, throwable)
            else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }
}
