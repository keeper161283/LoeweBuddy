package de.loewe.remote.data.diagnostics

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Zentraler, leichter Stacktrace- & Fehler-Sammler für den Full-Stack-Diagnosereport:
 * - Speichert bis zu [MAX_ENTRIES] jüngste Exceptions inkl. Zeitstempel, Komponente & gekürztem Stacktrace
 *   sowohl im Arbeitsspeicher als auch persistent in `filesDir/diagnostic_traces_v1.log`.
 * - Verkettet den Android-[Thread.UncaughtExceptionHandler], sodass echte App-Abstürze beim
 *   nächsten Start unmittelbar im Diagnosebericht erscheinen.
 */
object LoeweDiagnosticCrashCollector {
    private const val FILE_NAME = "diagnostic_traces_v1.log"
    private const val MAX_ENTRIES = 20
    private const val MAX_STACK_LINES = 14
    private const val ENTRY_DELIMITER = "\n---TRACE---\n"

    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_ENTRIES)

    @Volatile
    private var appFilesDir: File? = null

    @Volatile
    private var uncaughtHandlerInstalled: Boolean = false

    fun install(context: Context) {
        val dir = context.applicationContext.filesDir
        appFilesDir = dir
        loadPersistedIfEmpty(dir)
        if (uncaughtHandlerInstalled) return
        synchronized(lock) {
            if (uncaughtHandlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordException(
                        context = null,
                        tag = "UNCAUGHT@${thread.name}",
                        throwable = throwable,
                    )
                }
                previous?.uncaughtException(thread, throwable)
            }
            uncaughtHandlerInstalled = true
        }
    }

    fun recordException(
        context: Context? = null,
        tag: String,
        throwable: Throwable,
    ) {
        val dir = context?.applicationContext?.filesDir ?: appFilesDir
        if (dir != null && appFilesDir == null) {
            appFilesDir = dir
        }
        val formatted = formatEntry(tag = tag, throwable = throwable)
        synchronized(lock) {
            if (ringBuffer.isEmpty() && dir != null) {
                loadPersistedLocked(dir)
            }
            while (ringBuffer.size >= MAX_ENTRIES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(formatted)
            dir?.let { persistLocked(it) }
        }
    }

    fun recordNote(
        context: Context? = null,
        tag: String,
        message: String,
    ) {
        val dir = context?.applicationContext?.filesDir ?: appFilesDir
        val line = "[${Instant.now()}] [$tag] $message"
        synchronized(lock) {
            if (ringBuffer.isEmpty() && dir != null) {
                loadPersistedLocked(dir)
            }
            while (ringBuffer.size >= MAX_ENTRIES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(line)
            dir?.let { persistLocked(it) }
        }
    }

    fun getRecentTraces(context: Context? = null): List<String> {
        val dir = context?.applicationContext?.filesDir ?: appFilesDir
        synchronized(lock) {
            if (ringBuffer.isEmpty() && dir != null) {
                loadPersistedLocked(dir)
            }
            return ringBuffer.toList()
        }
    }

    fun clear(context: Context? = null) {
        val dir = context?.applicationContext?.filesDir ?: appFilesDir
        synchronized(lock) {
            ringBuffer.clear()
            dir?.let { runCatching { File(it, FILE_NAME).delete() } }
        }
    }

    internal fun formatEntry(
        tag: String,
        throwable: Throwable,
        timestamp: String = Instant.now().toString(),
    ): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val lines = sw.toString()
            .lineSequence()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .take(MAX_STACK_LINES)
            .joinToString("\n    ")
        return "[$timestamp] [$tag] ${throwable::class.java.simpleName}: ${throwable.message ?: "—"}\n    $lines"
    }

    private fun loadPersistedIfEmpty(dir: File) {
        synchronized(lock) {
            if (ringBuffer.isEmpty()) {
                loadPersistedLocked(dir)
            }
        }
    }

    private fun loadPersistedLocked(dir: File) {
        val file = File(dir, FILE_NAME)
        if (!file.exists()) return
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            raw.split(ENTRY_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .takeLast(MAX_ENTRIES)
                .forEach { entry ->
                    while (ringBuffer.size >= MAX_ENTRIES) ringBuffer.removeFirst()
                    ringBuffer.addLast(entry)
                }
        }
    }

    private fun persistLocked(dir: File) {
        runCatching {
            File(dir, FILE_NAME).writeText(ringBuffer.joinToString(ENTRY_DELIMITER), Charsets.UTF_8)
        }
    }
}
