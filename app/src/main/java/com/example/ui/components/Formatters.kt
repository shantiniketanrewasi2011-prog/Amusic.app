package com.example.ui.components

import java.util.Locale

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%d:%02d", mins, secs)
    }
}

fun formatDurationSec(seconds: Long): String = formatDurationMs(seconds * 1000L)

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000f)
        else -> count.toString()
    }
}
