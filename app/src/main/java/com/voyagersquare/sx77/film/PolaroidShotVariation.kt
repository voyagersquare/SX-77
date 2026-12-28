package com.voyagersquare.sx77.film

import kotlin.random.Random

/**
 * Vintage Polaroid plastic-laminate frame tone families selected randomly per print (never sterile #FFFFFF).
 */
enum class FrameToneFamily {
    /** Soft light silver-grey / off-white Polaroid plastic (e.g. #E2E4E5 .. #ECEEED). */
    LIGHT_GREY,
    /** Clearly darker matte slate/dove grey Polaroid plastic (e.g. #B9BCBC .. #CFD2D1). */
    DARKER_GREY,
    /** Warm aged brownish-grey-white / vintage cream-taupe plastic (e.g. #E2D7C7 .. #ECE2D3). */
    WARM_BROWN_GREY,
    /** Deeper weathered brownish-grey / antique warm-taupe plastic (e.g. #C8BEB0 .. #D8CEC0). */
    AGED_TAUPE_GREY
}

/**
 * Satin Polaroid plastic frame color & subtle surface sheen parameters (never blurred by the lens).
 */
data class PolaroidFrameTone(
    val family: FrameToneFamily,
    val baseR: Float,
    val baseG: Float,
    val baseB: Float,
    val textureStrength: Float,
    val edgeAgingStrength: Float,
    val textureSeed: Int
)

/**
 * Authentic Polaroid TZ Artistic / SX-70 chemical artifact modes inspired by real expired & artistic packs,
 * rendered at ~60% tasteful intensity and randomized per shot.
 */
enum class ChemicalArtifactMode {
    /** Clean development (zero corner/patch defects). */
    NONE,
    /** Subtle horizontal roller pressure line, micro-speckles, and organic edge bleed. */
    SUBTLE_ROLLER_SPECKLE,
    /** Feathered crystalline white reagent spread ("snowflake") tucked in a corner. */
    FEATHERED_SPREAD,
    /** Unspread dark-brown reagent corner flap with frosty white rim. */
    UNSPREAD_CORNER,
    /** Bottom opacification light-leak flames along the lower emulsion edge. */
    BOTTOM_OPACIFICATION,
    /** Organic milky-pink/chalky-cream emulsion blister patches & frosted grain near a corner/edge. */
    EMULSION_PATCH_BLISTER,
    /** Cloudy dark emerald-olive reagent pooling & ragged seal edge in an upper corner. */
    EMERALD_POOL_SEAL
}

/**
 * Per-shot organic variation making consecutive SX-77 photographs noticeably distinct,
 * faithfully reproducing real Polaroid TZ Artistic pack-to-pack chemistry, 3-pod spread,
 * perimeter oxidation, emulsion patches, and varied non-white plastic frames.
 */
