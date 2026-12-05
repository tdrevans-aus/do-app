package com.evansappstudio.doapp.photo

// Spec 19 pure photo maths. No Android imports, so it is unit tested on the JVM.

/** The size a stored photo is cut to, and how a decoded one is turned upright. */
object PhotoMath {
    /** The long edge of a stored photo, in pixels. Smaller pictures are never scaled up. */
    const val MAX_EDGE = 1600

    /** JPEG quality of a stored photo. */
    const val JPEG_QUALITY = 85

    /** The longest edge a photo picked by the person may have before Do refuses to decode it (decompression bombs). */
    const val MAX_SOURCE_EDGE = 20_000

    /** The most bytes read from one picked photo. */
    const val MAX_SOURCE_BYTES = 64L * 1024L * 1024L

    /** EXIF orientation values, as in `ExifInterface.ORIENTATION_*`. */
    const val ORIENTATION_NORMAL = 1
    const val ORIENTATION_FLIP_HORIZONTAL = 2
    const val ORIENTATION_ROTATE_180 = 3
    const val ORIENTATION_FLIP_VERTICAL = 4
    const val ORIENTATION_TRANSPOSE = 5
    const val ORIENTATION_ROTATE_90 = 6
    const val ORIENTATION_TRANSVERSE = 7
    const val ORIENTATION_ROTATE_270 = 8

    /** A turn clockwise, in degrees (0, 90, 180 or 270), then a mirror left to right when [flip]. */
    data class Turn(val degrees: Int, val flip: Boolean) {
        val isIdentity: Boolean get() = degrees == 0 && !flip
    }

    /** What to do to the stored pixels so the photo shows upright. An unknown value is "do nothing". */
    fun turnFor(orientation: Int): Turn = when (orientation) {
        ORIENTATION_FLIP_HORIZONTAL -> Turn(0, true)
        ORIENTATION_ROTATE_180 -> Turn(180, false)
        ORIENTATION_FLIP_VERTICAL -> Turn(180, true)
        ORIENTATION_TRANSPOSE -> Turn(90, true)
        ORIENTATION_ROTATE_90 -> Turn(90, false)
        ORIENTATION_TRANSVERSE -> Turn(270, true)
        ORIENTATION_ROTATE_270 -> Turn(270, false)
        else -> Turn(0, false)
    }

    /** Width and height after [turn]: a quarter turn swaps them. */
    fun turnedSize(width: Int, height: Int, turn: Turn): Pair<Int, Int> =
        if (turn.degrees == 90 || turn.degrees == 270) height to width else width to height

    /** The size to store: the long edge cut to [maxEdge], the shape kept, never below 1 pixel. */
    fun fit(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        require(width > 0 && height > 0) { "empty picture" }
        val long = maxOf(width, height)
        if (long <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / long
        return maxOf(1, Math.round(width * scale).toInt()) to maxOf(1, Math.round(height * scale).toInt())
    }

    /**
     * The biggest power-of-two `inSampleSize` that still leaves the long edge at or above [maxEdge],
     * so a 48 megapixel photo is never fully decoded. 1 when the picture is already small.
     */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        var sample = 1
        var long = maxOf(width, height)
        while (long / 2 >= maxEdge) {
            long /= 2
            sample *= 2
        }
        return sample
    }

    /** True when [width] by [height] is something Do will decode. */
    fun acceptable(width: Int, height: Int): Boolean =
        width > 0 && height > 0 && width <= MAX_SOURCE_EDGE && height <= MAX_SOURCE_EDGE
}

/** Where a photo lives and what it is called. Pure, so the rules are tested without a phone. */
object PhotoNames {
    private val PATTERN = Regex("^[0-9a-f]{32}\\.jpg$")

    /** A new file name: 32 hex digits and ".jpg". Never derived from the picture or the title. */
    fun create(random: java.util.UUID = java.util.UUID.randomUUID()): String =
        random.toString().replace("-", "") + ".jpg"

    /** True only for names [create] makes, so a name read from a backup or the database can never be a path. */
    fun isValid(name: String?): Boolean = name != null && PATTERN.matches(name)

}
