package com.voyagersquare.sx77.film

import kotlin.random.Random

/**
 * Vintage Polaroid cardstock paper family selected randomly per print (never sterile #FFFFFF).
 */
enum class FrameToneFamily {
    /** Soft light silver-grey / off-white cardstock (e.g. #E6E7E8 .. #EEF0F0). */
    LIGHT_GREY,
    /** Clearly darker matte dove-grey scanned cardstock (e.g. #C7C9C8 .. #D8DAD9). */
    DARKER_GREY,
    /** Warm aged brownish-grey-white / vintage taupe cardstock (e.g. #DDD5C9 .. #E8E0D4). */
    WARM_BROWN_GREY
}

/**
 * Cardstock color & paper texture parameters for the iconic 88 x 107 mm Polaroid SX-70 frame.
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
    /** Subtle horizontal roller pressure line and/or micro-speckles. */
    SUBTLE_ROLLER_SPECKLE,
    /** Classic TZ Artistic feathered crystalline white reagent spread ("snowflake") in a corner/bottom. */
    FEATHERED_SPREAD,
    /** Unspread dark-brown reagent triangle/arc in a top corner (like real TZ Artistic packs). */
    UNSPREAD_CORNER,
    /** Soft bottom light-leak / opacification flames along the bottom emulsion edge. */
    BOTTOM_OPACIFICATION
}

/**
 * Per-shot organic variation making every single SX-77 photograph subtly unique,
 * faithfully reproducing real Polaroid TZ Artistic pack-to-pack chemical behavior:
 * - Varying yellow-green vs petrol-teal chemistry balance
 * - Varying shadow lift & contrast density
 * - Varying artifact intensity (some shots completely clean, some subtle, some classic artistic)
 * - Varying off-white / light-grey / darker-grey / warm brownish-grey Polaroid frame cardstock
 */
