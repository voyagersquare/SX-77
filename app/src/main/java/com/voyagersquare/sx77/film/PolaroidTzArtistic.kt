package com.voyagersquare.sx77.film

/**
 * Calibrated Polaroid TZ Artistic (Time-Zero Artistic, SX-70 integral instant film, ISO 100)
 * emulation profile.
 *
 * Calibrated directly from pixel-level RGB/HSV, contrast, and visual analysis of 13 real
 * Polaroid TZ Artistic SX-70 prints (winter orchard, rosehips macro, vine tendrils, daisies &
 * poppies, yellow VW Beetle, Paris Montmartre church & street, rainbow umbrella, white orchard
 * blossoms, straw hat & balloons portrait, diptych rangefinder portrait, brick-wall portrait,
 * and golden autumn park bench):
 * - SHADOWS: Visibly lifted, velvety petrol-teal / emerald-cyan floor (measured avg H ≈ 184°,
 *   ranging ~155°–195° depending on per-shot chemistry drift; never crushed sterile black)
 * - MIDTONES: Characteristic instant-film yellow-green / olive-chartreuse veil (measured avg H ≈ 93°),
 *   stronger on yellow-green drifted frames and subtler/cooler on petrol-teal drifted frames
 * - HIGHLIGHTS: Softly rolled-off warm vintage vanilla-cream / pale lemon highlights (measured avg H ≈ 51°)
 * - PALETTE: Muted dusty coral/brick reds, warm buttery yellows, deep emerald-moss greens,
 *   and petrol-teal skies
 * - TEXTURE & OPTICS: Smooth velvety Polaroid dye-diffusion softness with creamy highlight glow
 *   instead of harsh 35mm silver grain, plus authentic per-shot randomized chemistry & artifact variation
 */
object PolaroidTzArtistic {
    const val ID = "polaroid_tz_artistic"

    /**
     * Polaroid TZ Artistic integral dye-diffusion matrix (strictly row-normalized to 1.00):
     * - Softens harsh digital reds toward dusty coral/terracotta
     * - Preserves lush olive-emerald greens
     * - Shifts blues gently toward signature petrol-teal
     */
    private val TZ_ARTISTIC_DYE_MATRIX = floatArrayOf(
         0.96f,  0.07f, -0.03f,
        -0.02f,  0.98f,  0.04f,
         0.02f,  0.22f,  0.76f
    )

    val Profile = PolaroidFilmProfile(
        id = ID,
        code = "TZ ARTISTIC",
        displayName = "POLAROID TZ ARTISTIC",
        fileTag = "TZARTISTIC",
        subtitle = "SX-70 INTEGRAL · ISO 100",
        nominalIso = 100,
        isColor = true,
        accentColorArgb = 0xFF478E82, // Signature TZ Artistic petrol-emerald accent
        // Soft-to-medium instant contrast with lifted velvety shadow floor & creamy rolled highlights
        exposureScale = 1.08f,
        toeStrength = 0.14f,
        contrast = 1.18f,
        pivot = 0.46f,
        shoulderRollOff = 0.28f,
        blackFloor = 0.082f,
        whitePoint = 0.915f,
        // Authentic SX-70 dye-diffusion softness & dreamy glow (no harsh 35mm grain!)
        diffusionSoftness = 0.34f,
        mottleStrength = 0.026f,
        mottleDensityCells = 520.0f,
        colorMottleChroma = 0.32f,
        bloomStrength = 0.24f,
        bloomThreshold = 0.68f,
        halationTintR = 1.00f,
        halationTintG = 0.96f,
        halationTintB = 0.72f,
        vignetteStrength = 0.26f,
        // Signature Polaroid TZ Artistic split-tone color science
        colorMatrix = TZ_ARTISTIC_DYE_MATRIX,
        channelGammaR = 1.04f, // Softens shadows in red -> rich petrol-teal shadow separation
        channelGammaG = 0.97f, // Subtle olive-green instant midtone presence
        channelGammaB = 1.01f, // Balanced cool shadows + warm vanilla highlights
        saturation = 0.85f,
        warmYellowShift = 0.22f,
        cyanSkyBias = 0.42f,
        // Lifted petrol-teal / cyan-emerald shadows (measured avg H = 184.3°)
        shadowTintR = -0.024f,
        shadowTintG = 0.104f,
        shadowTintB = 0.152f,
        // Instant yellow-green / olive veil across midtones (measured avg H = 93°)
        midtoneTintR = 0.008f,
        midtoneTintG = 0.022f,
        midtoneTintB = -0.028f,
        // Warm vintage vanilla-cream highlights (measured avg H = 50.8°)
        paperTintR = 0.985f,
        paperTintG = 0.965f,
        paperTintB = 0.790f,
        // Organic per-shot chemistry drift (some frames cooler teal, some noticeably yellow-green!)
        yellowGreenDriftMin = -0.38f,
        yellowGreenDriftMax = 0.48f,
        shadowLiftDriftRange = 0.032f,
        artifactProbability = 0.70f
    )
}
