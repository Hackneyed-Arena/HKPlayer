package com.hackneyed.hkplayer.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.util.Locale

/**
 * Finds sidecar subtitle files for a video. The subtitle folder is chosen by
 * the user through the system folder picker and persisted as a tree URI, so
 * the matching can run without broad storage access.
 */
object SubtitleMatcher {

    private val extensions = setOf(
        "srt", "ass", "ssa", "vtt", "sub", "ttml", "dfxp", "smi", "sbv"
    )

    fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "srt" -> "application/x-subrip"
        "ass", "ssa" -> "text/x-ssa"
        "vtt" -> "text/vtt"
        "ttml", "dfxp" -> "application/ttml+xml"
        else -> "application/x-subrip"
    }

    fun isSubtitleName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in extensions

    /**
     * True when [subtitleName] looks like a sidecar for a video whose file
     * name (without extension) is [videoBaseName]. Handles the common
     * `Movie.srt`, `Movie.en.srt` and `Movie_English.srt` shapes.
     */
    fun matches(videoBaseName: String, subtitleName: String): Boolean {
        if (!isSubtitleName(subtitleName)) return false
        val base = videoBaseName.lowercase(Locale.ROOT).trim()
        if (base.isBlank()) return false
        val subBase = subtitleName.substringBeforeLast('.').lowercase(Locale.ROOT)
        return subBase == base ||
            subBase.startsWith("$base.") ||
            subBase.startsWith("${base}_") ||
            subBase.startsWith("$base-") ||
            subBase.startsWith("$base ")
    }

    /** Lists subtitle documents in the chosen folder that match [videoName]. */
    fun findSidecarSubtitles(
        context: Context,
        treeUri: Uri,
        videoName: String
    ): List<Uri> {
        val resolver = context.contentResolver
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .getOrNull() ?: return emptyList()
        val childrenUri =
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val base = videoName.substringBeforeLast('.').ifBlank { videoName }
        val found = mutableListOf<Pair<String, Uri>>()
        runCatching {
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (matches(base, name)) {
                        found += name to DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    }
                }
            }
        }
        // Prefer language-tagged files in a stable order.
        return found.sortedBy { it.first.lowercase(Locale.ROOT) }.map { it.second }
    }
}
