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
        assertTrue("Expected cooler petrol-teal shots", samples.any { it.yellowGreenDrift < -0.25f })
        assertTrue("Expected stronger yellow-green shots", samples.any { it.yellowGreenDrift > 0.35f })

        // Higher-frequency artifact distribution (~16% clean, ~26% subtle, ~58% classic TZ Artistic)
        val cleanCount = samples.count { it.artifactMode == ChemicalArtifactMode.NONE }
        val subtleCount = samples.count { it.artifactMode == ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE }
        val artisticCount = samples.count {
            it.artifactMode == ChemicalArtifactMode.FEATHERED_SPREAD ||
                it.artifactMode == ChemicalArtifactMode.UNSPREAD_CORNER ||
                it.artifactMode == ChemicalArtifactMode.BOTTOM_OPACIFICATION ||
                it.artifactMode == ChemicalArtifactMode.EMULSION_PATCH_BLISTER ||
                it.artifactMode == ChemicalArtifactMode.EMERALD_POOL_SEAL
        }
        assertTrue("Expected at least 10% completely clean shots, got $cleanCount/240", cleanCount >= 24)
        assertTrue("Expected subtle artifact shots, got $subtleCount/240", subtleCount >= 35)
        assertTrue("Expected frequent classic artistic artifact shots, got $artisticCount/240", artisticCount >= 100)
        assertTrue("Expected 3-pod vertical spread bands on some shots", samples.any { it.podBandStrength > 0.25f })
        assertTrue("Expected ragged mylar edge seal on some shots", samples.any { it.edgeSealStrength > 0.25f })
        assertTrue("Expected emulsion patch blisters", samples.any { it.artifactMode == ChemicalArtifactMode.EMULSION_PATCH_BLISTER })
        assertTrue("Expected emerald corner pooling", samples.any { it.artifactMode == ChemicalArtifactMode.EMERALD_POOL_SEAL })

        // Frame plastic tone spans all 4 non-pure-white families
        val families = samples.map { it.frameTone.family }.toSet()
        assertTrue(FrameToneFamily.LIGHT_GREY in families)
        assertTrue(FrameToneFamily.DARKER_GREY in families)
        assertTrue(FrameToneFamily.WARM_BROWN_GREY in families)
        assertTrue(FrameToneFamily.AGED_TAUPE_GREY in families)

        // Frame is NEVER sterile pure white (#FFFFFF)
        for (s in samples) {
            val f = s.frameTone
            assertTrue("Frame R must stay off-white/greyish (<0.95), got ${f.baseR}", f.baseR < 0.95f)
            assertTrue("Frame G must stay off-white/greyish (<0.95), got ${f.baseG}", f.baseG < 0.95f)
            assertTrue("Frame B must stay off-white/greyish (<0.95), got ${f.baseB}", f.baseB < 0.95f)
        }

        // Warm brownish-grey families clearly have R > B
        val warmFrames = samples.filter {
            it.frameTone.family == FrameToneFamily.WARM_BROWN_GREY ||
                it.frameTone.family == FrameToneFamily.AGED_TAUPE_GREY
        }
        assertTrue(warmFrames.all { it.frameTone.baseR > it.frameTone.baseB + 0.03f })
    }

    @Test
    fun tzArtisticTriggersLocalizedRedOrangeWashEvery7To10ShotsWith30To70PercentCoverage() {
        val tz = com.voyagersquare.sx77.film.PolaroidTzArtistic.Profile
        val sx70 = com.voyagersquare.sx77.film.PolaroidSx70.Profile

        val tzSamples = (1L..1000L).map { PolaroidShotVariation.generate(tz, seed = it * 131L) }
        val activeWash = tzSamples.filter { it.redOrangeWashStrength > 0.01f }

        // 12.5% probability (~1 in 8 shots, right between every 7th and 10th photo)
        assertTrue(
            "Expected ~10-16% TZ Artistic shots with localized red/orange wash, got ${activeWash.size}/1000",
            activeWash.size in 95..160
        )
        // Coverage spans ~30%, ~50%, and ~70% tiers — never 100% uniform full-frame
        assertTrue("Expected ~30% coverage patches", activeWash.any { it.redOrangeWashCoverage in 0.25f..0.36f })
        assertTrue("Expected ~50% coverage patches", activeWash.any { it.redOrangeWashCoverage in 0.44f..0.56f })
        assertTrue("Expected ~70% coverage patches", activeWash.any { it.redOrangeWashCoverage in 0.64f..0.75f })
        assertTrue("Wash must remain localized (<0.80)", activeWash.all { it.redOrangeWashCoverage < 0.80f })
        assertTrue("Hue mix spans rose-red to burnt reddish-orange", activeWash.any { it.redOrangeWashHueMix < 0.25f } && activeWash.any { it.redOrangeWashHueMix > 0.75f })

        // Polaroid SX-70 must NEVER trigger the TZ Artistic red/orange wash
        val sxSamples = (1L..200L).map { PolaroidShotVariation.generate(sx70, seed = it * 131L) }
        assertTrue("Polaroid SX-70 must not trigger TZ Artistic red/orange wash", sxSamples.all { it.redOrangeWashStrength == 0.0f })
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
