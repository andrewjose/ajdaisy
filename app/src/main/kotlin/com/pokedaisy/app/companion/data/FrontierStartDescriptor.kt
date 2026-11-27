package com.pokedaisy.app.companion.data

/**
 * Battle Frontier Start (andrewjose/pokeemerald-frontier-start): its config and records, the hash-matched v1.48's
 * ([FRONTIER_START_V1_48]) or any build's own from its ROM's PKDAISY table ([PkDaisyTable]), so a new release of the
 * hack needs no new SHA-1 here.
 *
 * [ewramEnd]: where the build's EWRAM symbols end. The companion's own EWRAM (the PC menu's script at
 * [PcMenuScript.RAM], FLIGHT's scratch, the field items' scratch word and the PC's script bytes, all at or past
 * 0x0203FD00) must be free, so a build whose EWRAM reaches it gets no field items and no PC menu ([fieldItemsFree]).
 */
data class FrontierStartSet(
    val config: NativeConfig,
    val fieldItems: FieldItemFns,
    val flash: FlashFns,
    val tm: TmFns,
    val ewramEnd: Long,
) {
    val fieldItemsFree: Boolean get() = ewramEnd <= PcMenuScript.RAM
}

/** v1.48 (sha1 58dff504...): the generated configs, checked headless (the frontier_start fixture, pd_sim). */
val FRONTIER_START_V1_48: FrontierStartSet by lazy {
    FrontierStartSet(NATIVE_FRONTIER_START, FIELD_ITEMS_FRONTIER_START, FLASH_FRONTIER_START, TM_FRONTIER_START, 0x0203D482L)
}

/** The Battle Frontier Start build running now, if any (set by detection, null for every other game). */
@Volatile var activeFrontierStart: FrontierStartSet? = null

/**
 * A pokeemerald build's address table in its own ROM, written by its build from its ELF
 * (pokeemerald-frontier-start: tools/pokedaisy/fill_descriptor.py, docs/pokedaisy.md):
 *
 *     0x00  char  magic[8]   "PKDAISY\0"
 *     0x08  char  game[24]   "BATTLE_FRONTIER_START\0..."
 *     0x20  u16   version    1
 *     0x22  u16   count
 *     0x24  count x { char key[32]; u32 addr; }   key: "config.playerParty", "FLY.flagGet", ...
 *
 * 4-byte aligned. A key whose address is 0 was never filled (a build that skipped the fill step): no table.
 */
object PkDaisyTable {
    private val MAGIC = "PKDAISY".toByteArray(Charsets.US_ASCII) + byteArrayOf(0)
    const val GAME_FRONTIER_START = "BATTLE_FRONTIER_START"
    private const val ENTRY = 36
    private const val MAX_ENTRIES = 512

    /** The table's game and its keys, or null if the ROM has none (or a broken one). */
    fun read(reader: MemoryReader, romSize: Long): Pair<String, Map<String, Long>>? {
        val at = find(reader, romSize) ?: return null
        val head = reader.readCoreMemory(0x08000000L + at, 0x24)
        val game = String(head, 8, 24, Charsets.US_ASCII).substringBefore('\u0000')
        val version = u16(head, 0x20)
        val count = u16(head, 0x22)
        if (version != 1 || count == 0 || count > MAX_ENTRIES) return null
        val body = reader.readCoreMemory(0x08000000L + at + 0x24, count * ENTRY)
        val map = LinkedHashMap<String, Long>(count)
        for (i in 0 until count) {
            val o = i * ENTRY
            val key = String(body, o, 32, Charsets.US_ASCII).substringBefore('\u0000')
            val addr = u32(body, o + 32)
            if (key.isEmpty() || addr == 0L) return null
            map[key] = addr
        }
        return game to map
    }

    /** The table's ROM offset: the magic at a 4-byte boundary, read 1 MB at a time from the ROM's end (the linker puts
     * the hack's own new data late). */
    private fun find(reader: MemoryReader, romSize: Long): Long? {
        val chunk = 1 shl 20
        var end = romSize
        while (end > 0) {
            val start = maxOf(0L, end - chunk)
            val bytes = reader.readCoreMemory(0x08000000L + start, (end - start + 8).coerceAtMost(romSize - start).toInt())
            var i = ((bytes.size - MAGIC.size) / 4) * 4
            while (i >= 0) {
                if (bytes[i] == MAGIC[0] && matches(bytes, i)) return start + i
                i -= 4
            }
            end = start
        }
        return null
    }

    private fun matches(b: ByteArray, at: Int) = at + MAGIC.size <= b.size && MAGIC.indices.all { b[at + it] == MAGIC[it] }
    private fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, o: Int) = (0..3).fold(0L) { v, k -> v or ((b[o + k].toLong() and 0xFF) shl (8 * k)) }
}

/** Battle Frontier Start's set from a ROM's PKDAISY table, its CRCs from the ROM itself ([crc32] of each function's
 * first 32 bytes, THUMB bit cleared), or null if the ROM has no table for it. */
fun frontierStartFromRom(reader: MemoryReader, romSize: Long): FrontierStartSet? {
    val (game, keys) = runCatching { PkDaisyTable.read(reader, romSize) }.getOrNull() ?: return null
    if (game != PkDaisyTable.GAME_FRONTIER_START) return null
    val missing = FRONTIER_START_DESCRIPTOR_KEYS.filter { it !in keys }
    if (missing.isNotEmpty()) { Logs.i("PKDAISY table: missing ${missing.take(5)} (${missing.size})"); return null }
    return frontierStartFromDescriptor(keys) { a -> crc32(reader.readCoreMemory(a and 1L.inv(), 32)) }
}
