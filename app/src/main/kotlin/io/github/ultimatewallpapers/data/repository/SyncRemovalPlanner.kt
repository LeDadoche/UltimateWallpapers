// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

/** Decides which known media a sync may forget, together with their favorites and saved framing. */
object SyncRemovalPlanner {
    /** Sources that had media and of which none is left. */
    fun sourcesLosingEverything(known: List<KnownMedia>, scannedUris: Set<String>): Set<Long> =
        known.groupBy { it.sourceId }
            .filterValues { media -> media.none { it.documentUri in scannedUris } }
            .keys

    data class KnownMedia(val id: Long, val sourceId: Long, val documentUri: String)

    /**
     * A media is removable only if it was not found AND its source was read completely: an SD card
     * or network share that is temporarily unreachable must never wipe the user's customizations.
     */
    fun idsToRemove(
        known: List<KnownMedia>,
        scannedUris: Set<String>,
        unavailableSourceIds: Set<Long>,
    ): List<Long> = known
        .filter { it.documentUri !in scannedUris && it.sourceId !in unavailableSourceIds }
        .map { it.id }
}
