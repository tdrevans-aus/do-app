package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.data.RepeatUnit

// Spec 16 and Spec 17: the "My list" code shared with the website. Implements
// docs/web/LIST-FORMAT.md version 2 exactly (the website's web/src/lib/listcode.js is the
// other side, and docs/catalogue/listcode_v2.py is the reference). Spec 21: the same reader
// also reads version 3 (docs/catalogue/listcode_v3.py), where a choice carries the interval
// itself. The encoder still writes version 2, which is what the website writes until the
// version 3 reader has shipped. Version 1 is retired: a version 1 code reads as a bad code.
// Pure: no Android imports, on CorePurityTest's list.

/** A list read from a code: format version, areas, item numbers and frequency choices. */
data class ListPayload(
    val version: Int,
    /** Area ids in [ListCode.AREA_BITS] order. */
    val areas: List<String>,
    /** Item ordinals on the list, smallest first. */
    val ordinals: List<Int>,
    /**
     * Spec 17: version 2 frequency choices, ordinal to frequency index ([Frequencies]), only for
     * items whose choice is not the default. An index may be one this build does not know (a
     * newer website); [Frequencies.choiceFor] falls back to the default. Empty for version 3.
     */
    val choices: Map<Int, Int> = emptyMap(),
    /**
     * Spec 21: version 3 intervals, ordinal to every/unit, only for items whose interval is not
     * the default. Used as it is: not rounded to the frequency table, and not checked against
     * the job's choices. Empty for version 2.
     */
    val intervals: Map<Int, CatalogueInterval> = emptyMap(),
)

/** Why a code would not read. Every one but [VERSION] shows "That code didn't work". */
enum class ListCodeError {
    /** Nothing typed. */
    EMPTY,

    /** Longer than any valid code (154 characters): refused before decoding. */
    LONG,

    /** A character outside Crockford base32. */
    CHARS,

    /** Spare bits set, or a whole spare character: not the one code for its bytes. */
    NONCANONICAL,

    /** Too few bytes for a payload. */
    SHORT,

    /** The check byte does not match: a mistyped code. */
    CRC,

    /** Spec 17: a version 1 (or 0) code with a good check byte. Version 1 is retired. */
    OLD,

    /** A valid code from a newer format: "needs a newer version of Do". */
    VERSION,

    /** Spec 17 and Spec 21: the bitmap length, the bitmap or the choices break the rules. */
    FORMAT,
}

sealed interface ListCodeResult {
    data class Ok(val payload: ListPayload, val raw: String) : ListCodeResult
    data class Error(val error: ListCodeError, val version: Int? = null) : ListCodeResult
}

object ListCode {
    /** The version [encodePayload] writes. The website stays on this until the version 3 reader has shipped. */
    const val FORMAT_VERSION = 2

    /** Spec 21: the newest version this build reads. A higher one needs a newer version of Do. */
    const val INTERVAL_VERSION = 3

    /** Spec 21: unit bits in a version 3 choice word. 0 DAY, 1 WEEK, 2 MONTH, 3 YEAR. */
    private val INTERVAL_UNITS = listOf(RepeatUnit.DAY, RepeatUnit.WEEK, RepeatUnit.MONTH, RepeatUnit.YEAR)

    /** Section 2: bit 0 home ... bit 7 digital. */
    val AREA_BITS: List<String> = listOf("home", "renter", "car", "kids", "pets", "health", "money", "digital")

    const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** Section 2: the longest payload, CRC included, and so the longest code (96 * 8 / 5, rounded up). */
    const val MAX_PAYLOAD_BYTES = 96
    const val MAX_CODE_CHARS = (MAX_PAYLOAD_BYTES * 8 + 4) / 5

    /** Section 2: at most 60 bitmap bytes, so ordinals run 0 to 479. */
    const val MAX_BITMAP_BYTES = 60
    const val MAX_ORDINAL = MAX_BITMAP_BYTES * 8 - 1

    /** Section 2: a choice carries a 7-bit frequency index. */
    const val MAX_FREQUENCY_INDEX = 127

