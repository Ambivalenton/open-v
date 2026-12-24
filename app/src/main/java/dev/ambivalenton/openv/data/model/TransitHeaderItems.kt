// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.localization.serviceLanguage
import kotlin.random.Random

val transitQuotes: List<String> get() = journeyContentCatalog
    .filter { it.kind == JourneyContentKind.THOUGHT }.map { it.text }
val transitFacts: List<String> get() = transitFactCatalog.map { it.text }
val transitHeaderItems: List<String> get() = journeyContentCatalog.map { it.text }

private const val BLOCK_SIZE = 10

/** Draw without replacement. Randomise the order within each ten, including the lyrical slot. */
private fun editorialRound(random: Random): MutableList<String> {
    val facts = mutableListOf<String>()
    val satire = mutableListOf<String>()
    val poetry = mutableListOf<String>()
    for (entry in journeyContentCatalog) {
        when (entry.kind) {
            JourneyContentKind.FACT -> facts
            JourneyContentKind.SATIRE -> satire
            JourneyContentKind.THOUGHT, JourneyContentKind.HAIKU -> poetry
            JourneyContentKind.TIP -> continue // Onboarding has its own cadence.
        }.add(entry.text)
    }
    check(facts.size == 7 * poetry.size && satire.size == 2 * poetry.size && poetry.isNotEmpty())
    facts.shuffle(random)
    satire.shuffle(random)
    poetry.shuffle(random)
    val result = ArrayList<String>(poetry.size * BLOCK_SIZE)
    for ((index, poem) in poetry.withIndex()) {
        val start = result.size
        repeat(7) { result.add(facts[index * 7 + it]) }
        repeat(2) { result.add(satire[index * 2 + it]) }
        result.add(poem)
        result.subList(start, result.size).shuffle(random)
    }
    return result
}

/** Custom pools retain plain shuffle semantics. The app always draws from the editorial pool. */
class TransitHeaderDeck(
    private val items: List<String>? = null,
    private val random: Random = Random.Default,
) {
    private val remaining = ArrayDeque<String>()
    private var last: String? = null

    init { if (items != null) require(items.isNotEmpty() && items.distinct().size == items.size) }

    @Synchronized
    fun next(): String {
        if (remaining.isEmpty()) {
            val shuffled = items?.toMutableList()?.apply { shuffle(random) } ?: editorialRound(random)
            if (shuffled.size > 1 && shuffled.first() == last) {
                // Stay inside the first block so the boundary fix preserves its 7:2:1 mix.
                val swap = random.nextInt(1, if (items == null) BLOCK_SIZE else shuffled.size)
                java.util.Collections.swap(shuffled, 0, swap)
            }
            remaining.addAll(shuffled)
        }
        return remaining.removeFirst().also { last = it }
    }
}

/** Shared across screen recreation; no timer, network access or recomposition-driven rotation. */
object TransitHeaderRotation {
    private val decks = mutableMapOf<String, TransitHeaderDeck>()
    @Synchronized
    fun next(): String = decks.getOrPut(serviceLanguage()) { TransitHeaderDeck() }.next()
}
