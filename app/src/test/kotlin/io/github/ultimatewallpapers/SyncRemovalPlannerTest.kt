// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.repository.SyncRemovalPlanner
import io.github.ultimatewallpapers.data.repository.SyncRemovalPlanner.KnownMedia
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncRemovalPlannerTest {
    private val known = listOf(
        KnownMedia(id = 1L, sourceId = 10L, documentUri = "a"),
        KnownMedia(id = 2L, sourceId = 10L, documentUri = "b"),
        KnownMedia(id = 3L, sourceId = 20L, documentUri = "c"),
    )

    @Test
    fun removesMediaMissingFromFullyReadSources() {
        assertEquals(listOf(2L, 3L), SyncRemovalPlanner.idsToRemove(known, setOf("a"), emptySet()))
    }

    @Test
    fun keepsMediaOfUnreachableSourcesOnly() {
        assertEquals(listOf(3L), SyncRemovalPlanner.idsToRemove(known, emptySet(), setOf(10L)))
    }

    @Test
    fun spotsFoldersThatSuddenlyReadAsEmpty() {
        assertEquals(setOf(20L), SyncRemovalPlanner.sourcesLosingEverything(known, setOf("a")))
        assertEquals(emptySet<Long>(), SyncRemovalPlanner.sourcesLosingEverything(known, setOf("a", "c")))
    }
}
