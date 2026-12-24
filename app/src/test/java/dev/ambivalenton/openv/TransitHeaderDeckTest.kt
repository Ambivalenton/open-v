// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import dev.ambivalenton.openv.data.model.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TransitHeaderDeckTest {
    @Test fun bothLanguagesHaveIndependentCompleteTextsAndFactSources() {
        val entries = journeyContentCatalog
        assertTrue(entries.size > 1_000)
        assertEquals(entries.size, entries.distinctBy { it.id }.size)
        assertEquals(entries.size * 2, entries.flatMap { listOf(it.german, it.english) }.toSet().size)
        for (entry in entries) {
            assertEquals(entry, editorialContentForText(entry.german))
            assertEquals(entry, editorialContentForText(entry.english))
            if (entry.kind == JourneyContentKind.FACT) {
                assertTrue(entry.sourceUrl?.startsWith("https://") == true)
                assertNotNull(entry.verifiedOn)
            }
        }
        // Historical non-transit facts must never reappear under their old identifiers.
        assertFalse(entries.any {
            it.kind == JourneyContentKind.FACT && it.id.removePrefix("facts-").toInt() in 212..549
        })
    }

    @Test fun everyRoundIsCompleteAndEveryBlockHasTheEditorialMix() {
        val kinds = journeyContentCatalog.associate { it.text to it.kind }
        val deck = TransitHeaderDeck(random = Random(185))
        var previous: String? = null
        repeat(5) {
            val round = List(kinds.size) { deck.next() }
            assertNotEquals(previous, round.first())
            assertEquals(kinds.keys, round.toSet())
            for (block in round.chunked(10)) {
                val group = block.map { kinds.getValue(it) }
                assertEquals(7, group.count { it == JourneyContentKind.FACT })
                assertEquals(2, group.count { it == JourneyContentKind.SATIRE })
                assertEquals(1, group.count { it == JourneyContentKind.THOUGHT || it == JourneyContentKind.HAIKU })
            }
            previous = round.last()
        }
    }

    @Test fun smallCustomPoolsStillWorkAcrossBoundaries() {
        val deck = TransitHeaderDeck(listOf("A", "B"), Random(185))
        assertTrue(List(100) { deck.next() }.zipWithNext().all { (a, b) -> a != b })
        assertEquals("A", TransitHeaderDeck(listOf("A")).next())
    }
}
