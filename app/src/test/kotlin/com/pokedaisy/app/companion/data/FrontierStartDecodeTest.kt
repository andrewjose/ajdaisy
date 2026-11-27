package com.pokedaisy.app.companion.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NATIVE_FRONTIER_START (Battle Frontier Start v1.48): a NEW GAME played headless to free roam at the Battle Frontier,
 * where the hack hands over a six-mon Lv50 team (the `frontier_start` fixture's README). What each check expects is
 * what the game's own POKéMON screen showed.
 */
class FrontierStartDecodeTest {
    private val cfg = NATIVE_FRONTIER_START

    @Test
    fun `the new game's party, place and money`() {
        activeGame = GameKind.EMERALD
        val t = decodeNative("frontier_start", cfg)
        assertEquals(
            listOf("Latios" to 50, "Metagross" to 50, "Swampert" to 50, "Salamence" to 50, "Snorlax" to 50, "Suicune" to 50),
            t.party.map { speciesName(it.species) to it.level },
        )
        assertEquals(listOf(160, 163, 205, 170, 253, 207), t.party.map { it.maxHp })
        assertTrue(t.party.all { it.hp == it.maxHp })
        assertPocketsInRange(t)
        assertFalse(t.inBattle)
        assertEquals(3000L, t.money)
        // The Battle Frontier's outside (MAPSEC_BATTLE_FRONTIER): Emerald's map sections.
        assertEquals(0x3A, t.regionMapSectionId)
    }

    @Test
    fun `the release is recognised and its RAM vouched for`() {
        assertTrue(TelemetrySampler.FRONTIER_START_V1_48_SHA1 in TelemetrySampler.SUPPORTED_HACK_SHA1S)
    }
}
