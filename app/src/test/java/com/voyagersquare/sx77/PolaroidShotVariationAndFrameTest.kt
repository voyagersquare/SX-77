package com.voyagersquare.sx77

import com.voyagersquare.sx77.camera.RearLensInfo
import com.voyagersquare.sx77.camera.ZoomResolver
import com.voyagersquare.sx77.film.ChemicalArtifactMode
import com.voyagersquare.sx77.film.FrameToneFamily
import com.voyagersquare.sx77.film.PolaroidShotVariation
import com.voyagersquare.sx77.film.PolaroidTzArtistic
import com.voyagersquare.sx77.gl.PolaroidFrameSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PolaroidShotVariationAndFrameTest {

    @Test
    fun perShotVariationProducesOrganicChemistryArtifactsAndVariedNonWhiteFrames() {
        val tz = PolaroidTzArtistic.Profile
        val samples = (1L..240L).map { PolaroidShotVariation.generate(tz, seed = it) }

        // Deterministic for identical seed
        assertEquals(
            PolaroidShotVariation.generate(tz, seed = 777L),
            PolaroidShotVariation.generate(tz, seed = 777L)
        )

        // Yellow-green drift spans both cooler petrol-teal and noticeably greener-yellow shots
        assertTrue("Expected cooler petrol-teal shots", samples.any { it.yellowGreenDrift < -0.15f })
        assertTrue("Expected stronger yellow-green shots", samples.any { it.yellowGreenDrift > 0.22f })

        // Artifact distribution includes clean shots (NONE), subtle shots, and classic TZ Artistic shots
        val cleanCount = samples.count { it.artifactMode == ChemicalArtifactMode.NONE }
        val subtleCount = samples.count { it.artifactMode == ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE }
        val artisticCount = samples.count {
            it.artifactMode == ChemicalArtifactMode.FEATHERED_SPREAD ||
                it.artifactMode == ChemicalArtifactMode.UNSPREAD_CORNER ||
                it.artifactMode == ChemicalArtifactMode.BOTTOM_OPACIFICATION
        }
        assertTrue("Expected at least 15% completely clean shots, got $cleanCount/240", cleanCount >= 36)
        assertTrue("Expected subtle artifact shots, got $subtleCount/240", subtleCount >= 40)
        assertTrue("Expected classic artistic artifact shots, got $artisticCount/240", artisticCount >= 30)

        // Frame cardstock tone spans all 3 families (light grey, darker grey, warm brownish-grey)
        val families = samples.map { it.frameTone.family }.toSet()
        assertTrue(FrameToneFamily.LIGHT_GREY in families)
        assertTrue(FrameToneFamily.DARKER_GREY in families)
        assertTrue(FrameToneFamily.WARM_BROWN_GREY in families)

        // Frame is NEVER sterile pure white (#FFFFFF)
        for (s in samples) {
            val f = s.frameTone
            assertTrue("Frame R must stay off-white/greyish (<0.95), got ${f.baseR}", f.baseR < 0.95f)
            assertTrue("Frame G must stay off-white/greyish (<0.95), got ${f.baseG}", f.baseG < 0.95f)
            assertTrue("Frame B must stay off-white/greyish (<0.95), got ${f.baseB}", f.baseB < 0.95f)
        }

        // Warm brownish-grey family clearly has R > B
        val warmFrames = samples.filter { it.frameTone.family == FrameToneFamily.WARM_BROWN_GREY }
        assertTrue(warmFrames.all { it.frameTone.baseR > it.frameTone.baseB + 0.03f })
    }

    @Test
    fun polaroidFrameSpecMatchesAuthentic88x107MmGeometryWithSquareInnerWindow() {
        val layout = PolaroidFrameSpec.computeLayout(imageSizePx = 2000)
        val aspect = layout.totalWidth.toFloat() / layout.totalHeight.toFloat()
        val expectedAspect = 88.0f / 107.0f
        assertTrue("Expected 88:107 Polaroid ratio ($expectedAspect), got $aspect", abs(aspect - expectedAspect) < 0.005f)
        assertEquals(2000, layout.imageSize)
        val bottomChin = layout.totalHeight - (layout.imageTop + layout.imageSize)
        assertTrue("Bottom chin ($bottomChin) must be >4x top margin (${layout.imageTop})", bottomChin > layout.imageTop * 4)
    }

    @Test
    fun xiaomi17TProStartsAtClassicSx70Equivalent45mm() {
        val xiaomiLenses = listOf(
            RearLensInfo("2", 1.95f, 15, 0.65f, 1.0f, 4.0f, supportsRaw = false, isLogicalMultiCamera = false),
            RearLensInfo("0", 6.20f, 23, 1.0f, 0.65f, 10.0f, supportsRaw = true, isLogicalMultiCamera = true),
            RearLensInfo("3", 23.0f, 115, 5.0f, 1.0f, 4.0f, supportsRaw = false, isLogicalMultiCamera = false)
        )
        val startupZoom = ZoomResolver.defaultStartupGlobalZoom(xiaomiLenses)
        val resolved = ZoomResolver.resolveZoom(startupZoom, xiaomiLenses)
        assertEquals(45, resolved.equivalent35mm)
    }
}
