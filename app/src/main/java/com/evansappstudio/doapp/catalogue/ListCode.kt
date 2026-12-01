package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.ReminderCategory

// Spec 16: the "My list" code shared with the website. Implements docs/web/LIST-FORMAT.md
// version 1 exactly (the website's web/src/lib/listcode.js is the other side). Pure: no
// Android imports, on CorePurityTest's list.

/** A list read from a code: format version, region, areas and item numbers. */
data class ListPayload(
    val version: Int,
    /** Index into [ListCode.REGION_INDEX]; 0 is none or unknown. */
    val regionIndex: Int,
    /** "AU", "AU-WA", "GB" ..., or null for none or an index this build does not know. */
    val region: String?,
    /** Area ids in [ListCode.AREA_BITS] order. */
    val areas: List<String>,
    /** Item ordinals on the list, smallest first. */
    val ordinals: List<Int>,
)

/** Why a code would not read. */
enum class ListCodeError {
    /** Nothing typed. */
    EMPTY,

    /** A character outside Crockford base32. */
    CHARS,

    /** Too few bytes for a payload. */
    SHORT,

    /** The check byte does not match: a mistyped code. */
    CRC,

    /** A valid code from a newer format: "needs a newer version of Do". */
    VERSION,
}

sealed interface ListCodeResult {
    data class Ok(val payload: ListPayload, val raw: String) : ListCodeResult
    data class Error(val error: ListCodeError, val version: Int? = null) : ListCodeResult
}

object ListCode {
    const val FORMAT_VERSION = 1

    /** Section 2. Append-only: index 0 is "none or unknown". */
    val REGION_INDEX: List<String?> = listOf(
        null, "AU", "AU-WA", "AU-NSW", "AU-VIC", "AU-QLD", "AU-SA", "AU-TAS", "AU-ACT", "AU-NT",
        "GB", "US", "NZ", "CA", "IE",
    )

    /** Section 2: bit 0 home ... bit 7 digital. */
    val AREA_BITS: List<String> = listOf("home", "renter", "car", "kids", "pets", "health", "money", "digital")

    const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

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

    /** The region's index, or 0 for none or a region the table does not know. */
    fun regionIndex(code: String?): Int = REGION_INDEX.indexOf(code).takeIf { it >= 0 } ?: 0

    /** Payload bytes for a list (section 2). Trailing zero bitmap bytes are dropped. */
    fun encodePayload(region: String?, areas: Collection<String>, ordinals: Collection<Int>): ByteArray {
        var areaByte = 0
        for (area in areas) {
            val bit = AREA_BITS.indexOf(area)
            if (bit >= 0) areaByte = areaByte or (1 shl bit)
        }
        val bitmap = ArrayList<Int>()
        for (k in ordinals) {
            require(k >= 0) { "bad ordinal $k" }
            val byte = k shr 3
            while (bitmap.size <= byte) bitmap += 0
            bitmap[byte] = bitmap[byte] or (1 shl (k and 7))
        }
        while (bitmap.isNotEmpty() && bitmap.last() == 0) bitmap.removeAt(bitmap.size - 1)
        val body = (listOf(FORMAT_VERSION, regionIndex(region), areaByte) + bitmap).map { it.toByte() }.toByteArray()
        return body + crc8(body).toByte()
    }

    /** Reads payload bytes. */
    fun decodePayload(bytes: ByteArray): ListCodeResult {
        if (bytes.size < 4) return ListCodeResult.Error(ListCodeError.SHORT)
        val body = bytes.copyOfRange(0, bytes.size - 1)
        if (crc8(body) != (bytes.last().toInt() and 0xff)) return ListCodeResult.Error(ListCodeError.CRC)
        val version = body[0].toInt() and 0xff
        if (version != FORMAT_VERSION) return ListCodeResult.Error(ListCodeError.VERSION, version)
        val index = body[1].toInt() and 0xff
        val areaByte = body[2].toInt() and 0xff
        val areas = AREA_BITS.filterIndexed { bit, _ -> areaByte and (1 shl bit) != 0 }
        val ordinals = ArrayList<Int>()
        for (i in 3 until body.size) {
            val b = body[i].toInt() and 0xff
            for (bit in 0 until 8) if (b and (1 shl bit) != 0) ordinals += (i - 3) * 8 + bit
        }
        return ListCodeResult.Ok(ListPayload(version, index, REGION_INDEX.getOrNull(index), areas, ordinals), raw = "")
    }

    /** The code without "DO-" and dashes, as carried in links. */
    fun encode(region: String?, areas: Collection<String>, ordinals: Collection<Int>): String =
        base32Encode(encodePayload(region, areas, ordinals))

    /** "DO-" plus groups of 4 characters joined by "-". */
    fun format(raw: String): String = (listOf("DO") + raw.chunked(4)).joinToString("-")

    /**
     * A typed code cleaned: ignore case, spaces, dashes and underscores, drop a leading "DO",
     * map I and L to 1 and O to 0 (Crockford).
     */
    fun normalise(typed: String?): String {
        var s = typed.orEmpty().uppercase().replace(Regex("[\\s\\-_]+"), "")
        if (s.startsWith("DO")) s = s.substring(2)
        return s.replace('I', '1').replace('L', '1').replace('O', '0')
    }

