package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.domain.model.MetaPreview

internal fun heroSlotIdentity(item: MetaPreview): String = "${item.apiType}:${item.id}"

/** Allocate the existing Hero slots only among eligible rows. Refill holes
 * caused by duplicate items or short rows without changing the user row order.
 */
internal fun allocateHeroSlots(candidates: List<List<MetaPreview>>, limit: Int = 7): List<MetaPreview> {
    if (limit <= 0) return emptyList()
    val eligible = candidates.filter { it.isNotEmpty() }
    if (eligible.isEmpty()) return emptyList()
    val seen = mutableSetOf<String>()
    val selected = mutableListOf<MetaPreview>()
    val positions = IntArray(eligible.size)
    fun takeUnique(index: Int, quota: Int) {
        var count = 0
        val row = eligible[index]
        while (positions[index] < row.size && count < quota && selected.size < limit) {
            val item = row[positions[index]++]
            if (seen.add(heroSlotIdentity(item))) {
                selected += item
                count++
            }
        }
    }
    val base = limit / eligible.size
    val extra = limit % eligible.size
    eligible.indices.forEach { index ->
        takeUnique(index, base + if (index < extra) 1 else 0)
    }
    while (selected.size < limit) {
        val before = selected.size
        eligible.indices.forEach { takeUnique(it, 1) }
        if (selected.size == before) break
    }
    return selected
}
