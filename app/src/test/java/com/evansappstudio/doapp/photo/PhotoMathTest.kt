package com.evansappstudio.doapp.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

// Spec 19: the downscale and rotation maths, and the file-name rules, with no Android.
class PhotoMathTest {
    @Test
    fun aLargePictureIsCutToTheLongEdgeAndKeepsItsShape() {
        assertEquals(1600 to 1200, PhotoMath.fit(4000, 3000))
        assertEquals(1200 to 1600, PhotoMath.fit(3000, 4000))
        assertEquals(1600 to 900, PhotoMath.fit(1920, 1080))
    }

    @Test
    fun aSmallPictureIsNeverScaledUp() {
        assertEquals(800 to 600, PhotoMath.fit(800, 600))
        assertEquals(1600 to 1600, PhotoMath.fit(1600, 1600))
    }

    @Test
    fun aVeryThinPictureNeverCollapsesToNothing() {
        val (w, h) = PhotoMath.fit(16_000, 4)
        assertEquals(1600, w)
        assertTrue(h >= 1)
    }

    @Test
    fun theDecoderSamplesDownInPowersOfTwoButNeverBelowTheTarget() {
        assertEquals(1, PhotoMath.sampleSize(1600, 1200))
        assertEquals(1, PhotoMath.sampleSize(3199, 2000))
        assertEquals(2, PhotoMath.sampleSize(3200, 2400))
        assertEquals(4, PhotoMath.sampleSize(6400, 4800))
        assertEquals(4, PhotoMath.sampleSize(12_000, 9000))
        assertEquals(8, PhotoMath.sampleSize(24_000, 18_000))
    }

    @Test
    fun everyExifOrientationMapsToTheRightTurn() {
        assertEquals(PhotoMath.Turn(0, false), PhotoMath.turnFor(PhotoMath.ORIENTATION_NORMAL))
        assertEquals(PhotoMath.Turn(0, true), PhotoMath.turnFor(PhotoMath.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(PhotoMath.Turn(180, false), PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_180))
        assertEquals(PhotoMath.Turn(180, true), PhotoMath.turnFor(PhotoMath.ORIENTATION_FLIP_VERTICAL))
        assertEquals(PhotoMath.Turn(90, true), PhotoMath.turnFor(PhotoMath.ORIENTATION_TRANSPOSE))
        assertEquals(PhotoMath.Turn(90, false), PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_90))
        assertEquals(PhotoMath.Turn(270, true), PhotoMath.turnFor(PhotoMath.ORIENTATION_TRANSVERSE))
        assertEquals(PhotoMath.Turn(270, false), PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_270))
    }

    @Test
    fun anUnknownOrientationDoesNothing() {
        assertTrue(PhotoMath.turnFor(0).isIdentity)
        assertTrue(PhotoMath.turnFor(99).isIdentity)
        assertTrue(PhotoMath.turnFor(-1).isIdentity)
    }

    @Test
    fun aQuarterTurnSwapsWidthAndHeight() {
        assertEquals(300 to 400, PhotoMath.turnedSize(400, 300, PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_90)))
        assertEquals(300 to 400, PhotoMath.turnedSize(400, 300, PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_270)))
        assertEquals(300 to 400, PhotoMath.turnedSize(400, 300, PhotoMath.turnFor(PhotoMath.ORIENTATION_TRANSPOSE)))
        assertEquals(400 to 300, PhotoMath.turnedSize(400, 300, PhotoMath.turnFor(PhotoMath.ORIENTATION_ROTATE_180)))
        assertEquals(400 to 300, PhotoMath.turnedSize(400, 300, PhotoMath.turnFor(PhotoMath.ORIENTATION_NORMAL)))
    }

    @Test
    fun hugeOrEmptyPicturesAreRefused() {
        assertTrue(PhotoMath.acceptable(4000, 3000))
        assertFalse(PhotoMath.acceptable(0, 100))
        assertFalse(PhotoMath.acceptable(100, -1))
        assertFalse(PhotoMath.acceptable(PhotoMath.MAX_SOURCE_EDGE + 1, 100))
    }

    @Test
    fun theStoredSizeAndQualityAreTheAgreedOnes() {
        assertEquals(1600, PhotoMath.MAX_EDGE)
        assertEquals(85, PhotoMath.JPEG_QUALITY)
    }

    @Test
    fun photoNamesAreRandomHexAndNeverAPath() {
        val name = PhotoNames.create(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"))
        assertEquals("123e4567e89b12d3a456426614174000.jpg", name)
        assertTrue(PhotoNames.isValid(name))
        assertTrue(PhotoNames.isValid(PhotoNames.create()))
        assertFalse(PhotoNames.isValid(null))
        assertFalse(PhotoNames.isValid(""))
        assertFalse(PhotoNames.isValid("../do.db"))
        assertFalse(PhotoNames.isValid("/data/data/com.evansappstudio.doapp/databases/do.db"))
        assertFalse(PhotoNames.isValid("photo.jpg"))
        assertFalse(PhotoNames.isValid(name.uppercase()))
        assertFalse(PhotoNames.isValid("$name.tmp"))
    }
}