    /** Reads a typed or linked code. */
    fun decode(typed: String?): ListCodeResult {
        val raw = normalise(typed)
        if (raw.isEmpty()) return ListCodeResult.Error(ListCodeError.EMPTY)
        val bytes = base32Decode(raw) ?: return ListCodeResult.Error(ListCodeError.CHARS)
        return when (val result = decodePayload(bytes)) {
            is ListCodeResult.Ok -> result.copy(raw = raw)
            is ListCodeResult.Error -> result
        }
    }
}

/** A list code matched against the catalogue (LIST-FORMAT section 5). */
data class ListImport(
    /** Items on the list that apply in the region, in catalogue order, added ones included. */
    val items: List<LocalItem>,
    /** Of [items], the ids already added (shown as "Already added"). */
    val alreadyAdded: Set<String>,
    /** Ordinals this catalogue does not know (from a newer website): "needs a newer version of Do". */
    val unknownOrdinals: List<Int>,
    /** Items on the list that do not apply in the region: skipped quietly. */
    val unavailable: List<String>,
    /** Retired ordinals on the list: ignored quietly. */
    val retired: List<Int>,
) {
    /** The items that can still be added. */
    val toAdd: List<LocalItem> get() = items.filter { it.id !in alreadyAdded }
}

/** What the import offers to save as the person's own settings (never overwriting theirs). */
data class ListImportOffer(val region: Region?, val areas: Set<String>?)

object ListImports {
    /** Matches [payload] against [catalogue] for [region]. */
    fun resolve(payload: ListPayload, catalogue: Catalogue, region: Region, added: Set<String>): ListImport {
        val unknown = ArrayList<Int>()
        val retired = ArrayList<Int>()
        val unavailable = ArrayList<String>()
        val found = LinkedHashSet<String>()
        for (ordinal in payload.ordinals.distinct()) {
            val item = catalogue.byOrdinal(ordinal)
            when {
                item == null && ordinal in catalogue.retiredOrdinals -> retired += ordinal
                item == null -> unknown += ordinal
                !CatalogueFilter.visible(item, region) -> unavailable += item.id
                else -> found += item.id
            }
        }
        val items = catalogue.items.filter { it.id in found }.map { CatalogueFilter.localise(it, region) }
        return ListImport(items, items.map { it.id }.filter { it in added }.toSet(), unknown, unavailable, retired)
    }

    /**
     * The code's region is offered only when the person has none set: no region chosen by
     * hand, and the time zone gives no state (outside Australia, or Sydney before its tap).
     * Only regions this build can use (Australia and its states) are offered. The code's
     * areas are offered only when the person has picked none.
     */
    fun offer(payload: ListPayload, current: RegionSetting, currentAreas: Set<String>): ListImportOffer {
        val regionSet = current.source == RegionSource.USER || (current.region.state != null && !current.needsChoice)
        val codeRegion = RegionResolver.parse(payload.region)?.takeIf { payload.region != null }
        val region = codeRegion?.takeIf { !regionSet && it != current.region }
        val areas = payload.areas.filter { it in ReminderCategory.ALL }.toSet()
            .takeIf { currentAreas.isEmpty() && it.isNotEmpty() }
        return ListImportOffer(region, areas)
    }
}

/** What the confirm screen starts with for one imported list. */
data class ImportStart(
    val import: ListImport,
    val offer: ListImportOffer,
    /** The region the list is shown for: the offered one while it is accepted, else the person's. */
    val region: Region,
    /** Topic lines of the items that can still be added, by area (Spec 15). */
    val groups: List<Pair<String, List<TopicLine>>>,
    /** Pre-ticked: within the free slots, at most one per topic (its lead), as Spec 15 picks. */
    val preTicked: Set<String>,
    val activeCount: Int = 0,
    val unlocked: Boolean = false,
)

object ImportStarts {
    /**
     * The confirm screen for [payload]. [useRegionOffer] is the person's switch for the
     * offered region (on by default); nothing is saved here.
     */
    fun start(
        payload: ListPayload,
        catalogue: Catalogue,
        current: RegionSetting,
        currentAreas: Set<String>,
        added: Set<String>,
        activeCount: Int,
        unlocked: Boolean,
        cap: Int?,
        useRegionOffer: Boolean = true,
    ): ImportStart {
        val offer = ListImports.offer(payload, current, currentAreas)
        val region = offer.region?.takeIf { useRegionOffer } ?: current.region
        val import = ListImports.resolve(payload, catalogue, region, added)
        val groups = Picks.topicGroups(import.toAdd, emptySet(), emptySet(), ReminderCategory.ALL)
        val pre = Picks.preTicked(groups.flatMap { (_, lines) -> lines.flatMap { it.items } }, activeCount, unlocked, cap)
        return ImportStart(import, offer, region, groups, pre, activeCount, unlocked)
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
