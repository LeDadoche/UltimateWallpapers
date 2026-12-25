// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import kotlin.math.min
import kotlin.random.Random

/**
 * Pure, deterministic-testable planner for the single-cursor non-repeating shuffle queue.
 * Guarantees every media in an album appears exactly once per cycle before reshuffling,
 * prevents back-to-back / too-early repeats across cycle boundaries, and supports
 * refreshing the upcoming unplayed order on app restart.
 */
object ShuffleQueuePlanner {

    fun buildNonRepeatingCycle(
        allIds: List<Long>,
        recentMediaIds: List<Long> = emptyList(),
        random: Random = Random.Default,
    ): List<Long> {
        if (allIds.size <= 1) return allIds.toList()

        val result = allIds.toMutableList()
        // Fisher-Yates shuffle
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }

        if (recentMediaIds.isEmpty()) return result

        // Avoid repeating the exact last media at index 0, and for larger albums keep recent media
        // out of the very first slots of the new cycle.
        val guardWindow = if (result.size > 10) min(3, result.size / 4) else 1
        val avoidSet = recentMediaIds.take(min(5, result.size - guardWindow)).toSet()
        val lastPlayed = recentMediaIds.firstOrNull()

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

        return result
    }

    /**
     * Refreshes the random order of all not-yet-shown items strictly AFTER [currentPos],
     * keeping played items (0..currentPos) intact so no item repeats in the current cycle.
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
        return head + tail
    }

    /**
     * Moves or inserts [targetMediaId] right after [currentPos] (and right before the upcoming item)
     * without introducing duplicates. Returns the updated queue and the new cursor position of [targetMediaId].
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
        val existingIdx = mutable.indexOf(targetMediaId)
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
}
