// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.repository.SharedCustomizationPlanner
import io.github.ultimatewallpapers.data.repository.SharedCustomizationPlanner.Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCustomizationPlannerTest {
    private val provider = "content://com.android.externalstorage.documents"
    private val viaParent = "$provider/tree/primary%3APictures/document/primary%3APictures%2FSub%2Fa.jpg"
    private val viaChild = "$provider/tree/primary%3APictures%2FSub/document/primary%3APictures%2FSub%2Fa.jpg"
    private val pickedFile = "$provider/document/primary%3APictures%2FSub%2Fa.jpg"
    private val otherFile = "$provider/tree/primary%3APictures/document/primary%3APictures%2Fa.jpg"

    @Test
    fun sameFileIsRecognizedWhateverTheGrantedFolder() {
        val key = SharedCustomizationPlanner.keyOf(viaParent)
        assertEquals(key, SharedCustomizationPlanner.keyOf(viaChild))
        assertEquals(key, SharedCustomizationPlanner.keyOf(pickedFile))
        assertNotEquals(key, SharedCustomizationPlanner.keyOf(otherFile))
        assertNotEquals(key, SharedCustomizationPlanner.keyOf(viaParent.replace("com.android", "com.other")))
        assertTrue(viaChild.endsWith(SharedCustomizationPlanner.uriSuffixOf(viaParent)))
    }

    @Test
    fun oldestCustomizationWinsAndOtherFilesAreUntouched() {
        val plan = SharedCustomizationPlanner.planUnification(
            listOf(
                Row(9L, viaChild, "new", "newF"),
                Row(2L, viaParent, null, null),
                Row(5L, pickedFile, "old", null),
                Row(7L, otherFile, "other", null),
            ),
        )
        assertEquals(1, plan.conflictCount)
        assertEquals(
            setOf(Row(9L, viaChild, "old", null), Row(2L, viaParent, "old", null)),
            plan.updates.toSet(),
        )
    }

    @Test
    fun fillingAnUncustomizedCopyIsNotAConflictAndResultIsStable() {
        val rows = listOf(Row(1L, viaParent, "f", "g"), Row(2L, viaChild, null, null))
        val plan = SharedCustomizationPlanner.planUnification(rows)
        assertEquals(0, plan.conflictCount)
        assertEquals(1, plan.updates.size)
        assertTrue(SharedCustomizationPlanner.planUnification(listOf(rows[0]) + plan.updates).updates.isEmpty())
    }
}
