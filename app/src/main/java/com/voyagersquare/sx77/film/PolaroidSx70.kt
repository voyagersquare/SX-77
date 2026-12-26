package com.voyagersquare.sx77.film

/**
 * Calibrated Polaroid SX-70 (Color Film for SX-70, classic integral instant film, ISO 160)
 * emulation profile.
 *
 * Calibrated directly from pixel-level RGB/HSV, tonal percentile, and visual analysis of 10 real
 * Polaroid SX-70 color prints (orange-red tram interior, primroses emulsion lift, rocking chair
 * with cherry-vermilion cushions, woman in velvety crimson coat against cherry blossoms, intimate
 * warm portrait, woman in crimson coat in tree canopy, sunlit yellow daisies, cherry tomatoes on
 * emerald polka-dot cloth, white blossoms against cerulean-teal sky, and dusk crucifix silhouette)
 * combined with Polaroid Color SX-70 technical characteristics (ISO 160, 8 exposures/pack,
 * daylight-balanced narrow-latitude integral instant chemistry):
 * - CONTRAST: Distinctly softer, gentler, lower contrast than TZ Artistic (`contrast = 0.96f`),
 *   with softly lifted velvety shadows (`blackFloor = 0.098f`) and creamy rolled-off highlights
 *   (`whitePoint = 0.892f`) for a delicate, romantic, low-contrast instant print look
 * - SIGNATURE REDS: Rich, luminous, velvety crimson / cherry-vermilion / raspberry-red density
 *   (red coats H ≈ 356°–359°, glowing vermilion cushions H ≈ 8°–17°) that stands out vividly
 *   against the soft low-contrast scene without muddying into rusty orange or distorting neutrals
 * - MIDTONES & HIGHLIGHTS: Cleaner, warmer-neutral pastel ivory / soft pale-mint highlights
 *   (zero heavy TZ Artistic yellow-green veil), intimate rosy-peach skin tones, and classic
 *   Polaroid cerulean-teal blue skies
 * - VARIATION: Gentler per-shot temperature/chemistry drift (cool slate-sage vs warm ivory-amber)
 *   and cleaner development (~48% clean frames) while retaining randomized non-white plastic frames
 */
object PolaroidSx70 {
    const val ID = "polaroid_sx70"

    /**
     * Polaroid SX-70 integral dye-diffusion matrix (strictly row-normalized to 1.00):
     * - Enhances red dye separation cleanly for velvety crimson & cherry-vermilion richness
     * - Keeps greens soft and natural vintage foliage rather than olive-yellow
     * - Gently steers blues toward classic Polaroid cerulean-teal skies
     */
    private val SX70_DYE_MATRIX = floatArrayOf(
         1.16f, -0.10f, -0.06f,
         0.01f,  0.98f,  0.01f,
         0.01f,  0.08f,  0.91f
    )

    val Profile = PolaroidFilmProfile(
        id = ID,
        code = "SX-70",
        displayName = "POLAROID SX-70",
        fileTag = "SX70",
        subtitle = "SX-70 COLOR · ISO 160",
        nominalIso = 160,
        isColor = true,
        accentColorArgb = 0xFFD04542, // Signature Polaroid SX-70 crimson-red stripe accent
        // Distinctly softer / lower contrast with open velvety shadows and gentle pastel highlight roll-off
        exposureScale = 1.05f,
        toeStrength = 0.06f,
        contrast = 0.96f,
        pivot = 0.47f,
        shoulderRollOff = 0.36f,
        blackFloor = 0.098f,
        whitePoint = 0.892f,
        // Delicate dreamy Polaroid dye-diffusion softness & creamy warm-ivory glow
        diffusionSoftness = 0.42f,
        mottleStrength = 0.024f,
        mottleDensityCells = 540.0f,
        colorMottleChroma = 0.28f,
        bloomStrength = 0.30f,
        bloomThreshold = 0.58f,
        halationTintR = 1.00f,
        halationTintG = 0.96f,
        halationTintB = 0.86f,
        vignetteStrength = 0.24f,
        // Classic Polaroid SX-70 color science: lush velvety crimson reds + clean soft vintage palette
        colorMatrix = SX70_DYE_MATRIX,
        channelGammaR = 0.96f, // Richer red density across midtones and highlights
        channelGammaG = 1.00f, // Clean neutral-soft greens
        channelGammaB = 1.01f, // Delicate warm ivory highlights & clean cerulean skies
        saturation = 0.90f,
        warmYellowShift = 0.12f,
        cyanSkyBias = 0.20f,
        redPopBoost = 0.62f,   // Signature Polaroid SX-70 velvety crimson / cherry-vermilion red richness
        // Softly lifted near-neutral velvety charcoal shadows (whisper of SX-70 sage-slate)
        shadowTintR = 0.002f,
        shadowTintG = 0.016f,
        shadowTintB = 0.014f,
        // Clean, subtle warm-rosy midtones (no heavy TZ Artistic yellow-green cast)
        midtoneTintR = 0.008f,
        midtoneTintG = 0.005f,
        midtoneTintB = -0.006f,
        // Soft creamy vintage ivory highlights
        paperTintR = 0.980f,
        paperTintG = 0.968f,
        paperTintB = 0.905f,
        // Gentler authentic SX-70 temperature drift & cleaner pack consistency (~48% clean frames)
        yellowGreenDriftMin = -0.22f,
        yellowGreenDriftMax = 0.20f,
        shadowLiftDriftRange = 0.030f,
        artifactProbability = 0.52f
    )
}
