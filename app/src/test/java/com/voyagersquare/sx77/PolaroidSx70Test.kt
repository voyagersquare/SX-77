package com.voyagersquare.sx77

import com.voyagersquare.sx77.film.ChemicalArtifactMode
import com.voyagersquare.sx77.film.PolaroidFilmCatalog
import com.voyagersquare.sx77.film.PolaroidShotVariation
import com.voyagersquare.sx77.film.PolaroidSx70
import com.voyagersquare.sx77.film.PolaroidTzArtistic
import com.voyagersquare.sx77.gl.PolaroidExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolaroidSx70Test {

    private val sx70 = PolaroidSx70.Profile
    private val tz = PolaroidTzArtistic.Profile

    @Test
    fun polaroidSx70IsRegisteredInCatalogAtIso160() {
        assertEquals(3, PolaroidFilmCatalog.all.size)
        assertEquals(sx70.id, PolaroidFilmCatalog.byId(PolaroidSx70.ID).id)
        assertEquals("SX-70", sx70.code)
        assertEquals("POLAROID SX-70", sx70.displayName)
        assertEquals("SX70", sx70.fileTag)
        assertEquals(160, sx70.nominalIso)
        assertTrue(sx70.isColor)
    }

    @Test
    fun polaroidSx70HasSofterLowerContrastAndRicherCrimsonRedsThanTzArtistic() {
        // Row-normalized instant dye matrix
        for (row in 0..2) {
            val sum = sx70.colorMatrix[row * 3] + sx70.colorMatrix[row * 3 + 1] + sx70.colorMatrix[row * 3 + 2]
            assertEquals("Row $row must sum to 1.0", 1.0f, sum, 0.001f)
        }

        // Softer / lower contrast & gentler highlight ceiling than TZ Artistic
        assertTrue("SX-70 contrast should be softer than TZ Artistic", sx70.contrast < tz.contrast)
        assertTrue("SX-70 shadow floor should stay softly lifted", sx70.blackFloor >= 0.09f)
        assertTrue("SX-70 white point should roll off gently", sx70.whitePoint < tz.whitePoint)

        // Tone curve separation: softer low-contrast shadow-to-highlight spread than TZ Artistic
        val sxShadow = sx70.evaluateToneCurve(0.03f)
        val tzShadow = tz.evaluateToneCurve(0.03f)
        val sxHigh = sx70.evaluateToneCurve(0.80f)
        val tzHigh = tz.evaluateToneCurve(0.80f)
        assertTrue("SX-70 deep shadow ($sxShadow) should be more open than TZ ($tzShadow)", sxShadow > tzShadow)
        assertTrue("SX-70 upper highlight ($sxHigh) should be softer than TZ ($tzHigh)", sxHigh < tzHigh)

        // Signature Polaroid SX-70 crimson/vermilion red richness & cleaner neutral highlights
        assertTrue("SX-70 red matrix response must exceed TZ Artistic", sx70.colorMatrix[0] > tz.colorMatrix[0])
        assertTrue("SX-70 red gamma must enrich red density", sx70.channelGammaR < tz.channelGammaR)
        assertTrue("SX-70 selective redPopBoost must be active", sx70.redPopBoost >= 0.50f)
        assertEquals("TZ Artistic must keep redPopBoost disabled", 0.0f, tz.redPopBoost, 0.0001f)
        assertTrue("SX-70 highlights should be cleaner ivory than TZ yellow-cream", sx70.paperTintB > tz.paperTintB)
        assertTrue("SX-70 midtones should have less yellow-green shift than TZ", sx70.midtoneTintG < tz.midtoneTintG)
    }

    @Test
    fun polaroidSx70ProducesCleanerOrganicVariationAndValidExif() {
        var cleanCount = 0
        val total = 400
        for (i in 1..total) {
            val v = PolaroidShotVariation.generate(sx70, seed = i * 977L)
            if (v.artifactMode == ChemicalArtifactMode.NONE) cleanCount++
            assertTrue(v.yellowGreenDrift in sx70.yellowGreenDriftMin..sx70.yellowGreenDriftMax)
        }
        // ~48% clean frames (noticeably cleaner than expired TZ Artistic)
        assertTrue("Expected ~40-58% clean frames, got $cleanCount/$total", cleanCount in 150..235)

        val sample = PolaroidShotVariation.generate(sx70, seed = 70L)
        val tags = PolaroidExifMetadata.buildFilmTags(
            profile = sx70,
            variation = sample,
            equivalent35mm = 45,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("SX-77", tags[PolaroidExifMetadata.KEY_MAKE])
        assertEquals("POLAROID SX-70 (ISO 160)", tags[PolaroidExifMetadata.KEY_MODEL])
        assertTrue(tags[PolaroidExifMetadata.KEY_IMAGE_DESCRIPTION]!!.contains("POLAROID SX-70"))
    }
}
