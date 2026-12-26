package com.android.airlink.data.transfer

import java.io.File

/**
 * A sender chooses the file name, so it can't be trusted as a path: strip directories and
 * characters the file system rejects before it is used to create a file.
 */
internal fun safeFileName(raw: String): String {
    val cleaned = raw
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .map { if (it.isISOControl() || it in "<>:\"|?*") '_' else it }
        .joinToString("")
        .trim()
        .trimStart('.')
    if (cleaned.isEmpty()) return "file"
    if (cleaned.length <= MAX_NAME_LENGTH) return cleaned
    val extension = cleaned.substringAfterLast('.', "").take(MAX_EXTENSION_LENGTH)
    if (extension.isEmpty()) return cleaned.take(MAX_NAME_LENGTH)
    return cleaned.take(MAX_NAME_LENGTH - extension.length - 1) + "." + extension
}

/** Returns a file in [dir] that doesn't exist yet: "a.txt", then "a (1).txt", "a (2).txt"… */
internal fun uniqueFile(dir: File, name: String): File {
    val first = File(dir, name)
    if (!first.exists()) return first
    val stem = first.nameWithoutExtension
    val suffix = if (first.extension.isEmpty()) "" else ".${first.extension}"
    return generateSequence(1) { it + 1 }
        .map { File(dir, "$stem ($it)$suffix") }
        .first { !it.exists() }
}

// Leaves room for " (1)" and multi-byte characters within the usual 255-byte limit.
private const val MAX_NAME_LENGTH = 80
private const val MAX_EXTENSION_LENGTH = 12
