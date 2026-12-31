// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MIN_FAVORITE_WEIGHT
import java.util.PriorityQueue
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure, deterministic-testable planner for the single-cursor shuffle queue.
 * Guarantees every non-favorite media appears once per cycle and favorites appear
 * [favoriteWeight] times (when both favorites and non-favorites exist), spaces out
 * repeated favorites to avoid consecutive duplicates, prevents too-early repeats
 * across cycle boundaries, and supports refreshing the upcoming unplayed order.
 */
object ShuffleQueuePlanner {

    /**
     * How many times each favorite really appears per cycle of these media. Once when there is nothing
     * to favor. A lone favorite is limited in a small album, where it would otherwise follow itself.
     */
    fun effectiveFavoriteWeight(allIds: Collection<Long>, favoriteIds: Set<Long>, favoriteWeight: Int): Int {
        val favoriteCount = allIds.count { it in favoriteIds }
        val otherCount = allIds.size - favoriteCount
        if (favoriteWeight <= 1 || favoriteCount == 0 || otherCount == 0) return 1
        val weight = favoriteWeight.coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT)
        return if (favoriteCount == 1) weight.coerceAtMost(otherCount + 1) else weight
    }

    fun buildNonRepeatingCycle(
        allIds: List<Long>,
        recentMediaIds: List<Long> = emptyList(),
        random: Random = Random.Default,
        favoriteIds: Set<Long> = emptySet(),
        favoriteWeight: Int = 1,
    ): List<Long> {
        if (allIds.size <= 1) return allIds.toList()

        val effectiveWeight = effectiveFavoriteWeight(allIds, favoriteIds, favoriteWeight)

        val result = if (effectiveWeight > 1) {
            ArrayList<Long>(allIds.size * 2).apply {
                for (id in allIds) {
                    val count = if (id in favoriteIds) effectiveWeight else 1
                    repeat(count) { add(id) }
                }
            }
        } else {
            allIds.toMutableList()
        }

        // Fisher-Yates shuffle
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }

        val lastPlayed = recentMediaIds.firstOrNull()
        if (recentMediaIds.isNotEmpty()) {
            // Avoid repeating the exact last media at index 0, and for larger albums keep recent media
            // out of the very first slots of the new cycle.
            val guardWindow = if (result.size > 10) min(3, result.size / 4) else 1
            val avoidSet = recentMediaIds.take(min(5, (result.size - guardWindow).coerceAtLeast(1))).toSet()

            for (slot in 0 until guardWindow) {
                val candidate = result[slot]
                val shouldSwap = (slot == 0 && candidate == lastPlayed) || (candidate in avoidSet)
                if (shouldSwap) {
                    val safeIndices = (guardWindow until result.size).filter { result[it] !in avoidSet }
                    val swapTarget = if (safeIndices.isNotEmpty()) {
                        safeIndices[random.nextInt(safeIndices.size)]
                    } else if (slot == 0 && lastPlayed != null && result.size > 1) {
                        (1 until result.size).firstOrNull { result[it] != lastPlayed } ?: continue
                    } else {
                        continue
                    }
                    val tmp = result[slot]
                    result[slot] = result[swapTarget]
                    result[swapTarget] = tmp
                }
            }
        }

        if (effectiveWeight > 1) {
            separateAdjacentDuplicatesInPlace(
                list = result,
                precedingId = lastPlayed,
                random = random,
            )
        }

        return result
    }

    /**
     * Refreshes the random order of all not-yet-shown items strictly AFTER [currentPos],
     * keeping played items (0..currentPos) intact and spacing out any repeated favorites
     * (including avoiding repeating [currentQueue][clampedPos] at the start of the tail).
     */
    fun reshuffleUpcomingTail(
        currentQueue: List<Long>,
        currentPos: Int,
        random: Random = Random.Default,
    ): List<Long> {
        if (currentQueue.size <= 2) return currentQueue
        val clampedPos = currentPos.coerceIn(0, currentQueue.lastIndex)
        if (clampedPos >= currentQueue.lastIndex - 1) return currentQueue

        val head = currentQueue.subList(0, clampedPos + 1)
        val tail = currentQueue.subList(clampedPos + 1, currentQueue.size).toMutableList()
        for (i in tail.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = tail[i]
            tail[i] = tail[j]
            tail[j] = tmp
        }
        separateAdjacentDuplicatesInPlace(
            list = tail,
            precedingId = currentQueue[clampedPos],
            random = random,
        )
        return head + tail
    }

    /**
     * Applies best-effort anti-adjacency spacing to an upcoming tail list without losing
     * or altering its multiset of items, also avoiding [precedingId] at index 0 when possible.
     */
    fun spaceOutWithoutAdjacents(
        items: List<Long>,
        precedingId: Long? = null,
        random: Random = Random.Default,
    ): List<Long> {
        if (items.size <= 1) return items.toList()
        val mutable = items.toMutableList()
        separateAdjacentDuplicatesInPlace(mutable, precedingId = precedingId, random = random)
        return mutable
    }

    /**
     * Moves or inserts [targetMediaId] right after [currentPos] (and right before the upcoming item).
     * When [targetMediaId] appears multiple times (favorite), preferentially removes its next
     * upcoming occurrence after [currentPos] (or the first available occurrence) rather than all of them.
     */
    fun placeImmediatelyAfterCurrent(
        currentQueue: List<Long>,
        currentPos: Int,
        targetMediaId: Long,
    ): Pair<List<Long>, Int> {
        if (currentQueue.isEmpty()) return listOf(targetMediaId) to 0
        val clampedPos = currentPos.coerceIn(0, currentQueue.lastIndex)
        if (currentQueue[clampedPos] == targetMediaId) {
            return currentQueue to clampedPos
        }

        val mutable = currentQueue.toMutableList()
        val nextOccurrenceIdx = (clampedPos + 1 until mutable.size).firstOrNull { mutable[it] == targetMediaId }
        val existingIdx = nextOccurrenceIdx ?: mutable.indexOf(targetMediaId)
        var adjustedCurrentPos = clampedPos
        if (existingIdx >= 0) {
            mutable.removeAt(existingIdx)
            if (existingIdx < adjustedCurrentPos) {
                adjustedCurrentPos -= 1
            }
        }
        val insertIndex = (adjustedCurrentPos + 1).coerceIn(0, mutable.size)
        mutable.add(insertIndex, targetMediaId)
        return mutable to insertIndex
    }

    /** Adds [newItems] at random places in [tail] while preserving the relative order of its items. */
    fun insertAtRandomPositions(
        tail: List<Long>,
        newItems: List<Long>,
        random: Random = Random.Default,
    ): List<Long> {
        val result = tail.toMutableList()
        for (item in newItems.shuffled(random)) {
            result.add(random.nextInt(result.size + 1), item)
        }
        return result
    }

    /**
     * Locates the playing item in a queue that may have lost rows (media deleted from the album).
     * [positions] are the original, possibly gapped positions of the surviving [mediaIds].
     * The exact slot wins over a search by id, because favorites appear several times per cycle.
     * If the playing media itself is gone, returns the item that was due next (or the last one).
     */
    fun locateCursorAfterRemovals(
        positions: List<Int>,
        mediaIds: List<Long>,
        currentPosition: Int,
        currentMediaId: Long,
    ): Int {
        if (mediaIds.isEmpty()) return 0
        val exact = positions.indexOf(currentPosition)
        if (exact >= 0 && mediaIds[exact] == currentMediaId) return exact
        val byId = mediaIds.indexOf(currentMediaId)
        if (byId >= 0) return byId
        return positions.count { it < currentPosition }.coerceAtMost(mediaIds.lastIndex)
    }

    private fun separateAdjacentDuplicatesInPlace(
        list: MutableList<Long>,
        precedingId: Long?,
        random: Random,
    ) {
        val n = list.size
        if (n == 0) return

        // Fast check: if no conflict at index 0 and no adjacent duplicates, nothing to do.
        if (!hasAdjacencyConflict(list, precedingId)) return

        // Pass 1: local non-destructive swaps / moves to preserve Fisher-Yates randomness.
        repeat(2) {
            if (precedingId != null && list[0] == precedingId) {
                val swapIdx = findSafeSwapIndex(list, 0, precedingId, random)
                if (swapIdx >= 0) {
                    val tmp = list[0]
                    list[0] = list[swapIdx]
                    list[swapIdx] = tmp
                }
            }
            for (i in 1 until n) {
                if (list[i] != list[i - 1]) continue
                val swapIdx = findSafeSwapIndex(list, i, precedingId, random)
                if (swapIdx >= 0) {
                    val tmp = list[i]
                    list[i] = list[swapIdx]
                    list[swapIdx] = tmp
                } else {
                    val insertIdx = findSafeInsertIndex(list, i, precedingId, random)
                    if (insertIdx >= 0) {
                        val item = list.removeAt(i)
                        val target = if (insertIdx > i) insertIdx - 1 else insertIdx
                        list.add(target, item)
                    }
                }
            }
            if (!hasAdjacencyConflict(list, precedingId)) return
        }

        // Pass 2: max-frequency greedy placement guarantees zero adjacent duplicates
        // whenever mathematically possible (maxFreq <= (n + 1) / 2).
        val counts = LinkedHashMap<Long, Int>()
        for (id in list) {
            counts[id] = (counts[id] ?: 0) + 1
        }
        val maxCount = counts.values.maxOrNull() ?: 0
        // If avoiding precedingId at 0 is feasible without forcing an internal adjacency, keep it;
        // otherwise prioritize zero internal adjacencies when possible.
        val effectivePreceding = if (precedingId != null && (counts[precedingId] ?: 0) <= n / 2) {
            precedingId
        } else if (maxCount > (n + 1) / 2) {
            precedingId
        } else {
            null
        }

        data class Bucket(val id: Long, var remaining: Int, var tieBreaker: Int)

        val heap = PriorityQueue<Bucket>(
            compareByDescending<Bucket> { it.remaining }.thenBy { it.tieBreaker },
        )
        for ((id, count) in counts) {
            heap.add(Bucket(id = id, remaining = count, tieBreaker = random.nextInt()))
        }

        val rebuilt = ArrayList<Long>(n)
        var prev: Long? = effectivePreceding
        while (heap.isNotEmpty()) {
            val first = heap.poll()!!
            val chosen = if (first.id == prev && heap.isNotEmpty()) {
                val second = heap.poll()!!
                heap.add(first)
                second
            } else {
                first
            }
            rebuilt.add(chosen.id)
            prev = chosen.id
            chosen.remaining -= 1
            if (chosen.remaining > 0) {
                chosen.tieBreaker = random.nextInt()
                heap.add(chosen)
            }
        }

        list.clear()
        list.addAll(rebuilt)
    }

    private fun hasAdjacencyConflict(list: List<Long>, precedingId: Long?): Boolean {
        if (list.isEmpty()) return false
        if (precedingId != null && list[0] == precedingId) return true
        for (i in 1 until list.size) {
            if (list[i] == list[i - 1]) return true
        }
        return false
    }

    private fun findSafeSwapIndex(
        list: List<Long>,
        index: Int,
        precedingId: Long?,
        random: Random,
    ): Int {
        val n = list.size
        val start = random.nextInt(n)
        val a = list[index]
        for (step in 0 until n) {
            val j = (start + step) % n
            if (j == index) continue
            val b = list[j]
            if (a == b) continue

            // Check neighbors of `index` after placing `b` there
            val leftOfI = if (index == 0) precedingId else if (index - 1 == j) a else list[index - 1]
            val rightOfI = if (index + 1 >= n) null else if (index + 1 == j) a else list[index + 1]
            if (b == leftOfI || b == rightOfI) continue

            // Check neighbors of `j` after placing `a` there
            val leftOfJ = if (j == 0) precedingId else if (j - 1 == index) b else list[j - 1]
            val rightOfJ = if (j + 1 >= n) null else if (j + 1 == index) b else list[j + 1]
            if (a == leftOfJ || a == rightOfJ) continue

            return j
        }
        return -1
    }

    private fun findSafeInsertIndex(
        list: List<Long>,
        fromIndex: Int,
        precedingId: Long?,
        random: Random,
    ): Int {
        val n = list.size
        val item = list[fromIndex]
        val start = random.nextInt(n + 1)
        for (step in 0..n) {
            val pos = (start + step) % (n + 1)
            if (pos == fromIndex || pos == fromIndex + 1) continue
            val left = when {
                pos == 0 -> precedingId
                pos - 1 == fromIndex -> if (fromIndex == 0) precedingId else list[fromIndex - 1]
                else -> list[pos - 1]
            }
            val right = when {
                pos >= n -> null
                pos == fromIndex -> if (fromIndex + 1 < n) list[fromIndex + 1] else null
                else -> list[pos]
            }
            if (item != left && item != right) return pos
        }
        return -1
    }
}
