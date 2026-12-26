package com.voyagersquare.sx77.camera

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class RearLensInfo(
    val cameraId: String,
    val focalLengthMm: Float,
    val equivalent35mm: Int,
    val opticalZoomFactor: Float,
    val minZoomRatio: Float,
    val maxZoomRatio: Float,
    val supportsRaw: Boolean,
    val isLogicalMultiCamera: Boolean
)

data class FocalPreset(
    val label: String,
    val equivalent35mm: Int,
    val globalZoom: Float,
    val isNativeOptical: Boolean
)

data class ResolvedZoomTarget(
    val lens: RearLensInfo,
    val internalZoomRatio: Float,
    val globalZoom: Float,
    val equivalent35mm: Int,
    val useRawForStill: Boolean
)

/**
 * Multi-lens zoom resolver tuned for Polaroid SX-70 framing on Xiaomi 17T Pro:
 * defaults to 45mm (authentic 35mm-equivalent of the Polaroid SX-70's 116mm f/8 lens on 79x79mm film)
 * while still supporting 15mm, 23mm, 35mm, 45mm, and 115mm optical/in-sensor presets.
 */
object ZoomResolver {
    private const val FULL_FRAME_DIAGONAL_MM = 43.2666f
    const val DEFAULT_STARTUP_FOCAL_35MM = 45

