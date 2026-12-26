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
 * Organic chemical artifact character for a single Polaroid SX-70 development.
 */
enum class ChemicalArtifactMode {
    /** Clean development (zero corner/roller defects). */
    NONE,
    /** Subtle horizontal roller pressure line, micro-speckles, and smooth chemical edge bleed. */
    SUBTLE_ROLLER_SPECKLE,
    /** Classic TZ Artistic feathered crystalline white reagent spread ("snowflake") in a corner. */
    FEATHERED_SPREAD,
    /** Unspread dark-brown reagent triangle/arc in a corner with frosty crystalline rim. */
    UNSPREAD_CORNER,
    /** Soft bottom light-leak / opacification flames rising from the bottom emulsion edge. */
    BOTTOM_OPACIFICATION,
    /** Dreamy warm-amber / emerald chemical fog wash tucked gently into a corner. */
    CHEMICAL_HAZE_CORNER
}

/**
 * Per-shot organic variation making consecutive SX-77 photographs noticeably distinct,
 * faithfully reproducing real Polaroid TZ Artistic pack-to-pack chemical & frame diversity.
 */
data class PolaroidShotVariation(
    val seed: Long,
    /** Negative -> cooler petrol-teal; Positive -> noticeably more yellow-green / olive-chartreuse. */
    val yellowGreenDrift: Float,
    /** Negative -> deeper punchier shadows; Positive -> milkier, dreamier lifted shadows. */
    val shadowLiftDrift: Float,
    /** Subtle warm/cool highlight cream drift. */
    val highlightCreamDrift: Float,
    /** Smooth liquid yellow-olive / emerald chemical edge bleed around the emulsion border. */
    val edgeBleedStrength: Float,
    /** Faint horizontal roller line strength (0 = none) & vertical position [0.20..0.80]. */
    val rollerLineStrength: Float,
    val rollerLineY: Float,
    /** Fine white micro-speckle dust density (0 = none). */
    val microSpeckleStrength: Float,
    /** Primary chemical artifact mode (NONE on ~18% of shots, subtle on ~34%, artistic on ~48%). */
    val artifactMode: ChemicalArtifactMode,
    /** Corner index (0=TL, 1=TR, 2=BL, 3=BR) for localized spread artifacts. */
    val artifactCorner: Int,
    /** Normalized artifact scale [0.065..0.165] keeping corner defects organic and tasteful. */
    val artifactScale: Float,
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
            edgeBleedStrength = 0.14f,
            rollerLineStrength = 0.0f,
            rollerLineY = 0.5f,
            microSpeckleStrength = 0.0f,
            artifactMode = ChemicalArtifactMode.NONE,
            artifactCorner = 0,
            artifactScale = 0.0f,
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

            // 3. Higher frequency organic chemical artifacts (~18% clean, ~34% subtle, ~48% classic TZ Artistic)
            val roll = rng.nextFloat()
            val cleanThreshold = (1.0f - profile.artifactProbability).coerceIn(0.12f, 0.45f)
            val subtleThreshold = cleanThreshold + (1.0f - cleanThreshold) * 0.42f

            val artifactMode: ChemicalArtifactMode
            val edgeBleedStrength: Float
            val rollerLineStrength: Float
            val microSpeckleStrength: Float
            val artifactScale: Float

            when {
                roll < cleanThreshold -> {
                    // Clean frame (no corner defects), occasional very subtle edge warmth
                    artifactMode = ChemicalArtifactMode.NONE
                    edgeBleedStrength = if (rng.nextFloat() < 0.45f) 0.08f + rng.nextFloat() * 0.16f else 0.0f
                    rollerLineStrength = 0.0f
                    microSpeckleStrength = 0.0f
                    artifactScale = 0.0f
                }

                roll < subtleThreshold -> {
                    // Subtle instant character: roller pressure streak, micro-speckles, smooth edge bleed
                    artifactMode = ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE
                    edgeBleedStrength = 0.18f + rng.nextFloat() * 0.34f
                    rollerLineStrength = if (rng.nextFloat() < 0.65f) 0.24f + rng.nextFloat() * 0.36f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.70f) 0.28f + rng.nextFloat() * 0.44f else 0.0f
                    artifactScale = 0.0f
                }

                else -> {
                    // Classic Polaroid TZ Artistic chemical character (procedural & organic)
                    val artPick = rng.nextFloat()
                    artifactMode = when {
                        artPick < 0.34f -> ChemicalArtifactMode.FEATHERED_SPREAD
                        artPick < 0.62f -> ChemicalArtifactMode.UNSPREAD_CORNER
                        artPick < 0.82f -> ChemicalArtifactMode.BOTTOM_OPACIFICATION
                        else -> ChemicalArtifactMode.CHEMICAL_HAZE_CORNER
                    }
                    edgeBleedStrength = 0.22f + rng.nextFloat() * 0.42f
                    rollerLineStrength = if (rng.nextFloat() < 0.55f) 0.20f + rng.nextFloat() * 0.34f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.60f) 0.24f + rng.nextFloat() * 0.38f else 0.0f
                    artifactScale = 0.075f + rng.nextFloat() * 0.090f
                }
            }

            val rollerLineY = 0.20f + rng.nextFloat() * 0.60f
            // In glReadPixels -> Android Bitmap, GL y=0 is TOP and GL y=1 is BOTTOM.
            // Keep UNSPREAD_CORNER in top corners (0=TL, 1=TR) as on real SX-70 packs, other modes any corner.
            val artifactCorner = if (artifactMode == ChemicalArtifactMode.UNSPREAD_CORNER) {
                if (rng.nextBoolean()) 0 else 1
            } else {
                rng.nextInt(4)
            }

            // 4. Widely varied non-pure-white vintage Polaroid plastic frame tone on EVERY shot
            val frameTone = generateFrameTone(rng)

            return PolaroidShotVariation(
                seed = seed,
                yellowGreenDrift = yellowGreenDrift,
                shadowLiftDrift = shadowLiftDrift,
                highlightCreamDrift = highlightCreamDrift,
                edgeBleedStrength = edgeBleedStrength,
                rollerLineStrength = rollerLineStrength,
                rollerLineY = rollerLineY,
                microSpeckleStrength = microSpeckleStrength,
                artifactMode = artifactMode,
                artifactCorner = artifactCorner,
                artifactScale = artifactScale,
                frameTone = frameTone
            )
        }

        private fun generateFrameTone(rng: Random): PolaroidFrameTone {
            val pick = rng.nextFloat()
            return when {
                pick < 0.26f -> {
                    // Light cool/neutral silver-grey plastic (#E2E4E5 .. #ECEEED)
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
                    // Clearly darker matte dove/slate grey plastic (#B9BCBC .. #CFD2D2)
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
                    // Warm brownish-grey-white / aged cream-taupe plastic (#DFD4C4 .. #ECE2D2)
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
                    // Deeper weathered brownish-grey / antique taupe plastic (#C5BBB0 .. #D7CDC0)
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
