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

    @Test
    fun weightedCycleCountsFavoritesAndNonFavoritesExactly() {
        val ids = (1L..10L).toList()
        val favorites = setOf(2L, 7L)

        val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
            allIds = ids,
            favoriteIds = favorites,
            favoriteWeight = 3,
            random = Random(77),
        )

        val counts = cycle.groupingBy { it }.eachCount()
        assertEquals(2 * 3 + 8, cycle.size)
        for (id in ids) {
            val expected = if (id in favorites) 3 else 1
            assertEquals("Unexpected count for media $id", expected, counts[id])
        }
    }

    @Test
    fun weightedCycleAvoidsAdjacentDuplicatesWhenMathematicallyPossible() {
        // Tight case: 1 favorite (x3) + 2 non-favorites = 5 slots (maxFreq = 3 == (5 + 1) / 2)
        val tightIds = listOf(1L, 2L, 3L)
        repeat(40) { seed ->
            val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
                allIds = tightIds,
                favoriteIds = setOf(1L),
                favoriteWeight = 3,
                random = Random(seed),
            )
            assertEquals(5, cycle.size)
            for (i in 1 until cycle.size) {
                assertNotEquals("Adjacent duplicate at index $i for seed $seed: $cycle", cycle[i - 1], cycle[i])
            }
        }

        // Larger album with weight 5 and recentMediaIds guard
        val ids = (1L..20L).toList()
        val favorites = setOf(1L, 5L, 12L)
        repeat(40) { seed ->
            val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
                allIds = ids,
                recentMediaIds = listOf(1L, 2L, 3L),
                favoriteIds = favorites,
                favoriteWeight = 5,
                random = Random(seed),
            )
            assertEquals(3 * 5 + 17, cycle.size)
            assertNotEquals(1L, cycle.first())
            for (i in 1 until cycle.size) {
                assertNotEquals("Adjacent duplicate at index $i for seed $seed", cycle[i - 1], cycle[i])
            }
        }
    }

    @Test
    fun highestWeightAppliesInFullToLargeAlbums() {
        val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
            allIds = (1L..1_000L).toList(),
            favoriteIds = setOf(1L, 2L),
            favoriteWeight = 10,
            random = Random(3),
        )
        assertEquals(2 * 10 + 998, cycle.size)
        assertEquals(10, cycle.count { it == 1L })
    }

    @Test
    fun loneFavoriteNeverFollowsItselfInSmallAlbum() {
        repeat(40) { seed ->
            val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
                allIds = (1L..4L).toList(),
                favoriteIds = setOf(1L),
                favoriteWeight = 10,
                random = Random(seed),
            )
            // Three other media leave room for four appearances
            assertEquals(4, cycle.count { it == 1L })
            for (i in 1 until cycle.size) {
                assertNotEquals("Adjacent duplicate at index $i for seed $seed: $cycle", cycle[i - 1], cycle[i])
            }
        }
    }

    @Test
    fun weightedCycleKeepsSinglePassWhenAllMediaAreFavorites() {
        val ids = (1L..8L).toList()
        val cycle = ShuffleQueuePlanner.buildNonRepeatingCycle(
            allIds = ids,
            favoriteIds = ids.toSet(),
            favoriteWeight = 5,
            random = Random(99),
        )

        assertEquals(ids.size, cycle.size)
        assertEquals(ids.toSet(), cycle.toSet())
    }

    @Test
    fun reshuffleUpcomingTailAvoidsRepeatingCurrentAndAdjacentDuplicates() {
        // Current media is 1L (a favorite with 2 more occurrences in tail)
        val queue = listOf(9L, 1L /* current */, 1L, 2L, 1L, 3L, 4L, 5L)
        repeat(40) { seed ->
            val refreshed = ShuffleQueuePlanner.reshuffleUpcomingTail(
                currentQueue = queue,
                currentPos = 1,
                random = Random(seed),
            )
            assertEquals(queue.subList(0, 2), refreshed.subList(0, 2))
            assertEquals(queue.groupingBy { it }.eachCount(), refreshed.groupingBy { it }.eachCount())
            // First item of tail must not equal currentQueue[currentPos]
            assertNotEquals(1L, refreshed[2])
            for (i in 2 until refreshed.size) {
                assertNotEquals("Adjacent duplicate in tail at $i for seed $seed: $refreshed", refreshed[i - 1], refreshed[i])
            }
        }
    }

    @Test
    fun placeImmediatelyAfterCurrentRemovesOnlyNextOccurrenceForFavorites() {
        val queue = listOf(10L, 20L /* current */, 30L, 10L /* next fav */, 40L, 10L /* later fav */)
        val (updated, newPos) = ShuffleQueuePlanner.placeImmediatelyAfterCurrent(
            currentQueue = queue,
            currentPos = 1,
            targetMediaId = 10L,
        )

        assertEquals(listOf(10L, 20L, 10L, 30L, 40L, 10L), updated)
        assertEquals(2, newPos)
        assertEquals(3, updated.count { it == 10L })
    }

    @Test
    fun cursorStaysOnExactSlotWhenFavoriteAppearsSeveralTimes() {
        val ids = listOf(1L, 2L, 1L, 3L, 1L)
        assertEquals(2, ShuffleQueuePlanner.locateCursorAfterRemovals(ids.indices.toList(), ids, 2, 1L))
    }

    @Test
    fun cursorFollowsCurrentMediaWhenEarlierRowsWereRemoved() {
        // Original queue [9, 1, 2, 1, 3]; media 9 deleted, playing the second "1" (position 3)
        assertEquals(
            2,
            ShuffleQueuePlanner.locateCursorAfterRemovals(listOf(1, 2, 3, 4), listOf(1L, 2L, 1L, 3L), 3, 1L),
        )
    }

    @Test
    fun cursorMovesToNextItemWhenCurrentMediaWasRemoved() {
        // Original queue [1, 2, 3, 4]; playing 3 (position 2), then 1 and 3 are deleted: 4 was due next
        assertEquals(1, ShuffleQueuePlanner.locateCursorAfterRemovals(listOf(1, 3), listOf(2L, 4L), 2, 3L))
        // Current was the last item: fall back to the new last one
        assertEquals(1, ShuffleQueuePlanner.locateCursorAfterRemovals(listOf(0, 1), listOf(1L, 2L), 2, 3L))
    }

    @Test
    fun insertingNewMediaKeepsRelativeOrderOfUpcomingOnes() {
        val tail = (1L..50L).toList()
        repeat(20) { seed ->
            val result = ShuffleQueuePlanner.insertAtRandomPositions(tail, listOf(100L, 101L, 102L), Random(seed))
            assertEquals(53, result.size)
            assertEquals(tail, result.filter { it < 100L })
        }
    }
}
