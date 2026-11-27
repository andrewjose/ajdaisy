package com.pokedaisy.app.companion.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The PKDAISY table (FrontierStartDescriptor.kt): a ROM carrying v1.48's addresses under every key gives back v1.48's
 * hand-checked config and records (gamedata/gen3/descriptor_keys/frontier_start.txt is that list, written by
 * scripts/gen_descriptor.py from the same TOML), each codeCrcs from the ROM's own bytes.
 */
class FrontierStartDescriptorTest {
    private val v148: List<Pair<String, Long>> =
        (File("../gamedata/gen3/descriptor_keys/frontier_start.txt").takeIf { it.isFile }
            ?: File("gamedata/gen3/descriptor_keys/frontier_start.txt"))
            .readLines().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(' ').let { (k, v) -> k to v.removePrefix("0x").toLong(16) } }

    /** A 16 MB ROM of zeros with a table near its end, and a reader over it. */
    private fun rom(entries: List<Pair<String, Long>>, game: String = PkDaisyTable.GAME_FRONTIER_START): MemoryReader {
        val size = 0x1000000
        val b = ByteArray(size)
        val at = 0xF00000 + 0x10   // 4-byte aligned, past a 1 MB chunk boundary from the end
        "PKDAISY".toByteArray().copyInto(b, at)
        game.toByteArray().copyInto(b, at + 8)
        fun u16(o: Int, v: Int) { b[o] = v.toByte(); b[o + 1] = (v shr 8).toByte() }
        fun u32(o: Int, v: Long) { for (k in 0..3) b[o + k] = (v shr (8 * k)).toByte() }
        u16(at + 0x20, 1)
        u16(at + 0x22, entries.size)
        entries.forEachIndexed { i, (k, v) ->
            val o = at + 0x24 + i * 36
            k.toByteArray().copyInto(b, o)
            u32(o + 32, v)
        }
        return object : MemoryReader {
            override fun readCoreMemory(addr: Long, size: Int): ByteArray {
                val o = (addr - 0x08000000L).toInt()
                return b.copyOfRange(o, minOf(b.size, o + size))
            }
        }
    }

    @Test
    fun `the key list is the generated one`() {
        assertEquals(FRONTIER_START_DESCRIPTOR_KEYS, v148.map { it.first })
    }

    @Test
    fun `v1_48's addresses give v1_48's config and records`() {
        val set = frontierStartFromRom(rom(v148), 0x1000000L)
        assertNotNull(set)
        set!!
        val v = FRONTIER_START_V1_48
        val zeroCrc = crc32(ByteArray(32))
        assertEquals(v.config, set.config)
        assertEquals(0x0203D482L, set.ewramEnd)
        assertTrue(set.fieldItemsFree)
        // Every field but the CRCs, which come from this ROM of zeros.
        assertEquals(v.fieldItems.copy(codeCrcs = emptyList(), party = null, pc = null, fly = null, flight = null),
            set.fieldItems.copy(codeCrcs = emptyList(), party = null, pc = null, fly = null, flight = null))
        assertEquals(v.fieldItems.party!!.copy(codeCrcs = emptyList()), set.fieldItems.party!!.copy(codeCrcs = emptyList()))
        assertEquals(v.fieldItems.pc!!.copy(codeCrcs = emptyList()), set.fieldItems.pc!!.copy(codeCrcs = emptyList()))
        assertEquals(v.fieldItems.fly!!.copy(codeCrcs = emptyList()), set.fieldItems.fly!!.copy(codeCrcs = emptyList()))
        assertEquals(v.fieldItems.flight!!.copy(codeCrcs = emptyList()), set.fieldItems.flight!!.copy(codeCrcs = emptyList()))
        assertEquals(v.flash.copy(codeCrcs = emptyList()), set.flash.copy(codeCrcs = emptyList()))
        assertEquals(v.tm.copy(codeCrcs = emptyList()), set.tm.copy(codeCrcs = emptyList()))
        // Each record's CRC list: one per function, in its own order, each the ROM's.
        assertEquals(v.fieldItems.codeCrcs.size, set.fieldItems.codeCrcs.size)
        assertEquals(v.fieldItems.flight!!.codeCrcs.size, set.fieldItems.flight!!.codeCrcs.size)
        assertEquals(v.fieldItems.fly!!.codeCrcs.size, set.fieldItems.fly!!.codeCrcs.size)
        assertTrue(set.flash.codeCrcs.all { it == zeroCrc })
    }

    @Test
    fun `no table, another game's table, a missing key, an unfilled address`() {
        val none = object : MemoryReader {
            override fun readCoreMemory(addr: Long, size: Int) = ByteArray(size)
        }
        assertNull(frontierStartFromRom(none, 0x1000000L))
        assertNull(frontierStartFromRom(rom(v148, game = "SOMETHING_ELSE"), 0x1000000L))
        assertNull(frontierStartFromRom(rom(v148.drop(1)), 0x1000000L))
        assertNull(frontierStartFromRom(rom(v148.map { (k, v) -> k to if (k == "config.playerParty") 0L else v }), 0x1000000L))
    }

    @Test
    fun `a build whose EWRAM reaches the companion's gets no field items`() {
        val big = v148.map { (k, v) -> k to if (k == "meta.ewramEnd") 0x0203FE00L else v }
        val set = frontierStartFromRom(rom(big), 0x1000000L)!!
        assertTrue(!set.fieldItemsFree)
    }
}