    /**
     * Section 3: the spacing characters ignored when reading, exactly (JavaScript's \s plus
     * U+200B), besides "-" and "_". Kotlin's own idea of whitespace differs, so it is not used.
     */
    private val IGNORED: Set<Char> = buildSet {
        for (c in 0x09..0x0D) add(c.toChar())
        add(' ')
        for (c in intArrayOf(0x00A0, 0x1680, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000, 0xFEFF)) add(c.toChar())
        for (c in 0x2000..0x200B) add(c.toChar())
        add('-')
        add('_')
    }

    /** True for the spacing characters section 3 ignores (not "-" or "_"); the website drops the same. */
    fun isSpace(c: Char): Boolean = c in IGNORED && c != '-' && c != '_'

    /** CRC-8: polynomial 0x07, init 0x00, no reflection, no final xor. */
    fun crc8(bytes: ByteArray): Int {
        var crc = 0
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xff)
            repeat(8) {
                crc = if (crc and 0x80 != 0) ((crc shl 1) xor 0x07) and 0xff else (crc shl 1) and 0xff
            }
        }
        return crc
    }

    /**
     * Section 2: the list's check byte, CRC-8 over one leading length byte (the number of
     * payload bytes before the CRC, not sent) and then those bytes.
     */
    fun listCrc(body: ByteArray): Int = crc8(byteArrayOf((body.size and 0xff).toByte()) + body)

    /** Crockford base32, most significant bit first, no padding, uppercase. */
    fun base32Encode(bytes: ByteArray): String {
        val out = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(CROCKFORD[(buffer shr bits) and 31])
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        if (bits > 0) out.append(CROCKFORD[(buffer shl (5 - bits)) and 31])
        return out.toString()
    }

    /** Clean base32 (already normalised) to bytes; null on a character outside the alphabet. Leftover bits are dropped. */
    fun base32Decode(text: String): ByteArray? {
        val out = ArrayList<Byte>()
        var buffer = 0
        var bits = 0
        for (ch in text) {
            val v = CROCKFORD.indexOf(ch)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out += ((buffer shr bits) and 0xff).toByte()
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        return out.toByteArray()
    }

    /**
     * Payload bytes for a list (section 2). [choices] is ordinal to frequency index, only for
     * items on the list whose choice is not the default (the caller leaves defaults out).
     * Throws IllegalArgumentException for an ordinal outside 0 to 479, an index over 127, a
     * choice for an item not on the list, or a list over 96 bytes.
     */
    fun encodePayload(areas: Collection<String>, ordinals: Collection<Int>, choices: Map<Int, Int> = emptyMap()): ByteArray {
        var areaByte = 0
        for (area in areas) {
            val bit = AREA_BITS.indexOf(area)
            if (bit >= 0) areaByte = areaByte or (1 shl bit)
        }
        val bitmap = ArrayList<Int>()
        for (k in ordinals) {
            require(k in 0..MAX_ORDINAL) { "bad ordinal $k" }
            val byte = k shr 3
            while (bitmap.size <= byte) bitmap += 0
            bitmap[byte] = bitmap[byte] or (1 shl (k and 7))
        }
        while (bitmap.isNotEmpty() && bitmap.last() == 0) bitmap.removeAt(bitmap.size - 1)
        val onList = ordinals.toSet()
        val tail = ArrayList<Int>()
        for ((k, index) in choices.toSortedMap()) {
            require(k in onList) { "choice for ordinal $k, which is not on the list" }
            require(index in 0..MAX_FREQUENCY_INDEX) { "bad frequency index $index" }
            val word = (k shl 7) or index
            tail += word shr 8
            tail += word and 0xff
        }
        val body = (listOf(FORMAT_VERSION, areaByte, bitmap.size) + bitmap + tail).map { it.toByte() }.toByteArray()
        require(body.size + 1 <= MAX_PAYLOAD_BYTES) { "list too long: ${body.size + 1} bytes, at most $MAX_PAYLOAD_BYTES" }
        return body + listCrc(body).toByte()
    }

    /** Reads payload bytes: length, CRC, version, then the structure (section 3, steps 4 to 7). */
    fun decodePayload(bytes: ByteArray): ListCodeResult {
        if (bytes.size < 4) return ListCodeResult.Error(ListCodeError.SHORT)
        if (bytes.size > MAX_PAYLOAD_BYTES) return ListCodeResult.Error(ListCodeError.LONG)
        val body = bytes.copyOfRange(0, bytes.size - 1)
        if (listCrc(body) != (bytes.last().toInt() and 0xff)) return ListCodeResult.Error(ListCodeError.CRC)
        val u = IntArray(body.size) { body[it].toInt() and 0xff }
        val version = u[0]
        if (version < FORMAT_VERSION) return ListCodeResult.Error(ListCodeError.OLD, version)
        if (version > INTERVAL_VERSION) return ListCodeResult.Error(ListCodeError.VERSION, version)
        val length = u[2]
        if (length > MAX_BITMAP_BYTES || 3 + length > u.size) return ListCodeResult.Error(ListCodeError.FORMAT)
        if (length > 0 && u[2 + length] == 0) return ListCodeResult.Error(ListCodeError.FORMAT)
        val ordinals = ArrayList<Int>()
        for (i in 0 until length) {
            for (bit in 0 until 8) if (u[3 + i] and (1 shl bit) != 0) ordinals += i * 8 + bit
        }
        val onList = ordinals.toSet()
        val areas = AREA_BITS.filterIndexed { bit, _ -> u[1] and (1 shl bit) != 0 }
        val tailStart = 3 + length
        return if (version == INTERVAL_VERSION) {
            decodeIntervals(version, areas, ordinals, onList, u, tailStart)
        } else {
            decodeIndexes(version, areas, ordinals, onList, u, tailStart)
        }
    }

    /** Version 2: choices are 2 bytes, a 9-bit ordinal and a 7-bit frequency index. */
    private fun decodeIndexes(
        version: Int,
        areas: List<String>,
        ordinals: List<Int>,
        onList: Set<Int>,
        u: IntArray,
        tailStart: Int,
    ): ListCodeResult {
        if ((u.size - tailStart) % 2 != 0) return ListCodeResult.Error(ListCodeError.FORMAT)
        val choices = LinkedHashMap<Int, Int>()
        var last = -1
        for (i in tailStart until u.size step 2) {
            val word = (u[i] shl 8) or u[i + 1]
            val k = word shr 7
            if (k <= last || k !in onList) return ListCodeResult.Error(ListCodeError.FORMAT)
            choices[k] = word and 0x7f
            last = k
        }
        return ListCodeResult.Ok(ListPayload(version, areas, ordinals, choices), raw = "")
    }

    /**
     * Spec 21: version 3 choices are 3 bytes, a 24-bit word `ordinal * 512 + unit * 128 + every`.
     * The top 6 bits are 0, the unit is 0 DAY, 1 WEEK, 2 MONTH or 3 YEAR, and every is 1 to 99.
     */
    private fun decodeIntervals(
        version: Int,
        areas: List<String>,
        ordinals: List<Int>,
        onList: Set<Int>,
        u: IntArray,
        tailStart: Int,
    ): ListCodeResult {
        if ((u.size - tailStart) % 3 != 0) return ListCodeResult.Error(ListCodeError.FORMAT)
        val intervals = LinkedHashMap<Int, CatalogueInterval>()
        var last = -1
        var i = tailStart
        while (i < u.size) {
            val word = (u[i] shl 16) or (u[i + 1] shl 8) or u[i + 2]
            val k = word shr 9
            val unit = (word shr 7) and 3
            val every = word and 0x7f
            if (word shr 18 != 0 || k <= last || k !in onList || every !in 1..99) {
                return ListCodeResult.Error(ListCodeError.FORMAT)
            }
            intervals[k] = CatalogueInterval(every, INTERVAL_UNITS[unit])
            last = k
            i += 3
        }
        return ListCodeResult.Ok(ListPayload(version, areas, ordinals, intervals = intervals), raw = "")
    }

    /** The code without "DO-" and dashes, as carried in links. */
    fun encode(areas: Collection<String>, ordinals: Collection<Int>, choices: Map<Int, Int> = emptyMap()): String =
        base32Encode(encodePayload(areas, ordinals, choices))

    /** "DO-" plus groups of 4 characters joined by "-". */
    fun format(raw: String): String = (listOf("DO") + raw.chunked(4)).joinToString("-")

    /**
     * Section 3: a typed code cleaned. Drop the ignored characters, upper case, drop a leading
     * "DO", map I and L to 1 and O to 0 (Crockford).
     */
    fun normalise(typed: String?): String {
        var s = typed.orEmpty().filterNot { it in IGNORED }.uppercase()
        if (s.startsWith("DO")) s = s.substring(2)
        return s.replace('I', '1').replace('L', '1').replace('O', '0')
    }

    /** Reads a typed or linked code (section 3, in order). */
    fun decode(typed: String?): ListCodeResult {
        // A code far longer than any list is refused before any work (Spec 16 QA: a huge code
        // from a link or another app must not run Do out of memory).
        if ((typed?.length ?: 0) > MAX_INPUT_CHARS) return ListCodeResult.Error(ListCodeError.LONG)
        val raw = normalise(typed)
        if (raw.isEmpty()) return ListCodeResult.Error(ListCodeError.EMPTY)
        if (raw.length > MAX_CODE_CHARS) return ListCodeResult.Error(ListCodeError.LONG)
        val bytes = base32Decode(raw) ?: return ListCodeResult.Error(ListCodeError.CHARS)
        if (base32Encode(bytes) != raw) return ListCodeResult.Error(ListCodeError.NONCANONICAL)
        return when (val result = decodePayload(bytes)) {
            is ListCodeResult.Ok -> result.copy(raw = raw)
            is ListCodeResult.Error -> result
        }
    }

    /** Typed text longer than this is refused unread: a valid code with generous spacing is far shorter. */
    private const val MAX_INPUT_CHARS = 4096
}

