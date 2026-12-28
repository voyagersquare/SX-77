package com.voyagersquare.sx77.film

/**
 * Calibrated Polaroid Originals B&W 600 Film (monochrome integral instant film, ISO 640)
 * emulation profile.
 *
 * Calibrated directly from pixel-level tonal percentiles, silver-to-sepia tint spread, and visual
 * analysis of 12 real Polaroid Originals B&W 600 prints (coastal rocky cove, lone sunlit tree
 * silhouette, park footbridge, dramatic cumulus clouds over white houses, high-contrast leather
 * jacket indoor portrait, courtyard pine & balconies, concrete colonnade sunlight/shadow, suburban
 * walkway, cobblestone Roman piazza, sunlit alley with glowing sky, apartment rooftops, and shaded
 * garage ramp) combined with Polaroid B&W 600 specifications (ISO 640, 8 exposures/pack, 88x107mm
 * frame with 79x79mm square monochrome print):
 * - HIGH CONTRAST & RICH TONES: Deep velvety Polaroid charcoal-blacks (`blackFloor = 0.062f`,
 *   `contrast = 1.42f`, `toeStrength = 0.22f`) paired with clean, luminous glowing whites
 *   (`whitePoint = 0.952f`, `shoulderRollOff = 0.20f`) and smooth silvery midtone gradations
 * - PANCHROMATIC SPECTRAL BALANCE: Red-flattering portrait skin tones (`spectralRed = 0.36f`),
 *   detailed foliage midtones (`spectralGreen = 0.52f`), and darkened skies for sculpted clouds
 *   (`spectralBlue = 0.12f`)
 * - VINTAGE TEXTURE & VIGNETTING: Finer ISO 640 strictly-monochrome silver-halide texture
 *   (`mottleStrength = 0.044f`, `colorMottleChroma = 0.0f`), dreamy highlight glow, and classic
 *   soft corner vignetting (`vignetteStrength = 0.34f`)
 * - ORGANIC SILVER-TO-SEPIA VARIATION: Per-shot drift spans crisp neutral silver-gelatin prints
 *   to delicate warm antique ivory-sepia prints (`R-B` from ~0.00 to +0.065), with authentic
 *   monochrome Polaroid B&W chemical quirks (pod seams, frosted bottom opacification, micro-dust,
 *   and occasional slate-grey unspread corners — never colored emerald/yellow stains)
 */
object PolaroidBw600 {
    const val ID = "polaroid_originals_bw_600"

    val Profile = PolaroidFilmProfile(
        id = ID,
        code = "B&W 600",
        displayName = "POLAROID ORIGINALS B&W 600",
        fileTag = "BW600",
        subtitle = "POLAROID B&W 600 · ISO 640",
        nominalIso = 640,
        isColor = false,
        accentColorArgb = 0xFFD8D6D0, // Classic silver-gelatin monochrome accent
        // High Polaroid B&W contrast: deep charcoal blacks, clean luminous whites, smooth grey midtones
        exposureScale = 1.06f,
        toeStrength = 0.22f,
        contrast = 1.42f,
        pivot = 0.47f,
        shoulderRollOff = 0.20f,
        blackFloor = 0.062f,
        whitePoint = 0.952f,
        // Soft vintage Polaroid optics, finer ISO 640 monochrome analog grain, dreamy white highlight bloom & corner vignette
        diffusionSoftness = 0.44f,
        mottleStrength = 0.044f,
        mottleDensityCells = 760.0f,
        colorMottleChroma = 0.0f, // Strictly monochrome analog silver texture (zero color noise)
        bloomStrength = 0.34f,
        bloomThreshold = 0.56f,
        halationTintR = 1.00f,
        halationTintG = 0.99f,
        halationTintB = 0.96f,
        vignetteStrength = 0.34f,
        // Identity dye matrix (unused in monochrome branch)
        colorMatrix = floatArrayOf(
            1f, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        ),
        saturation = 0.0f,
        warmYellowShift = 0.0f,
        cyanSkyBias = 0.0f,
        redPopBoost = 0.0f,
        // Subtle silver-gelatin paper base (cool-neutral charcoal shadows -> delicate warm silver-ivory highlights)
        shadowTintR = -0.002f,
        shadowTintG = -0.006f,
        shadowTintB = 0.004f,
        midtoneTintR = 0.006f,
        midtoneTintG = 0.001f,
        midtoneTintB = -0.007f,
        paperTintR = 0.995f,
        paperTintG = 0.986f,
        paperTintB = 0.962f,
        // Per-shot drift: -0.38 = crisp neutral silver-gelatin; +0.42 = vintage warm sepia-silver
        yellowGreenDriftMin = -0.38f,
        yellowGreenDriftMax = 0.42f,
        shadowLiftDriftRange = 0.024f,
        artifactProbability = 0.54f,
        redOrangeWashProbability = 0.0f,
        // Panchromatic B&W spectral balance: luminous portrait skin, rich foliage, sculpted dramatic skies
        spectralRed = 0.36f,
        spectralGreen = 0.52f,
        spectralBlue = 0.12f
    )
}
