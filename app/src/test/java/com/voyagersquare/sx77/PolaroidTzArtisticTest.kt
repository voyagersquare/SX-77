package com.voyagersquare.sx77

import com.voyagersquare.sx77.film.PolaroidFilmCatalog
import com.voyagersquare.sx77.film.PolaroidShotVariation
import com.voyagersquare.sx77.film.PolaroidTzArtistic
import com.voyagersquare.sx77.gl.PolaroidExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolaroidTzArtisticTest {

    private val tz = PolaroidTzArtistic.Profile

    @Test
    fun polaroidTzArtisticIsRegisteredInCatalogAtIso100() {
        assertEquals(3, PolaroidFilmCatalog.all.size)
        assertEquals(tz.id, PolaroidFilmCatalog.byId(PolaroidTzArtistic.ID).id)
        assertEquals("TZ ARTISTIC", tz.code)
        assertEquals("POLAROID TZ ARTISTIC", tz.displayName)
        assertEquals("TZARTISTIC", tz.fileTag)
        assertEquals(100, tz.nominalIso)
        assertTrue(tz.isColor)
    }

    @Test
    fun polaroidTzArtisticHasLiftedPetrolTealShadowsYellowGreenMidtonesAndCreamHighlights() {
        // Row-normalized instant dye matrix
        for (row in 0..2) {
            val sum = tz.colorMatrix[row * 3] + tz.colorMatrix[row * 3 + 1] + tz.colorMatrix[row * 3 + 2]
            assertEquals("Row $row must sum to 1.0", 1.0f, sum, 0.001f)
        }

        // Lifted velvety shadow floor (never jet black) + petrol-teal shadow cast (B >= G > R)
        assertTrue(tz.blackFloor >= 0.07f)
        assertTrue(tz.shadowTintB > tz.shadowTintG)
        assertTrue(tz.shadowTintG > tz.shadowTintR)

        // Yellow-green instant midtone veil (G > R > B) & warm vanilla-cream highlights (R > B)
        assertTrue(tz.midtoneTintG > tz.midtoneTintR)
        assertTrue(tz.midtoneTintR > tz.midtoneTintB)
        assertTrue(tz.paperTintR > tz.paperTintB)
        assertTrue(tz.paperTintG > tz.paperTintB)

        // Velvety Polaroid dye-diffusion softness instead of harsh 35mm silver grit
        assertTrue(tz.diffusionSoftness >= 0.25f)
        assertTrue(tz.mottleStrength < 0.04f)
        assertTrue(tz.bloomStrength >= 0.20f)

        val mid = tz.evaluateToneCurve(0.18f)
        val hi = tz.evaluateToneCurve(0.90f)
        assertTrue("Expected natural instant midtone (0.45..0.58), got $mid", mid in 0.45f..0.58f)
        assertTrue("Expected soft rolled highlight (<= 0.92), got $hi", hi <= 0.92f)
    }

    @Test
    fun polaroidExifMetadataWritesPureAsciiFilmAndFrameDetails() {
        val variation = PolaroidShotVariation.generate(tz, seed = 42L)
        val tags = PolaroidExifMetadata.buildFilmTags(
            profile = tz,
            variation = variation,
            equivalent35mm = 45,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("SX-77", tags[PolaroidExifMetadata.KEY_MAKE])
        assertEquals("POLAROID TZ ARTISTIC (ISO 100)", tags[PolaroidExifMetadata.KEY_MODEL])
        assertTrue(tags[PolaroidExifMetadata.KEY_IMAGE_DESCRIPTION]!!.contains("88x107mm"))
        assertTrue(tags[PolaroidExifMetadata.KEY_USER_COMMENT]!!.contains(variation.frameTone.family.name))
    }
}
