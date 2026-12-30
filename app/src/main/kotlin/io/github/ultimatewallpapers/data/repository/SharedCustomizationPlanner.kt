// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

/**
 * The same file can belong to several albums, as one row per album. Framing and filters belong to the file,
 * so these pure helpers recognize such rows and pick the customization they should all share.
 */
object SharedCustomizationPlanner {
    data class Row(
        val id: Long,
        val documentUri: String,
        val framingJson: String?,
        val filterJson: String?,
    ) {
        val isCustomized: Boolean get() = framingJson != null || filterJson != null
    }

    data class Plan(
        /** Rows to rewrite, carrying their new customization. */
        val updates: List<Row>,
        /** Number of files that had several different customizations, all but one being replaced. */
        val conflictCount: Int,
    )

    /**
     * Stable identity of a file across albums: provider + document id, ignoring which folder grant
     * ("/tree/...") it was reached through.
     */
    fun keyOf(documentUri: String): String {
        val documentId = documentUri.substringAfter(DOCUMENT_SEGMENT, missingDelimiterValue = "")
        if (documentId.isEmpty()) return documentUri
        val authority = documentUri.substringAfter("://").substringBefore('/')
        return "$authority/$documentId"
    }

    /** Suffix shared by every URI of the same document, to preselect rows in SQL. */
    fun uriSuffixOf(documentUri: String): String {
        val index = documentUri.indexOf(DOCUMENT_SEGMENT)
        return if (index >= 0) documentUri.substring(index) else documentUri
    }

    /** Oldest customized row (lowest id) of each file. */
    fun oldestByKey(rows: List<Row>): Map<String, Row> {
        val result = HashMap<String, Row>()
        for (row in rows.sortedBy { it.id }) {
            if (row.isCustomized) result.putIfAbsent(keyOf(row.documentUri), row)
        }
        return result
    }

    fun planUnification(rows: List<Row>): Plan {
        val oldest = oldestByKey(rows)
        val conflicts = HashSet<String>()
        val updates = ArrayList<Row>()
        for (row in rows) {
            val key = keyOf(row.documentUri)
            val source = oldest[key] ?: continue
            if (row.framingJson == source.framingJson && row.filterJson == source.filterJson) continue
            if (row.isCustomized) conflicts.add(key)
            updates.add(row.copy(framingJson = source.framingJson, filterJson = source.filterJson))
        }
        return Plan(updates, conflicts.size)
    }

    private const val DOCUMENT_SEGMENT = "/document/"
}