/** A list code matched against the catalogue (LIST-FORMAT section 5). */
data class ListImport(
    /** Items on the list, in catalogue order, added ones included. */
    val items: List<LocalItem>,
    /** Of [items], the ids already added (shown as "Already added"). */
    val alreadyAdded: Set<String>,
    /** Ordinals this catalogue does not know (from a newer website): "needs a newer version of Do". */
    val unknownOrdinals: List<Int>,
    /** Retired ordinals on the list: ignored quietly, with any choice for them. */
    val retired: List<Int>,
    /**
     * The stored interval for each of [items], by id. Version 2 is a frequency key: the code's
     * choice when it is one of the item's choices, else the default (LIST-FORMAT section 5).
     * Version 3 is the carried interval as it is: the table's key when it has that interval,
     * otherwise "N:UNIT" (for example "10:DAY"). An interval equal to the default is the
     * default key. An item with no default (an older catalogue file) is left out. A one-off
     * has none.
     */
    val frequencies: Map<String, String> = emptyMap(),
) {
    /** The items that can still be added. */
    val toAdd: List<LocalItem> get() = items.filter { it.id !in alreadyAdded }
}

/** What the import offers to save as the person's own settings (never overwriting theirs). Spec 17: no region. */
data class ListImportOffer(
    val areas: Set<String>?,
)