data class PolaroidShotVariation(
    /** Seed for deterministic procedural rendering & unit testing. */
    val seed: Long,
    /** Negative -> cooler petrol-teal; Positive -> noticeably more yellow-green / olive-chartreuse. */
    val yellowGreenDrift: Float,
    /** Negative -> deeper punchier shadows; Positive -> milkier lifted shadows. */
    val shadowLiftDrift: Float,
    /** Subtle warm/cool highlight cream drift. */
    val highlightCreamDrift: Float,
    /** Subtle yellow-olive / emerald chemical edge bleed around the emulsion border (0 = none). */
    val edgeBleedStrength: Float,
    /** Faint horizontal roller line strength (0 = none) & vertical position [0.22..0.78]. */
    val rollerLineStrength: Float,
    val rollerLineY: Float,
    /** Fine white micro-speckle dust density (0 = none). */
    val microSpeckleStrength: Float,
    /** Primary chemical artifact mode (NONE on ~30% of shots). */
    val artifactMode: ChemicalArtifactMode,
    /** Corner/anchor index (0=TL, 1=TR, 2=BL, 3=BR) for localized spread artifacts. */
    val artifactCorner: Int,
    /** Normalized artifact scale [0.06..0.16] so artifacts stay tasteful and never ruin the subject. */
    val artifactScale: Float,
    /** Randomized non-pure-white Polaroid SX-70 frame cardstock tone. */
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
                textureStrength = 0.025f,
                edgeAgingStrength = 0.02f,
                textureSeed = 77
            )
        )

        /**
         * Generates a fresh organic per-shot variation for the given Polaroid film profile.
         */
        fun generate(profile: PolaroidFilmProfile, seed: Long = Random.nextLong()): PolaroidShotVariation {
            val rng = Random(seed)

            // 1. Yellow-green vs petrol-teal chemistry drift (triangular-ish distribution centered slightly warm-green)
            val u1 = rng.nextFloat()
            val u2 = rng.nextFloat()
            val centered = (u1 + u2) * 0.5f // 0..1 bell curve
            val yellowGreenDrift = profile.yellowGreenDriftMin +
                centered * (profile.yellowGreenDriftMax - profile.yellowGreenDriftMin)

            // 2. Shadow lift / contrast organic variation
            val shadowLiftDrift = ((rng.nextFloat() + rng.nextFloat()) - 1.0f) * profile.shadowLiftDriftRange
            val highlightCreamDrift = (rng.nextFloat() * 2f - 1f) * 0.035f

            // 3. Organic chemical artifacts (~30% completely clean, ~42% subtle, ~28% classic artistic)
            val roll = rng.nextFloat()
            val cleanThreshold = (1.0f - profile.artifactProbability).coerceIn(0.15f, 0.55f)
            val subtleThreshold = cleanThreshold + (1.0f - cleanThreshold) * 0.58f

            val artifactMode: ChemicalArtifactMode
            val edgeBleedStrength: Float
            val rollerLineStrength: Float
            val microSpeckleStrength: Float
            val artifactScale: Float

            when {
                roll < cleanThreshold -> {
                    // Clean, crisp TZ Artistic frame (zero corner/roller defects)
                    artifactMode = ChemicalArtifactMode.NONE
                    edgeBleedStrength = if (rng.nextFloat() < 0.40f) rng.nextFloat() * 0.14f else 0.0f
                    rollerLineStrength = 0.0f
                    microSpeckleStrength = 0.0f
                    artifactScale = 0.0f
                }

                roll < subtleThreshold -> {
                    // Subtle instant character: gentle roller streak, micro specks, or light edge tint
                    artifactMode = ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE
                    edgeBleedStrength = 0.10f + rng.nextFloat() * 0.28f
                    rollerLineStrength = if (rng.nextFloat() < 0.55f) 0.18f + rng.nextFloat() * 0.34f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.60f) 0.22f + rng.nextFloat() * 0.42f else 0.0f
                    artifactScale = 0.0f
                }

                else -> {
                    // Classic recognizable Polaroid TZ Artistic chemical character (procedural & corner-tucked)
                    val artPick = rng.nextFloat()
                    artifactMode = when {
                        artPick < 0.46f -> ChemicalArtifactMode.FEATHERED_SPREAD
                        artPick < 0.76f -> ChemicalArtifactMode.UNSPREAD_CORNER
                        else -> ChemicalArtifactMode.BOTTOM_OPACIFICATION
                    }
                    edgeBleedStrength = 0.18f + rng.nextFloat() * 0.40f
                    rollerLineStrength = if (rng.nextFloat() < 0.45f) 0.16f + rng.nextFloat() * 0.30f else 0.0f
                    microSpeckleStrength = if (rng.nextFloat() < 0.50f) 0.18f + rng.nextFloat() * 0.35f else 0.0f
                    artifactScale = 0.065f + rng.nextFloat() * 0.085f
                }
            }

            val rollerLineY = 0.24f + rng.nextFloat() * 0.52f
            // For UNSPREAD_CORNER, real Polaroid packs almost always show it in Top-Left (0) or Top-Right (1)
            val artifactCorner = if (artifactMode == ChemicalArtifactMode.UNSPREAD_CORNER) {
                if (rng.nextBoolean()) 0 else 1
            } else {
                rng.nextInt(4)
            }

            // 4. Randomized slightly greyish / aged Polaroid cardstock frame tone (NEVER pure #FFFFFF!)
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
                pick < 0.36f -> {
                    // Light cool/neutral off-white grey (#E3E4E5 .. #EEEFEE)
                    val v = 0.875f + rng.nextFloat() * 0.055f // 0.875..0.930 (clearly not sterile 1.00)
                    val coolShift = (rng.nextFloat() - 0.35f) * 0.014f
                    PolaroidFrameTone(
                        family = FrameToneFamily.LIGHT_GREY,
                        baseR = (v - coolShift).coerceIn(0.84f, 0.935f),
                        baseG = v.coerceIn(0.85f, 0.935f),
                        baseB = (v + coolShift).coerceIn(0.85f, 0.942f),
                        textureStrength = 0.022f + rng.nextFloat() * 0.016f,
                        edgeAgingStrength = 0.018f + rng.nextFloat() * 0.018f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }

                pick < 0.70f -> {
                    // Darker vintage dove-grey cardstock (#C8CAC9 .. #DCDEDD) — like scanned vintage SX-70 prints
                    val v = 0.775f + rng.nextFloat() * 0.080f // 0.775..0.855
                    val tint = (rng.nextFloat() - 0.5f) * 0.012f
                    PolaroidFrameTone(
                        family = FrameToneFamily.DARKER_GREY,
                        baseR = (v + tint).coerceIn(0.75f, 0.865f),
                        baseG = v.coerceIn(0.76f, 0.865f),
                        baseB = (v - tint * 0.4f).coerceIn(0.75f, 0.865f),
                        textureStrength = 0.028f + rng.nextFloat() * 0.020f,
                        edgeAgingStrength = 0.025f + rng.nextFloat() * 0.024f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }

                else -> {
                    // Warm brownish-grey-white / aged parchment-taupe (#D7CEC2 .. #EAE2D6)
                    val base = 0.835f + rng.nextFloat() * 0.068f // 0.835..0.903
                    val warmth = 0.026f + rng.nextFloat() * 0.028f // noticeable warm brown-grey cast
                    PolaroidFrameTone(
                        family = FrameToneFamily.WARM_BROWN_GREY,
                        baseR = (base + warmth * 0.55f).coerceIn(0.82f, 0.925f),
                        baseG = (base - warmth * 0.05f).coerceIn(0.80f, 0.900f),
                        baseB = (base - warmth * 1.15f).coerceIn(0.74f, 0.855f),
                        textureStrength = 0.028f + rng.nextFloat() * 0.022f,
                        edgeAgingStrength = 0.030f + rng.nextFloat() * 0.025f,
                        textureSeed = rng.nextInt(1, 99999)
                    )
                }
            }
        }
    }
}
