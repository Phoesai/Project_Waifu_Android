package com.phoesai.waifuagent.ui.screens

import android.content.Context
import java.io.File
import java.util.Locale

/**
 * Scans the app's real internal storage directories (`filesDir`, `cacheDir`) and maps them
 * into [ManagedFileItem] entries for [FilesManagerScreen].
 */
fun loadLocalManagedFiles(context: Context): List<ManagedFileItem> {
    val roots = listOf(
        "App files" to context.filesDir,
        "Cache" to context.cacheDir,
    )
    return roots.flatMap { (sourceLabel, rootDir) ->
        if (!rootDir.exists() || !rootDir.isDirectory) {
            emptyList()
        } else {
            rootDir.walkTopDown()
                .maxDepth(4)
                .filter { it.isFile && !it.name.startsWith(".") }
                .map { file ->
                    val relativeParent = file.parentFile
                        ?.relativeToOrNull(rootDir)
                        ?.path
                        ?.takeIf { it.isNotBlank() }
                        ?: "Root"
                    ManagedFileItem(
                        id = file.absolutePath,
                        name = file.name,
                        type = classifyFileType(file),
                        conversationTitle = relativeParent,
                        sourceLabel = sourceLabel,
                        sizeLabel = formatFileSize(file.length()),
                    )
                }
                .toList()
        }
    }.sortedBy { it.name.lowercase(Locale.ROOT) }
}

private fun classifyFileType(file: File): FileTypeFilter = when (file.extension.lowercase(Locale.ROOT)) {
    "jpg", "jpeg", "png", "webp", "gif", "bmp" -> FileTypeFilter.IMAGES
    "pdf" -> FileTypeFilter.PDFS
    "mp3", "wav", "m4a", "ogg", "aac", "flac" -> FileTypeFilter.AUDIO
    "mp4", "mkv", "webm", "mov", "avi" -> FileTypeFilter.VIDEO
    else -> FileTypeFilter.OTHER
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
}