object ListImports {
    /** Matches [payload] against [catalogue]. Spec 17: no region, so nothing is skipped by place. */
    fun resolve(payload: ListPayload, catalogue: Catalogue, added: Set<String>): ListImport {
        val unknown = ArrayList<Int>()
        val retired = ArrayList<Int>()
        val found = LinkedHashSet<String>()
        for (ordinal in payload.ordinals.distinct()) {
            val item = catalogue.byOrdinal(ordinal)
            when {
                item == null && ordinal in catalogue.retiredOrdinals -> retired += ordinal
                item == null -> unknown += ordinal
                else -> found += item.id
            }
        }
        // Spec 17: the shared words; there are no local rules any more.
        val items = catalogue.items.filter { it.id in found }.map { CatalogueFilter.localise(it) }
        val frequencies = items.mapNotNull { local ->
            if (local.item.oneOff) return@mapNotNull null
            val ordinal = local.item.ordinal
            val stored = if (payload.version == ListCode.INTERVAL_VERSION) {
                // Spec 21: the carried interval, as it is. The default when none was carried,
                // and when the carried interval is the catalogue default.
                val carried = ordinal?.let { payload.intervals[it] }
                val interval = carried ?: local.item.interval
                if (interval == local.item.interval) local.item.every else IntervalChoice.stored(interval)
            } else {
                Frequencies.choiceFor(local.item, ordinal?.let { payload.choices[it] })
            }
            stored?.let { local.id to it }
        }.toMap()
        return ListImport(items, items.map { it.id }.filter { it in added }.toSet(), unknown, retired, frequencies)
    }

