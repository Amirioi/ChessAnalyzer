package com.shahrokh.chessanalyzer

import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the bundled Stockfish binary as a child process and bridges UCI I/O.
 *
 * The engine is shipped as app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so
 * (with useLegacyPackaging = true), which makes the installer extract it into
 * applicationInfo.nativeLibraryDir where it is executable on all API levels.
 */
class StockfishEngine(context: Context, private val onLine: (String) -> Unit) {

    companion object {
        const val BINARY_NAME = "libstockfish_engine.so"
        /** Sentinel line sent to JS when the engine process dies. */
        const val EXIT_SENTINEL = "__engine_exited__"
    }

    private val binary = File(context.applicationInfo.nativeLibraryDir, BINARY_NAME)
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private val running = AtomicBoolean(false)

    init {
        start()
    }

    fun isAvailable(): Boolean = binary.exists()

    @Synchronized
    fun start() {
        if (running.get() || !binary.exists()) return
        try {
            val proc = ProcessBuilder(binary.absolutePath)
                .redirectErrorStream(true)
                .start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            running.set(true)

            Thread({
                try {
                    val reader = BufferedReader(InputStreamReader(proc.inputStream))
                    var line = reader.readLine()
                    while (line != null) {
                        onLine(line)
                        line = reader.readLine()
                    }
                } catch (_: IOException) {
                    // stream closed - process died or was shut down
                }
                running.set(false)
                onLine(EXIT_SENTINEL)
            }, "stockfish-reader").apply { isDaemon = true }.start()

            val cores = Runtime.getRuntime().availableProcessors()
            val threads = minOf(4, maxOf(1, cores - 1))
            send("uci")
            send("setoption name Threads value $threads")
            send("isready")
        } catch (_: Exception) {
            running.set(false)
            process = null
            writer = null
        }
    }

    @Synchronized
    fun send(command: String) {
        val w = writer ?: return
        try {
            w.write(command)
            w.write("\n")
            w.flush()
        } catch (_: IOException) {
            // ignore - reader thread will notice the dead process
        }
    }

    @Synchronized
    fun restart() {
        shutdown()
        start()
    }

    @Synchronized
    fun shutdown() {
        try {
            send("quit")
        } catch (_: Exception) {
        }
        try {
            process?.destroy()
        } catch (_: Exception) {
        }
        process = null
        writer = null
        running.set(false)
    }
}
