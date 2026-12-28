package com.voyagersquare.sx77.film

import kotlin.math.max
import kotlin.math.pow

/**
 * Sensitometric, dye-diffusion, and organic variation model for Polaroid SX-70 integral instant films.
 */
data class PolaroidFilmProfile(
    val id: String,
    val code: String,
    val displayName: String,
    val fileTag: String,
    val subtitle: String,
    val nominalIso: Int = 100,
    val isColor: Boolean = true,
    val accentColorArgb: Long = 0xFF3E8E7E,
    // Instant film tone curve
    val exposureScale: Float = 1.08f,
    val toeStrength: Float = 0.14f,
    val contrast: Float = 1.18f,
    val pivot: Float = 0.46f,
    val shoulderRollOff: Float = 0.28f,
    val blackFloor: Float = 0.082f,
    val whitePoint: Float = 0.915f,
    // Polaroid SX-70 dye-diffusion softness & highlight bloom (replaces harsh 35mm silver grain)
    val diffusionSoftness: Float = 0.34f,
    val mottleStrength: Float = 0.028f,
    val mottleDensityCells: Float = 520.0f,
    val colorMottleChroma: Float = 0.30f,
    val bloomStrength: Float = 0.24f,
    val bloomThreshold: Float = 0.68f,
    val halationTintR: Float = 1.00f,
    val halationTintG: Float = 0.96f,
    val halationTintB: Float = 0.72f,
    val vignetteStrength: Float = 0.26f,
    // Row-major 3x3 instant dye matrix (each row sums to 1.00)
    val colorMatrix: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    ),
    val channelGammaR: Float = 1.0f,
    val channelGammaG: Float = 1.0f,
    val channelGammaB: Float = 1.0f,
    val saturation: Float = 0.85f,
    val warmYellowShift: Float = 0.22f,
    val cyanSkyBias: Float = 0.42f,
    val redPopBoost: Float = 0.0f,
    // Split-tone dye chemistry (shadows, midtones, creamy highlight base)
    val shadowTintR: Float = -0.024f,
    val shadowTintG: Float = 0.104f,
    val shadowTintB: Float = 0.152f,
    val midtoneTintR: Float = 0.008f,
    val midtoneTintG: Float = 0.022f,
    val midtoneTintB: Float = -0.028f,
    val paperTintR: Float = 0.985f,
    val paperTintG: Float = 0.965f,
    val paperTintB: Float = 0.790f,
    // Organic per-shot chemistry drift bounds (gives authentic pack-to-pack Polaroid character)
    val yellowGreenDriftMin: Float = -0.38f,
    val yellowGreenDriftMax: Float = 0.48f,
    val shadowLiftDriftRange: Float = 0.030f,
    val artifactProbability: Float = 0.70f,
    /** Probability (0..1) of a localized organic red / reddish-orange chemical wash (30%/50%/70% of frame). */
    val redOrangeWashProbability: Float = 0.0f,
    // Optional B&W spectral weights for future SX-70 B&W stocks
    val spectralRed: Float = 0.30f,
    val spectralGreen: Float = 0.54f,
    val spectralBlue: Float = 0.16f
) {
    /** Evaluates the characteristic instant film tone curve for linear input [0, 1]. */
    fun evaluateToneCurve(linearVal: Float, blackFloorOverride: Float = blackFloor): Float {
        val exposed = max(linearVal * exposureScale, 0f)
        val shouldered = (exposed / (1f + exposed * shoulderRollOff)) * (1f + shoulderRollOff)
        val safeVal = shouldered.coerceIn(0f, 1f)

        val perceptual = safeVal.toDouble().pow(1.0 / 2.2).toFloat()
        val toeShaped = perceptual.toDouble()
            .pow((1f + toeStrength * (1f - perceptual)).toDouble())
            .toFloat()

        val centered = toeShaped - pivot
        val sCurve = if (centered >= 0f) {
            val upperRange = max(1f - pivot, 0.001f)
            val norm = (centered / upperRange).coerceIn(0f, 1f)
            pivot + upperRange * (1f - (1f - norm).toDouble().pow(contrast.toDouble()).toFloat())
        } else {
            val lowerRange = max(pivot, 0.001f)
            val norm = (-centered / lowerRange).coerceIn(0f, 1f)
            pivot - lowerRange * (1f - (1f - norm).toDouble().pow(contrast.toDouble()).toFloat())
        }

        return (blackFloorOverride + (whitePoint - blackFloorOverride) * sCurve.coerceIn(0f, 1f))
            .coerceIn(0f, 1f)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PolaroidFilmProfile) return false
        return id == other.id && nominalIso == other.nominalIso
    }

    override fun hashCode(): Int = 31 * id.hashCode() + nominalIso
}