    /** The code's areas are offered only when the person has picked none. Spec 17: no region offer. */
    fun offer(payload: ListPayload, currentAreas: Set<String>): ListImportOffer {
        val areas = payload.areas.filter { it in ReminderCategory.ALL }.toSet()
            .takeIf { currentAreas.isEmpty() && it.isNotEmpty() }
        return ListImportOffer(areas = areas)
    }
}

/** What the confirm screen starts with for one imported list. */
data class ImportStart(
    val import: ListImport,
    val offer: ListImportOffer,
    /** Topic lines of the items that can still be added, by area (Spec 15). */
    val groups: List<Pair<String, List<TopicLine>>>,
    /** Pre-ticked: every item that can be added and needs no date (Spec 17, Gareth 2 Dec). */
    val preTicked: Set<String>,
)

object ImportStarts {
    /** The confirm screen for [payload]; nothing is saved here. */
    fun start(
        payload: ListPayload,
        catalogue: Catalogue,
        currentAreas: Set<String>,
        added: Set<String>,
    ): ImportStart {
        val offer = ListImports.offer(payload, currentAreas)
        val import = ListImports.resolve(payload, catalogue, added)
        val groups = Picks.topicGroups(import.toAdd, emptySet(), emptySet(), ReminderCategory.ALL)
        // Spec 17 (Gareth, 2 Dec): the person already chose these on the website, and nothing is
        // added until Add, so every item that can be added is ticked: not only topic leads or
        // preTick items. A job that needs a date is ticked once its date is picked, as on picks.
        val pre = groups.flatMap { (_, lines) -> lines.flatMap { it.items } }
            .filter { !it.item.needsDate }
            .map { it.id }
            .toSet()
        return ImportStart(import, offer, groups, pre)
    }
}

/** Where a list that arrives goes (Spec 16 section D). */
enum class ImportRoute {
    /** Open the confirm screen now. */
    NOW,

    /** First run steps 1 and 2 are on screen: wait, and show it where step 3 would start. */
    AFTER_FIRST_REMINDER,
}

object ImportRoutes {
    /** A list arriving while first run steps 1 or 2 are on screen waits for them. */
    fun onArrival(onFirstRunSteps1And2: Boolean): ImportRoute =
        if (onFirstRunSteps1And2) ImportRoute.AFTER_FIRST_REMINDER else ImportRoute.NOW

    /** True when the list replaces first run steps 3 and 4 (the person already chose on the website). */
    fun replacesSteps3And4(onboardingPending: Boolean): Boolean = onboardingPending
}

/** Spec 16: the install referrer and the do://import link (LIST-FORMAT section 4). */
object ListLinks {
    const val REFERRER_KEY = "sysd"

    /**
     * The code in a Play install referrer: `sysd=<code>` among `&`-separated pairs, the whole
     * string or the value possibly URL-encoded (Play hands the referrer back as given). Null
     * for anything else, including an empty value.
     */
    fun codeFromReferrer(referrer: String?): String? {
        var text = referrer?.trim().orEmpty()
        repeat(2) {
            param(text, REFERRER_KEY)?.let { return it.takeIf { v -> v.isNotBlank() } }
            text = decode(text)
        }
        return null
    }

    private fun param(query: String, name: String): String? {
        for (pair in query.split('&')) {
            val cut = pair.indexOf('=')
            if (cut < 0) continue
            if (decode(pair.substring(0, cut)).trim() == name) return decode(pair.substring(cut + 1)).trim()
        }
        return null
    }

    private fun decode(raw: String): String = try {
        java.net.URLDecoder.decode(raw, "UTF-8")
    } catch (error: IllegalArgumentException) {
        raw
    }
}
