package com.sonora.player.player

import com.sonora.player.domain.Entry
import com.sonora.player.domain.PlayStat
import com.sonora.player.domain.priorityEnd
import com.sonora.player.domain.smartShuffle
import kotlin.random.Random

// Logical positions are the rows shown in Compose. Media3 keeps its sources in timeline order.
internal class QueueLayout(
    val entries: List<Entry>,
    timeline: List<String> = entries.map { it.key },
) {
    val sources = timeline
    private val positions = entries.withIndex().associate { it.value.key to it.index }
    val permutation: IntArray? =
        if (sources.indices.all { entries[it].key == sources[it] }) null
        else
            IntArray(entries.size).also { indices ->
                sources.forEachIndexed { index, key -> indices[positions.getValue(key)] = index }
            }

    fun logicalIndex(key: String?) = positions[key] ?: -1

    fun sourceIndex(row: Int) = permutation?.get(row) ?: row

    fun toggle(
        active: Int,
        enabled: Boolean,
        random: Random = Random.Default,
        stats: Map<String, PlayStat> = emptyMap(),
        now: Long = System.currentTimeMillis(),
    ): QueueLayout {
        if (active !in entries.indices) return this
        val start = entries.priorityEnd(active)
        if (entries.size - start < 2) return this
        val next = entries.toMutableList()
        val future = next.subList(start, next.size)
        if (enabled) {
            val ordered =
                smartShuffle(
                    future.toList(),
                    { it.song },
                    stats,
                    now,
                    random,
                    avoidFirst = entries[active].song,
                )
            future.clear()
            future.addAll(ordered)
            if (future.first() == entries[start]) {
                java.util.Collections.swap(future, 0, random.nextInt(1, future.size))
            }
        } else future.sortBy { it.order }
        return QueueLayout(next, sources)
    }
}

/** Inserts an entry in both logical and timeline orders without disturbing the rest. */
internal fun insertPreservingQueueOrder(
    entries: List<Entry>,
    sources: List<String>,
    at: Int,
    entry: Entry,
): Pair<List<Entry>, List<String>> {
    val index = at.coerceIn(0, entries.size)
    require(sources.size == entries.size) { "Timeline and entries must match" }
    return entries.toMutableList().apply { add(index, entry) } to
        sources.toMutableList().apply { add(index, entry.key) }
}
