package com.voyagersquare.sx77.film

import com.voyagersquare.sx77.camera.AnalogStops
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Full-Sensor Average (18% Middle Gray / Zone V) 16-bit linear Bayer RAW exposure calibrator.
 */
object RawExposureCalibrator {

    const val TARGET_ZONE_V_LINEAR: Float = 0.18f
    const val MANUAL_RAW_BASELINE_GAIN: Float = 1.55f
    const val MIN_AUTO_GAIN: Float = 0.70f
    const val MAX_AUTO_GAIN: Float = 2.50f

    private const val SAMPLE_COLS = 48
    private const val SAMPLE_ROWS = 36

    data class MeteringStats(
        val fullSensorLogMean: Float,
        val percentile96Linear: Float,
        val sampleCount: Int
    )

    fun calibrateRawExposureGain(
        rawPixels: ByteBuffer,
        width: Int,
        height: Int,
        cfaPattern: Int,
        blackLevel: FloatArray,
        whiteLevel: Float,
        wbGains: FloatArray,
        postRawBoost: Float,
        digitalZoomRatio: Float = 1.0f,
        isManualExposure: Boolean = false,
        evCompensation: Float = 0.0f
    ): Float {
        if (isManualExposure) return MANUAL_RAW_BASELINE_GAIN
        val stats = measureFullSensorRaw(
            rawPixels = rawPixels,
            width = width,
            height = height,
            cfaPattern = cfaPattern,
            blackLevel = blackLevel,
            whiteLevel = whiteLevel,
            wbGains = wbGains,
            postRawBoost = postRawBoost,
            digitalZoomRatio = digitalZoomRatio
        )
        return computeAutoGainFromStats(stats, evCompensation)
    }

    fun computeAutoGainFromStats(stats: MeteringStats, evCompensation: Float): Float {
        if (stats.sampleCount <= 0 || stats.fullSensorLogMean <= 0.0001f) {
            return MANUAL_RAW_BASELINE_GAIN
        }
        val effectiveEv = AnalogStops.effectiveExposureEv(evCompensation)
        val targetLinear = TARGET_ZONE_V_LINEAR * 2.0.pow(effectiveEv.toDouble()).toFloat()
        val desiredGain = targetLinear / stats.fullSensorLogMean.coerceAtLeast(0.012f)

        val highlightCeiling = 1.18f * 2.0.pow(max(0.0, effectiveEv * 0.65)).toFloat()
        val maxSafeHighlightGain = if (stats.percentile96Linear > 0.05f) {
            (highlightCeiling / stats.percentile96Linear).coerceAtLeast(MIN_AUTO_GAIN)
        } else {
            MAX_AUTO_GAIN
        }

        val guardedGain = if (desiredGain > maxSafeHighlightGain) {
            maxSafeHighlightGain + (desiredGain - maxSafeHighlightGain) * 0.25f
        } else {
            desiredGain
        }
        return guardedGain.coerceIn(MIN_AUTO_GAIN, MAX_AUTO_GAIN)
    }

    fun measureFullSensorRaw(
        rawPixels: ByteBuffer,
        width: Int,
        height: Int,
        cfaPattern: Int,
        blackLevel: FloatArray,
        whiteLevel: Float,
        wbGains: FloatArray,
        postRawBoost: Float,
        digitalZoomRatio: Float = 1.0f
    ): MeteringStats {
        if (width < 4 || height < 4 || rawPixels.capacity() < width * height * 2) {
            return MeteringStats(TARGET_ZONE_V_LINEAR, 0.5f, 0)
        }
        val zoom = digitalZoomRatio.coerceAtLeast(1.0f)
        val cropW = (width / zoom).roundToInt().coerceIn(4, width)
        val cropH = (height / zoom).roundToInt().coerceIn(4, height)
        val startX = ((width - cropW) / 2) and 0x7FFFFFFE
        val startY = ((height - cropH) / 2) and 0x7FFFFFFE
        val endX = (startX + cropW - 2).coerceAtLeast(startX)
        val endY = (startY + cropH - 2).coerceAtLeast(startY)

        val b0 = blackLevel.getOrElse(0) { 0f }
        val b1 = blackLevel.getOrElse(1) { 0f }
        val b2 = blackLevel.getOrElse(2) { 0f }
        val b3 = blackLevel.getOrElse(3) { 0f }
        val d0 = (whiteLevel - b0).coerceAtLeast(1f)
        val d1 = (whiteLevel - b1).coerceAtLeast(1f)
        val d2 = (whiteLevel - b2).coerceAtLeast(1f)
        val d3 = (whiteLevel - b3).coerceAtLeast(1f)

        val wbR = wbGains.getOrElse(0) { 1f } * postRawBoost
        val wbG = wbGains.getOrElse(1) { 1f } * postRawBoost
        val wbB = wbGains.getOrElse(2) { 1f } * postRawBoost

        val samples = FloatArray(SAMPLE_COLS * SAMPLE_ROWS)
        var count = 0
        var weightedLogSum = 0.0
        var weightTotal = 0.0

        val savedPos = rawPixels.position()
        try {
            val shortBuf = rawPixels.duplicate().order(rawPixels.order()).apply { position(0) }.asShortBuffer()
            val spanX = (endX - startX).coerceAtLeast(2)
            val spanY = (endY - startY).coerceAtLeast(2)

            for (row in 0 until SAMPLE_ROWS) {
                val v = (row + 0.5f) / SAMPLE_ROWS.toFloat()
                val py = (startY + (v * spanY).toInt()) and 0x7FFFFFFE
                val row0 = py * width
                val row1 = (py + 1) * width

                for (col in 0 until SAMPLE_COLS) {
                    val u = (col + 0.5f) / SAMPLE_COLS.toFloat()
                    val px = (startX + (u * spanX).toInt()) and 0x7FFFFFFE

                    val s00 = ((shortBuf.get(row0 + px).toInt() and 0xFFFF) - b0).coerceAtLeast(0f) / d0
                    val s01 = ((shortBuf.get(row0 + px + 1).toInt() and 0xFFFF) - b1).coerceAtLeast(0f) / d1
                    val s10 = ((shortBuf.get(row1 + px).toInt() and 0xFFFF) - b2).coerceAtLeast(0f) / d2
                    val s11 = ((shortBuf.get(row1 + px + 1).toInt() and 0xFFFF) - b3).coerceAtLeast(0f) / d3

                    val r: Float
                    val g: Float
                    val b: Float
                    when (cfaPattern) {
                        0 -> { r = s00; g = 0.5f * (s01 + s10); b = s11 }
                        1 -> { r = s01; g = 0.5f * (s00 + s11); b = s10 }
                        2 -> { r = s10; g = 0.5f * (s00 + s11); b = s01 }
                        else -> { r = s11; g = 0.5f * (s01 + s10); b = s00 }
                    }

                    val lum = (r * wbR * 0.2126f + g * wbG * 0.7152f + b * wbB * 0.0722f).coerceAtLeast(0f)
                    weightedLogSum += ln(max(lum.toDouble(), 0.0025))
                    weightTotal += 1.0
                    samples[count++] = lum
                }
            }
        } finally {
            rawPixels.position(savedPos)
        }

        if (count == 0 || weightTotal <= 0.0) {
            return MeteringStats(TARGET_ZONE_V_LINEAR, 0.5f, 0)
        }
        val logMean = exp(weightedLogSum / weightTotal).toFloat()
        samples.sort(0, count)
        val p96Index = ((count - 1) * 0.96f).roundToInt().coerceIn(0, count - 1)
        return MeteringStats(logMean, samples[p96Index], count)
    }
}
