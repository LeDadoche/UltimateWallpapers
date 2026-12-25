// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.saf

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import java.util.ArrayDeque

data class ScannedMedia(
    val sourceId: Long,
    val documentUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

/**
 * High-speed SAF folder & file scanner using direct DocumentsContract cursors
 * instead of DocumentFile.listFiles() to index 3,700+ files smoothly.
 */
class SafFolderScanner(context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_SIZE,
    )

    fun resolveDisplayName(uri: Uri, sourceType: SourceType): String {
        val queryUri = if (sourceType == SourceType.FOLDER) {
            runCatching {
                val docId = DocumentsContract.getTreeDocumentId(uri)
                DocumentsContract.buildDocumentUriUsingTree(uri, docId)
            }.getOrDefault(uri)
        } else {
            uri
        }

        runCatching {
            resolver.query(
                queryUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }

        return uri.lastPathSegment
            ?.substringAfterLast(':')
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "Source"
    }

    fun scanSource(source: AlbumSourceEntity): List<ScannedMedia> {
        val uri = Uri.parse(source.uri)
        return when (source.sourceType) {
            SourceType.FOLDER -> scanTree(uri, source.id, source.includeSubfolders)
            SourceType.FILE -> listOfNotNull(scanSingleFile(uri, source.id))
        }
    }

    private fun scanSingleFile(fileUri: Uri, sourceId: Long): ScannedMedia? {
        return runCatching {
            resolver.query(fileUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val name = cursor.getString(1) ?: fileUri.lastPathSegment ?: "media"
                val mime = cursor.getString(2) ?: ""
                val lastModified = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                val size = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                val mediaType = MediaFormatFilter.classify(name, mime) ?: return null
                ScannedMedia(
                    sourceId = sourceId,
                    documentUri = fileUri.toString(),
                    displayName = name,
                    mediaType = mediaType,
                    mimeType = mime,
                    sizeBytes = size,
                    lastModified = lastModified,
                )
            }
        }.getOrNull()
    }

    private fun scanTree(
        treeUri: Uri,
        sourceId: Long,
        includeSubfolders: Boolean,
    ): List<ScannedMedia> {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()

        val results = ArrayList<ScannedMedia>(256)
        val pendingFolders = ArrayDeque<String>()
        val visitedFolders = HashSet<String>()
        pendingFolders.add(rootDocId)
        visitedFolders.add(rootDocId)

        while (pendingFolders.isNotEmpty()) {
            val currentFolderId = pendingFolders.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentFolderId)

            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val colDocId = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val colName = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val colMime = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val colMod = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val colSize = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext()) {
                        if (colDocId < 0) continue
                        val docId = cursor.getString(colDocId) ?: continue
                        val name = if (colName >= 0) cursor.getString(colName) ?: "" else ""
                        val mime = if (colMime >= 0) cursor.getString(colMime) ?: "" else ""

                        // Skip hidden files and hidden directories (.thumbnails, .nomedia, .trashed)
                        if (name.startsWith(".")) continue

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (includeSubfolders && visitedFolders.add(docId)) {
                                pendingFolders.addLast(docId)
                            }
                            continue
                        }

                        val mediaType = MediaFormatFilter.classify(name, mime) ?: continue
                        val lastModified = if (colMod >= 0 && !cursor.isNull(colMod)) cursor.getLong(colMod) else 0L
                        val size = if (colSize >= 0 && !cursor.isNull(colSize)) cursor.getLong(colSize) else 0L
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()

                        results.add(
                            ScannedMedia(
                                sourceId = sourceId,
                                documentUri = docUri,
                                displayName = name,
                                mediaType = mediaType,
                                mimeType = mime,
                                sizeBytes = size,
                                lastModified = lastModified,
                            )
                        )
                    }
                }
            }
        }

        return results
    }
}
