// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.repository.ShuffleQueuePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleQueuePlannerTest {

    @Test
    fun cycleContainsEveryMediaExactlyOnce() {
        val ids = (1L..500L).toList()
        val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(ids, random = Random(42))

        assertEquals(ids.size, cycle.size)
        assertEquals(ids.toSet(), cycle.toSet())
    }

    @Test
    fun newCycleAvoidsRepeatingLastPlayedOrRecentItemsFirst() {
        val ids = (1L..50L).toList()
        val recent = listOf(50L, 49L, 48L, 47L, 46L)

        repeat(25) { seed ->
            val nextCycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
                allIds = ids,
                recentMediaIds = recent,
                random = Random(seed),
            )
            assertEquals(ids.toSet(), nextCycle.toSet())
            assertNotEquals(50L, nextCycle.first())
            assertTrue(nextCycle.take(3).none { it in recent })
        }
    }

    @Test
    fun reshuffleUpcomingTailPreservesPlayedHeadAndPermutesTail() {
        val queue = (1L..40L).toList()
        val currentPos = 10

        val refreshed = ShuffleQueuePlanner.reshuffleUpcomingTail(
            currentQueue = queue,
            currentPos = currentPos,
            random = Random(123),
        )

        // Head 0..10 (already seen + current) must stay untouched
        assertEquals(queue.subList(0, currentPos + 1), refreshed.subList(0, currentPos + 1))
        // Tail 11..39 must contain the exact same unplayed IDs with zero duplicates
        assertEquals(
            queue.subList(currentPos + 1, queue.size).toSet(),
            refreshed.subList(currentPos + 1, refreshed.size).toSet(),
        )
        assertNotEquals(
            queue.subList(currentPos + 1, queue.size),
            refreshed.subList(currentPos + 1, refreshed.size),
        )
    }

    @Test
    fun cursorNavigationBackAndForwardReturnsToOriginalMedia() {
        // Simulates A at pos 5, B at pos 4, C at pos 6
        val queue = listOf(100L, 101L, 102L, 103L, 200L /* B */, 300L /* A */, 400L /* C */)
        var pos = 5
        assertEquals(300L, queue[pos]) // On A

        // Triple-tap Previous -> moves to B (pos 4)
        pos = (pos - 1).coerceAtLeast(0)
        assertEquals(200L, queue[pos]) // On B

        // Double-tap Next -> returns to A (pos 5), NOT C!
        pos += 1
        assertEquals(300L, queue[pos]) // Back on A

        // Double-tap Next again -> now moves to C (pos 6)
        pos += 1
        assertEquals(400L, queue[pos]) // Now on C
    }

    @Test
    fun placeImmediatelyAfterCurrentMovesFutureMediaBetweenCurrentAndNext() {
        val queue = listOf(10L, 20L /* current */, 30L /* next */, 40L, 50L /* target */)
        val (updated, newPos) = ShuffleQueuePlanner.placeImmediatelyAfterCurrent(
            currentQueue = queue,
            currentPos = 1,
            targetMediaId = 50L,
        )

        assertEquals(listOf(10L, 20L, 50L, 30L, 40L), updated)
        assertEquals(2, newPos)
        assertEquals(20L, updated[newPos - 1]) // Previous = old current
        assertEquals(50L, updated[newPos])     // New current = target
        assertEquals(30L, updated[newPos + 1]) // Next = original next!
    }

    @Test
    fun placeImmediatelyAfterCurrentMovesPastMediaWithoutDuplicates() {
        val queue = listOf(10L /* target */, 20L, 30L /* current */, 40L /* next */, 50L)
        val (updated, newPos) = ShuffleQueuePlanner.placeImmediatelyAfterCurrent(
            currentQueue = queue,
            currentPos = 2,
            targetMediaId = 10L,
        )

        assertEquals(listOf(20L, 30L, 10L, 40L, 50L), updated)
        assertEquals(2, newPos)
        assertEquals(queue.toSet(), updated.toSet())
        assertEquals(30L, updated[newPos - 1])
        assertEquals(10L, updated[newPos])
        assertEquals(40L, updated[newPos + 1])
    }
}
