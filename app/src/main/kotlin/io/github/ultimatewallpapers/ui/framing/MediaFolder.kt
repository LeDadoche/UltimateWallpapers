// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

/**
 * The folder a file belongs to, read from its SAF address without asking its provider.
 * Only addresses that spell out the path tell subfolders apart. The others are grouped by the folder that was
 * added to the album, whose name is then unknown.
 *
 * @property encodedName last part of the path, still percent-encoded, or null if unknown.
 */
internal data class MediaFolder(val key: String, val encodedName: String?) {
    companion object {
        private const val STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        private const val SLASH = "%2F"
        private const val COLON = "%3A"

        fun of(documentUri: String): MediaFolder {
            val authority = documentUri.substringAfter("://").substringBefore('/')
            val documentId = documentUri.substringAfterLast("/document/", missingDelimiterValue = "")
            // Elsewhere an id is opaque, and a slash in it means nothing
            val hasPath = authority == STORAGE_AUTHORITY || documentId.startsWith("raw$COLON", ignoreCase = true)
            if (hasPath) {
                val slash = documentId.lastIndexOf(SLASH, ignoreCase = true)
                if (slash >= 0) {
                    val path = documentId.substring(0, slash)
                    val name = path.substring(
                        maxOf(
                            path.lastIndexOf(SLASH, ignoreCase = true),
                            path.lastIndexOf(COLON, ignoreCase = true),
                        ).let { if (it >= 0) it + SLASH.length else 0 },
                    )
                    return MediaFolder("$authority/$path", name.ifEmpty { null })
                }
                // Directly at the root of the storage, e.g. "primary:photo.jpg"
                return MediaFolder("$authority/" + documentId.substringBefore(COLON), null)
            }
            val tree = documentUri.substringAfter("/tree/", missingDelimiterValue = "").substringBefore('/')
            return MediaFolder("$authority/tree/$tree", null)
        }
    }
}
