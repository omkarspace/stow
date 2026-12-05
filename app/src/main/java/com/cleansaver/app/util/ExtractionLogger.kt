package com.cleansaver.app.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExtractionLogger {
    private const val MAX_ENTRIES = 50
    private val lock = Any()
    private val entries = ArrayDeque<String>(MAX_ENTRIES + 4)

    fun log(tag: String, message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        synchronized(lock) {
            entries.addLast("[$time] $tag: $message")
            while (entries.size > MAX_ENTRIES) {
                entries.removeFirst()
            }
        }
    }

    fun getLogs(): List<String> = synchronized(lock) { entries.toList().reversed() }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}

