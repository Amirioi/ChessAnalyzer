package com.shahrokh.chessanalyzer

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Runs the bundled Stockfish binary as a child process and pipes UCI lines
 * back to the WebView.
 *
 * The engine ships as app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so.
 * With useLegacyPackaging=true the loader extracts it into
 * applicationInfo.nativeLibraryDir, which is an executable location, so it can
 * be launched with ProcessBuilder even on API 29+ (where exec from app data
 * dirs is blocked).
 */
class StockfishEngine(context: Context, private val onLine: (String) -> Unit) {

    private val binaryFile = File(context.applicationInfo.nativeLibraryDir, BINARY_NAME)
    private var process: Process? = null
    private var writer: OutputStreamWriter? = null
    private val writeLock = Any()

    init {
        start()
    }

    fun isAvailable(): Boolean = binaryFile.exists() && process?.isAlive == true

    @Synchronized
    private fun start() {
        if (!binaryFile.exists()) return
        try {
            val proc = ProcessBuilder(binaryFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            process = proc
            writer = OutputStreamWriter(proc.outputStream)

            Thread {
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).forEachLine { line ->
                        onLine(line)
                    }
                } catch (_: Exception) {
                    // stream closed - fall through to the exit sentinel
                }
                onLine(EXIT_SENTINEL)
            }.apply {
                isDaemon = true
                name = "stockfish-reader"
                start()
            }

            val cores = Runtime.getRuntime().availableProcessors()
            val threads = minOf(4, maxOf(1, cores - 1))
            writeLine("setoption name Threads value $threads")
            writeLine("isready")
        } catch (_: Exception) {
            process = null
            writer = null
            onLine(EXIT_SENTINEL)
        }
    }

    fun send(cmd: String) = writeLine(cmd)

    private fun writeLine(cmd: String) {
        synchronized(writeLock) {
            try {
                writer?.apply {
                    write(cmd)
                    write("\n")
                    flush()
                }
            } catch (_: Exception) {
                // engine died; reader thread reports the sentinel
            }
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
            writeLine("quit")
            process?.destroy()
        } catch (_: Exception) {
        }
        process = null
        writer = null
    }

    companion object {
        const val BINARY_NAME = "libstockfish_engine.so"
        const val EXIT_SENTINEL = "__engine_exited__"
    }
}
