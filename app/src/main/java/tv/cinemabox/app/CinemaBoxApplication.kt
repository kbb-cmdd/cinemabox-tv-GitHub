package tv.cinemabox.app

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date
import kotlin.system.exitProcess

class CinemaBoxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}

object CrashReporter {
    private const val FILE_NAME = "cinemabox-last-crash.txt"
    private const val MAX_REPORT_CHARS = 24_000
    @Volatile private var installed = false

    @Synchronized
    fun install(context: Context) {
        if (installed) return
        installed = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                val report = buildString {
                    appendLine("CinemaBox TV crash report")
                    appendLine("Time: " + Date())
                    appendLine("Device: " + Build.MANUFACTURER + " " + Build.MODEL)
                    appendLine("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
                    appendLine("Thread: " + thread.name)
                    appendLine()
                    append(writer.toString().take(MAX_REPORT_CHARS))
                }
                val file = File(context.filesDir, FILE_NAME)
                FileOutputStream(file, false).use { stream ->
                    stream.write(report.toByteArray(Charsets.UTF_8))
                    stream.fd.sync()
                }
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun readLastCrash(context: Context): String? =
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists() || file.length() <= 0L) null
            else file.readText(Charsets.UTF_8).take(MAX_REPORT_CHARS)
        }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
