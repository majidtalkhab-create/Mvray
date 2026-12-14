package com.example.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", safe / 1_073_741_824.0)
            safe >= 1_048_576L -> String.format(Locale.US, "%.1f MB", safe / 1_048_576.0)
            safe >= 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val safe = bytesPerSec.coerceAtLeast(0L)
        return when {
            safe >= 1_048_576L -> String.format(Locale.US, "%.2f MB/s", safe / 1_048_576.0)
            safe >= 1024L -> String.format(Locale.US, "%.1f KB/s", safe / 1024.0)
            else -> "$safe B/s"
        }
    }

    fun formatTimestamp(timestampMs: Long?): String {
        if (timestampMs == null || timestampMs <= 0L) return "هرگز"
        val fmt = SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    fun formatPing(pingMs: Int?): String {
        return when {
            pingMs == null -> "تست نشده"
            pingMs < 0 -> "عدم پاسخ"
            else -> "${pingMs} ms"
        }
    }
}