data class PolaroidShotVariation(
    val seed: Long,
    /** Negative -> cooler petrol-teal; Positive -> noticeably more yellow-green / olive-chartreuse. */
    val yellowGreenDrift: Float,
    /** Negative -> deeper punchier shadows; Positive -> milkier, dreamier lifted shadows. */
    val shadowLiftDrift: Float,
    /** Subtle warm/cool highlight cream drift. */
    val highlightCreamDrift: Float,
    /** Double-rim oxidized yellow-gold + deep emerald chemical edge bleed strength [0..0.75]. */
    val edgeBleedStrength: Float,
    /** Ragged icy-white/dark-green mylar seal edge notches along top/bottom rim [0..0.65]. */
    val edgeSealStrength: Float,
    /** Soft vertical 3-pod Polaroid reagent spread band strength [0..0.60] (0 = even spread). */
    val podBandStrength: Float,
    /** +1 -> brighter/cooler center pod (like real SX-70 packs); -1 -> slightly denser center pod. */
    val podBandSign: Float,
    /** Faint horizontal roller line strength (0 = none) & vertical position [0.20..0.80]. */
    val rollerLineStrength: Float,
    val rollerLineY: Float,
    /** Fine white micro-speckle dust density (0 = none). */
    val microSpeckleStrength: Float,
    /** Primary chemical artifact mode (NONE on ~16% of shots, subtle on ~26%, artistic on ~58%). */
    val artifactMode: ChemicalArtifactMode,
    /** Corner index (0=TL, 1=TR, 2=BL, 3=BR) for localized spread/patch/pool artifacts. */
    val artifactCorner: Int,
    /** Normalized artifact scale [0.09..0.22] calibrated to ~60% tasteful intensity. */
    val artifactScale: Float,
    /** Localized TZ Artistic red / reddish-orange chemical wash strength (0 = off, 0.74..0.96 = active). */
    val redOrangeWashStrength: Float = 0.0f,
    /** Organic fractional photo coverage (~0.30, ~0.50, or ~0.70 of the 79x79mm image area). */
    val redOrangeWashCoverage: Float = 0.0f,
    /** Random sweep direction in radians [0..2*PI] for organic cloud-warped patch placement. */
    val redOrangeWashAngle: Float = 0.0f,
    /** Hue blend: 0.0 = dusty rose-red / terracotta, 1.0 = warm burnt reddish-orange / copper. */
    val redOrangeWashHueMix: Float = 0.5f,
    /** Randomized non-pure-white Polaroid SX-70 plastic frame tone. */
    val frameTone: PolaroidFrameTone
) {
    companion object {
        /** Neutral zero-drift preset used for the live 60fps viewfinder preview. */
        val LIVE_PREVIEW_NEUTRAL = PolaroidShotVariation(
            seed = 77L,
            yellowGreenDrift = 0.0f,
            shadowLiftDrift = 0.0f,
            highlightCreamDrift = 0.0f,
            edgeBleedStrength = 0.16f,
            edgeSealStrength = 0.0f,
            podBandStrength = 0.0f,
            podBandSign = 1.0f,
            rollerLineStrength = 0.0f,
            rollerLineY = 0.5f,
            microSpeckleStrength = 0.0f,
            artifactMode = ChemicalArtifactMode.NONE,
            artifactCorner = 0,
            artifactScale = 0.0f,
            redOrangeWashStrength = 0.0f,
            redOrangeWashCoverage = 0.0f,
            redOrangeWashAngle = 0.0f,
            redOrangeWashHueMix = 0.5f,
            frameTone = PolaroidFrameTone(
                family = FrameToneFamily.LIGHT_GREY,
                baseR = 0.89f,
                baseG = 0.89f,
                baseB = 0.88f,
                textureStrength = 0.014f,
                edgeAgingStrength = 0.018f,
                textureSeed = 77
            )
        )

        fun generate(profile: PolaroidFilmProfile, seed: Long = Random.nextLong()): PolaroidShotVariation {
            val rng = Random(seed)

            // 1. Broad, expressive yellow-green vs petrol-teal chemistry drift so consecutive shots visibly differ
            val uniform = rng.nextFloat()
            val bell = (rng.nextFloat() + rng.nextFloat()) * 0.5f
            val blend = uniform * 0.68f + bell * 0.32f
            val yellowGreenDrift = profile.yellowGreenDriftMin +
                blend * (profile.yellowGreenDriftMax - profile.yellowGreenDriftMin)

            // 2. Noticeable shadow lift & highlight cream variation per shot
            val liftBlend = (rng.nextFloat() * 2f - 1f) * 0.65f + ((rng.nextFloat() + rng.nextFloat()) - 1f) * 0.35f
            val shadowLiftDrift = liftBlend * profile.shadowLiftDriftRange
            val highlightCreamDrift = (rng.nextFloat() * 2f - 1f) * 0.055f

            // 3. Authentic Polaroid TZ Artistic artifact mix (~16% clean, ~26% subtle, ~58% artistic at ~60% intensity)
            val roll = rng.nextFloat()
            val cleanThreshold = (1.0f - profile.artifactProbability).coerceIn(0.12f, 0.55f)
            val subtleThreshold = cleanThreshold + (1.0f - cleanThreshold) * 0.32f

            val artifactMode: ChemicalArtifactMode
            val edgeBleedStrength: Float
            val edgeSealStrength: Float
            val podBandStrength: Float
            val rollerLineStrength: Float
            val microSpeckleStrength: Float
            val artifactScale: Float

            when {
                roll < cleanThreshold -> {
                    // Clean frame (no heavy artifacts, optional very gentle perimeter warmth)
                    artifactMode = ChemicalArtifactMode.NONE
                    edgeBleedStrength = if (rng.nextFloat() < 0.45f) 0.10f + rng.nextFloat() * 0.18f else 0.0f
                    edgeSealStrength = 0.0f
                    podBandStrength = if (rng.nextFloat() < 0.25f) 0.14f + rng.nextFloat() * 0.16f else 0.0f
                    rollerLineStrength = 0.0f
                    microSpeckleStrength = 0.0f
                    artifactScale = 0.0f
                }

                roll < subtleThreshold -> {
                    // Subtle SX-70 character: 3-pod vertical spread, yellow-emerald rim, roller streak, micro specks
                    artifactMode = ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE
                    edgeBleedStrength = 0.28f + rng.nextFloat() * 0.34f
                    edgeSealStrength = if (rng.nextFloat() < 0.55f) 0.18f + rng.nextFloat() * 0.28f else 0.0f
                    podBandStrength = if (rng.nextFloat() < 0.62f) 0.22f + rng.nextFloat() * 0.32f else 0.0f
                    rollerLineStrength = if (rng.nextFloat() < 0.55f) 0.20f + rng.nextFloat() * 0.32f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.72f) 0.28f + rng.nextFloat() * 0.40f else 0.0f
                    artifactScale = 0.0f
                }

                else -> {
                    // Classic Polaroid TZ Artistic chemical artifacts calibrated to ~60% tasteful strength
                    val artPick = rng.nextFloat()
                    artifactMode = when {
                        artPick < 0.28f -> ChemicalArtifactMode.EMULSION_PATCH_BLISTER
                        artPick < 0.54f -> ChemicalArtifactMode.EMERALD_POOL_SEAL
                        artPick < 0.72f -> ChemicalArtifactMode.FEATHERED_SPREAD
                        artPick < 0.87f -> ChemicalArtifactMode.UNSPREAD_CORNER
                        else -> ChemicalArtifactMode.BOTTOM_OPACIFICATION
                    }
                    edgeBleedStrength = 0.36f + rng.nextFloat() * 0.38f
                    edgeSealStrength = if (rng.nextFloat() < 0.75f) 0.26f + rng.nextFloat() * 0.36f else 0.0f
                    podBandStrength = if (rng.nextFloat() < 0.58f) 0.24f + rng.nextFloat() * 0.36f else 0.0f
                    rollerLineStrength = if (rng.nextFloat() < 0.45f) 0.18f + rng.nextFloat() * 0.28f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.70f) 0.28f + rng.nextFloat() * 0.42f else 0.0f
                    artifactScale = 0.10f + rng.nextFloat() * 0.11f
                }
            }

            val podBandSign = if (rng.nextFloat() < 0.68f) 1.0f else -1.0f
            val rollerLineY = 0.20f + rng.nextFloat() * 0.60f
            val artifactCorner = when (artifactMode) {
                ChemicalArtifactMode.UNSPREAD_CORNER,
                ChemicalArtifactMode.EMERALD_POOL_SEAL -> if (rng.nextBoolean()) 0 else 1
                else -> rng.nextInt(4)
            }

            // 4. Occasional localized TZ Artistic red / reddish-orange dye-migration wash (~1 in 8 shots, 30% / 50% / 70%)
            val hasRedOrangeWash = profile.redOrangeWashProbability > 0.001f &&
                rng.nextFloat() < profile.redOrangeWashProbability
            val redOrangeWashStrength: Float
            val redOrangeWashCoverage: Float
            val redOrangeWashAngle: Float
            val redOrangeWashHueMix: Float
            if (hasRedOrangeWash) {
                redOrangeWashStrength = 0.74f + rng.nextFloat() * 0.22f
                // Randomly choose ~30%, ~50%, or ~70% organic photo coverage (never 100% uniform)
                val tierRoll = rng.nextFloat()
                redOrangeWashCoverage = when {
                    tierRoll < 0.34f -> 0.27f + rng.nextFloat() * 0.07f // ~30%
                    tierRoll < 0.68f -> 0.46f + rng.nextFloat() * 0.08f // ~50%
                    else -> 0.66f + rng.nextFloat() * 0.07f             // ~70%
                }
                redOrangeWashAngle = rng.nextFloat() * (Math.PI.toFloat() * 2.0f)
                // 0.08 = dusty rose-red / terracotta, 0.92 = warm burnt reddish-orange / copper
                redOrangeWashHueMix = 0.08f + rng.nextFloat() * 0.84f
            } else {
                redOrangeWashStrength = 0.0f
                redOrangeWashCoverage = 0.0f
                redOrangeWashAngle = 0.0f
                redOrangeWashHueMix = 0.5f
            }

            // 5. Widely varied non-pure-white vintage Polaroid plastic frame tone on EVERY shot
            val frameTone = generateFrameTone(rng)

            return PolaroidShotVariation(
                seed = seed,
                yellowGreenDrift = yellowGreenDrift,
                shadowLiftDrift = shadowLiftDrift,
                highlightCreamDrift = highlightCreamDrift,
                edgeBleedStrength = edgeBleedStrength,
                edgeSealStrength = edgeSealStrength,
                podBandStrength = podBandStrength,
                podBandSign = podBandSign,
                rollerLineStrength = rollerLineStrength,
                rollerLineY = rollerLineY,
                microSpeckleStrength = microSpeckleStrength,
                artifactMode = artifactMode,
                artifactCorner = artifactCorner,
                artifactScale = artifactScale,
                redOrangeWashStrength = redOrangeWashStrength,
                redOrangeWashCoverage = redOrangeWashCoverage,
                redOrangeWashAngle = redOrangeWashAngle,
                redOrangeWashHueMix = redOrangeWashHueMix,
                frameTone = frameTone
            )
        }

        private fun generateFrameTone(rng: Random): PolaroidFrameTone {
            val pick = rng.nextFloat()
            return when {
                pick < 0.26f -> {
                    val v = 0.875f + rng.nextFloat() * 0.052f
                    val coolShift = (rng.nextFloat() - 0.30f) * 0.014f
                    PolaroidFrameTone(
                        family = FrameToneFamily.LIGHT_GREY,
                        baseR = (v - coolShift).coerceIn(0.85f, 0.932f),
                        baseG = v.coerceIn(0.86f, 0.932f),
                        baseB = (v + coolShift).coerceIn(0.86f, 0.938f),
                        textureStrength = 0.011f + rng.nextFloat() * 0.008f,
                        edgeAgingStrength = 0.016f + rng.nextFloat() * 0.016f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }

                pick < 0.54f -> {
                    val v = 0.725f + rng.nextFloat() * 0.088f
                    val tint = (rng.nextFloat() - 0.5f) * 0.014f
                    PolaroidFrameTone(
                        family = FrameToneFamily.DARKER_GREY,
                        baseR = (v + tint).coerceIn(0.71f, 0.825f),
                        baseG = v.coerceIn(0.72f, 0.825f),
                        baseB = (v - tint * 0.3f).coerceIn(0.71f, 0.830f),
                        textureStrength = 0.013f + rng.nextFloat() * 0.009f,
                        edgeAgingStrength = 0.022f + rng.nextFloat() * 0.020f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }

                pick < 0.80f -> {
                    val base = 0.840f + rng.nextFloat() * 0.062f
                    val warmth = 0.036f + rng.nextFloat() * 0.032f
                    PolaroidFrameTone(
                        family = FrameToneFamily.WARM_BROWN_GREY,
                        baseR = (base + warmth * 0.60f).coerceIn(0.83f, 0.928f),
                        baseG = (base - warmth * 0.06f).coerceIn(0.80f, 0.900f),
                        baseB = (base - warmth * 1.25f).coerceIn(0.72f, 0.845f),
                        textureStrength = 0.013f + rng.nextFloat() * 0.009f,
                        edgeAgingStrength = 0.024f + rng.nextFloat() * 0.022f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }

                else -> {
                    val base = 0.755f + rng.nextFloat() * 0.072f
                    val warmth = 0.032f + rng.nextFloat() * 0.028f
                    PolaroidFrameTone(
                        family = FrameToneFamily.AGED_TAUPE_GREY,
                        baseR = (base + warmth * 0.58f).coerceIn(0.75f, 0.855f),
                        baseG = (base - warmth * 0.05f).coerceIn(0.73f, 0.830f),
                        baseB = (base - warmth * 1.15f).coerceIn(0.67f, 0.785f),
                        textureStrength = 0.014f + rng.nextFloat() * 0.010f,
                        edgeAgingStrength = 0.026f + rng.nextFloat() * 0.022f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }
            }
        }
    }
}
