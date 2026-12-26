package com.android.airlink.domain.format

import java.util.Locale

fun formatSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    if (bytes < 1024) return "$bytes B"
    var value = bytes / 1024.0
    var unit = 0
    // 999.5 would otherwise be rounded up to "1000 KB".
    while (value >= 999.5 && unit < UNITS.lastIndex) {
        value /= 1024.0
        unit++
    }
    val tenths = Math.round(value * 10)
    val number = if (unit == 0 || value >= 100 || tenths % 10 == 0L) "%.0f" else "%.1f"
    return "${String.format(locale, number, value)} ${UNITS[unit]}"
}

private val UNITS = listOf("KB", "MB", "GB", "TB")

fun formatSpeed(bytesPerSecond: Double): String = "${formatSize(bytesPerSecond.toLong())}/s"

fun formatFileCount(count: Int): String = if (count == 1) "1 file" else "$count files"

/** "About 20 seconds left", rounded so it doesn't change with every update. */
fun formatTimeLeft(seconds: Long): String = when {
    seconds < 5 -> "A few seconds left"
    seconds < 55 -> "About ${(seconds + 4) / 5 * 5} seconds left"
    seconds < 90 -> "About a minute left"
    seconds < 3_570 -> "About ${(seconds + 30) / 60} minutes left"
    seconds < 5_400 -> "About an hour left"
    else -> "About ${(seconds + 1_800) / 3_600} hours left"
}

/** "36 seconds" or "2 min 5 s". */
fun formatDuration(millis: Long): String {
    val seconds = maxOf(1, (millis + 500) / 1000)
    return when {
        seconds == 1L -> "1 second"
        seconds < 60 -> "$seconds seconds"
        seconds < 3_600 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "${seconds / 3_600} h ${seconds % 3_600 / 60} min"
    }
}

/** "a.jpg", "a.jpg and b.jpg", or "a.jpg and 2 more". */
fun summarizeNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    2 -> "${names[0]} and ${names[1]}"
    else -> "${names[0]} and ${names.size - 1} more"
}
