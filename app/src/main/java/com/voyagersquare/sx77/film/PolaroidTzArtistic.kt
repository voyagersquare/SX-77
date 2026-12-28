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
        // Soft-to-medium instant contrast with lifted velvety shadow floor & dreamy highlight roll-off
        exposureScale = 1.08f,
        toeStrength = 0.14f,
        contrast = 1.16f,
        pivot = 0.46f,
        shoulderRollOff = 0.29f,
        blackFloor = 0.088f,
        whitePoint = 0.915f,
        // Gentle plastic-lens softness + enhanced dreamy Orton-like Polaroid highlight glow
        diffusionSoftness = 0.46f,
        mottleStrength = 0.028f,
        mottleDensityCells = 520.0f,
        colorMottleChroma = 0.34f,
        bloomStrength = 0.36f,
        bloomThreshold = 0.54f,
        halationTintR = 1.00f,
        halationTintG = 0.97f,
        halationTintB = 0.70f,
        vignetteStrength = 0.28f,
        // Signature Polaroid TZ Artistic split-tone color science (slightly more expressive yellow-green & teal)
        colorMatrix = TZ_ARTISTIC_DYE_MATRIX,
        channelGammaR = 1.04f, // Softens shadows in red -> rich petrol-teal shadow separation
        channelGammaG = 0.96f, // More expressive olive/emerald instant presence
        channelGammaB = 1.02f, // Richer warm creamy-yellow highlights & cool teal shadows
        saturation = 0.89f,
        warmYellowShift = 0.28f,
        cyanSkyBias = 0.46f,
        // Lifted petrol-teal / cyan-emerald shadows (measured avg H ≈ 176°–190°)
        shadowTintR = -0.030f,
        shadowTintG = 0.118f,
        shadowTintB = 0.160f,
        // Expressive yellow-green / olive veil across midtones
        midtoneTintR = 0.010f,
        midtoneTintG = 0.032f,
        midtoneTintB = -0.038f,
        // Warm vintage vanilla-cream / pale lemon highlights
        paperTintR = 0.988f,
        paperTintG = 0.972f,
        paperTintB = 0.748f,
        // Wider & more frequent organic per-shot chemistry drift and chemical artifacts
        yellowGreenDriftMin = -0.42f,
        yellowGreenDriftMax = 0.56f,
        shadowLiftDriftRange = 0.042f,
        artifactProbability = 0.82f,
        redOrangeWashProbability = 0.125f // ~1 in 8 shots (between every 7th and 10th photo)
    )
}
