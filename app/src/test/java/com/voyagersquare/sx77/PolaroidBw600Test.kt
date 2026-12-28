package com.voyagersquare.sx77

import com.voyagersquare.sx77.film.PolaroidBw600
import com.voyagersquare.sx77.film.PolaroidFilmCatalog
import com.voyagersquare.sx77.film.PolaroidShotVariation
import com.voyagersquare.sx77.film.PolaroidSx70
import com.voyagersquare.sx77.film.PolaroidTzArtistic
import com.voyagersquare.sx77.gl.PolaroidExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolaroidBw600Test {

    private val bw = PolaroidBw600.Profile
    private val tz = PolaroidTzArtistic.Profile
    private val sx70 = PolaroidSx70.Profile

    @Test
    fun polaroidBw600IsRegisteredInCatalogAsIso640Monochrome() {
        assertEquals(3, PolaroidFilmCatalog.all.size)
        assertEquals(bw.id, PolaroidFilmCatalog.byId(PolaroidBw600.ID).id)
        assertEquals("B&W 600", bw.code)
        assertEquals("POLAROID ORIGINALS B&W 600", bw.displayName)
        assertEquals("BW600", bw.fileTag)
        assertEquals(640, bw.nominalIso)
        assertFalse("Polaroid B&W 600 must be monochrome (isColor = false)", bw.isColor)
    }

    @Test
    fun polaroidBw600HasHighContrastDeepBlacksCleanWhitesAndMonochromeTexture() {
        // Panchromatic spectral weights must sum to 1.00 with flattering skin red & sculpted blue sky
        val spectralSum = bw.spectralRed + bw.spectralGreen + bw.spectralBlue
        assertEquals("Spectral weights must sum to 1.0", 1.0f, spectralSum, 0.001f)
        assertTrue(bw.spectralRed > bw.spectralBlue)

        // Higher contrast, deeper black floor, and cleaner white point than both color SX-70 films
        assertTrue("B&W 600 contrast must exceed TZ Artistic", bw.contrast > tz.contrast)
        assertTrue("B&W 600 contrast must exceed Polaroid SX-70", bw.contrast > sx70.contrast)
        assertTrue("B&W 600 shadows must be deeper than TZ Artistic", bw.blackFloor < tz.blackFloor)
        assertTrue("B&W 600 whites must be cleaner/brighter than TZ Artistic", bw.whitePoint > tz.whitePoint)

        // Verify characteristic high-contrast S-curve tone separation
        val bwShadow = bw.evaluateToneCurve(0.03f)
        val sxShadow = sx70.evaluateToneCurve(0.03f)
        val bwMid = bw.evaluateToneCurve(0.18f)
        val bwWhite = bw.evaluateToneCurve(0.90f)
        val sxWhite = sx70.evaluateToneCurve(0.90f)
        assertTrue("B&W 600 deep shadow ($bwShadow) must be deeper than SX-70 ($sxShadow)", bwShadow < sxShadow)
        assertTrue("B&W 600 midtone ($bwMid) must retain smooth grey separation (0.43..0.53)", bwMid in 0.43f..0.53f)
        assertTrue("B&W 600 bright highlight ($bwWhite) must be cleaner than SX-70 ($sxWhite)", bwWhite > sxWhite)

        // Strictly monochrome analog texture & soft vintage corner vignetting
        assertEquals("Monochrome grain must have zero color chroma", 0.0f, bw.colorMottleChroma, 0.0001f)
        assertTrue("ISO 640 B&W texture must be richer than ISO 160 color", bw.mottleStrength > sx70.mottleStrength)
        assertTrue("Classic Polaroid B&W corner vignetting must be present", bw.vignetteStrength >= 0.30f)
    }

    @Test
    fun polaroidBw600ProducesMonochromeVariationWithoutColorWashAndValidExif() {
        val samples = (1L..250L).map { PolaroidShotVariation.generate(bw, seed = it * 613L) }
        assertTrue("B&W 600 must never trigger TZ Artistic red/orange wash", samples.all { it.redOrangeWashStrength == 0.0f })
        assertTrue("Paper tone drift spans crisp silver to warm sepia-silver",
            samples.any { it.yellowGreenDrift < -0.20f } && samples.any { it.yellowGreenDrift > 0.25f }
        )

        val tags = PolaroidExifMetadata.buildFilmTags(
            profile = bw,
            variation = samples.first(),
            equivalent35mm = 45,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("SX-77", tags[PolaroidExifMetadata.KEY_MAKE])
        assertEquals("POLAROID ORIGINALS B&W 600 (ISO 640)", tags[PolaroidExifMetadata.KEY_MODEL])
        assertTrue(tags[PolaroidExifMetadata.KEY_IMAGE_DESCRIPTION]!!.contains("POLAROID ORIGINALS B&W 600"))
    }
}