    fun defaultStartupGlobalZoom(lenses: List<RearLensInfo>): Float {
        if (lenses.isEmpty()) return 1.0f
        val presets = buildFocalPresets(lenses)
        val preset45 = presets.firstOrNull { it.equivalent35mm == DEFAULT_STARTUP_FOCAL_35MM }
        if (preset45 != null) return preset45.globalZoom
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18).toFloat()
        val (minZ, maxZ) = globalZoomBounds(lenses)
        return (DEFAULT_STARTUP_FOCAL_35MM / mainEq).coerceIn(minZ, maxZ)
    }

    fun compute35mmEquivalent(
        focalLengthMm: Float,
        sensorWidthMm: Float,
        sensorHeightMm: Float
    ): Int {
        if (focalLengthMm <= 0f || sensorWidthMm <= 0f || sensorHeightMm <= 0f) return 24
        val diag = hypot(sensorWidthMm.toDouble(), sensorHeightMm.toDouble()).toFloat()
        if (diag <= 0.1f) return 24
        return (focalLengthMm * (FULL_FRAME_DIAGONAL_MM / diag)).roundToInt().coerceIn(10, 600)
    }

    fun normalizeRearLenses(rawLenses: List<RearLensInfo>): List<RearLensInfo> {
        if (rawLenses.isEmpty()) return emptyList()
        val mainLens = rawLenses.minByOrNull { lens ->
            abs(lens.equivalent35mm - 23) + if (lens.supportsRaw) 0 else 50
        } ?: rawLenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(15).toFloat()

        val byBucket = linkedMapOf<String, RearLensInfo>()
        for (lens in rawLenses) {
            val ratio = lens.equivalent35mm / mainEq
            val bucket = when {
                ratio < 0.82f -> "UW"
                ratio < 1.85f -> "MAIN"
                ratio < 3.8f -> "TELE_MID"
                else -> "TELE_LONG"
            }
            val existing = byBucket[bucket]
            if (existing == null || scoreLensCandidate(lens, mainLens.cameraId) > scoreLensCandidate(existing, mainLens.cameraId)) {
                byBucket[bucket] = lens.copy(
                    opticalZoomFactor = if (bucket == "MAIN") 1.0f else ratio
                )
            }
        }
        return byBucket.values.sortedBy { it.opticalZoomFactor }
    }

    private fun scoreLensCandidate(lens: RearLensInfo, mainId: String): Int {
        var score = 0
        if (lens.cameraId == mainId) score += 100
        if (lens.supportsRaw) score += 40
        if (lens.isLogicalMultiCamera) score += 20
        return score
    }

    fun globalZoomBounds(lenses: List<RearLensInfo>): Pair<Float, Float> {
        if (lenses.isEmpty()) return 1.0f to 4.0f
        val minZoom = lenses.minOf { lens ->
            if (lens.opticalZoomFactor == 1.0f) minOf(1.0f, lens.minZoomRatio) else lens.opticalZoomFactor
        }.coerceIn(0.45f, 1.0f)
        val maxRaw = lenses.maxOf { lens -> lens.opticalZoomFactor * lens.maxZoomRatio }
        return minZoom to maxRaw.coerceIn(2.0f, 10.0f)
    }

    fun buildFocalPresets(lenses: List<RearLensInfo>): List<FocalPreset> {
        if (lenses.isEmpty()) return listOf(FocalPreset("23", 23, 1.0f, true))
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18)
        val (minZ, maxZ) = globalZoomBounds(lenses)
        val presets = mutableListOf<FocalPreset>()

        val uwLens = lenses.firstOrNull { it.opticalZoomFactor < 0.82f }
        if (uwLens != null) {
            presets.add(FocalPreset("${uwLens.equivalent35mm}", uwLens.equivalent35mm, uwLens.opticalZoomFactor, true))
        } else if (minZ <= 0.75f) {
            val uwEq = (mainEq * minZ).roundToInt().coerceAtLeast(12)
            presets.add(FocalPreset("$uwEq", uwEq, minZ, true))
        }

        presets.add(FocalPreset("$mainEq", mainEq, 1.0f, true))

        val zoom35 = 35f / mainEq
        if (zoom35 in 1.15f..maxZ && lenses.none { abs(it.equivalent35mm - 35) <= 4 }) {
            presets.add(FocalPreset("35", 35, zoom35, false))
        }

        // Authentic Polaroid SX-70 116mm lens equivalent (~45mm on 35mm full-frame)
        val zoom45 = 45f / mainEq
        if (zoom45 in 1.5f..maxZ && lenses.none { abs(it.equivalent35mm - 45) <= 5 }) {
            presets.add(FocalPreset("45", 45, zoom45, false))
        }

        val teleLenses = lenses.filter { it.opticalZoomFactor >= 1.85f }
        if (teleLenses.isNotEmpty()) {
            teleLenses.forEach { tele ->
                presets.add(FocalPreset("${tele.equivalent35mm}", tele.equivalent35mm, tele.opticalZoomFactor, true))
            }
        } else {
            val zoom115 = 115f / mainEq
            if (maxZ >= 4.8f) {
                presets.add(
                    FocalPreset(
                        label = "115",
                        equivalent35mm = (mainEq * 5f).roundToInt().let { if (it in 110..125) 115 else it },
                        globalZoom = zoom115.coerceAtMost(maxZ),
                        isNativeOptical = true
                    )
                )
            }
        }

        return presets.sortedBy { it.globalZoom }
    }

    fun resolveZoom(requestedGlobalZoom: Float, lenses: List<RearLensInfo>): ResolvedZoomTarget {
        val (minZ, maxZ) = globalZoomBounds(lenses)
        val clampedGlobal = requestedGlobalZoom.coerceIn(minZ, maxZ)
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18)

        val chosenLens = if (clampedGlobal < 0.92f) {
            lenses.firstOrNull { it.opticalZoomFactor < 0.85f } ?: mainLens
        } else {
            lenses.filter { it.opticalZoomFactor <= clampedGlobal + 0.08f }
                .maxByOrNull { it.opticalZoomFactor } ?: mainLens
        }

        val internalRatio = (clampedGlobal / chosenLens.opticalZoomFactor)
            .coerceIn(chosenLens.minZoomRatio, chosenLens.maxZoomRatio)
        val actualGlobal = chosenLens.opticalZoomFactor * internalRatio
        val eq35 = (mainEq * actualGlobal).roundToInt().coerceAtLeast(12)

        val isDigitalInSensorZoom = internalRatio > 1.12f
        val isLogicalCrossLensSwitch = chosenLens.isLogicalMultiCamera &&
            (internalRatio < 0.98f || (internalRatio >= 4.6f && chosenLens.opticalZoomFactor == 1.0f))
        val useRaw = chosenLens.supportsRaw && !isDigitalInSensorZoom && !isLogicalCrossLensSwitch

        return ResolvedZoomTarget(
            lens = chosenLens,
            internalZoomRatio = internalRatio,
            globalZoom = actualGlobal,
            equivalent35mm = eq35,
            useRawForStill = useRaw
        )
    }
}
