package com.voyagersquare.sx77.camera

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ExposureMode {
    /** Polaroid SX-70 Electric-Eye Auto Exposure with Lighten/Darken wheel (-2.0..+2.0 EV). */
    AUTO,
    /** Manual Shutter override (with fixed SX-70 film ISO & Full-Sensor 18% Gray meter). */
    MANUAL
}

data class EvSplit(
    val hardwareSteps: Int,
    val residualEv: Float
) {
    val residualLinearGain: Float
        get() = 2.0.pow(residualEv.toDouble()).toFloat()
}

data class CameraCapabilities(
    val minEvSteps: Int = -6,
    val maxEvSteps: Int = 6,
    val evStepSize: Float = 1f / 3f,
    val isoRange: IntRange = 50..3200,
    val exposureTimeRangeNs: LongRange = 50_000L..500_000_000L,
    val supportsManualExposure: Boolean = true
) {
    fun supportedShutterStopsNs(): List<Long> {
        val filtered = AnalogStops.SHUTTER_STOPS_NS.filter { it in exposureTimeRangeNs }
        return filtered.ifEmpty { listOf(exposureTimeRangeNs.first, exposureTimeRangeNs.last).distinct() }
    }

    fun splitGentleEv(userEv: Float): EvSplit {
        val targetEv = AnalogStops.effectiveExposureEv(userEv)
        if (evStepSize <= 0f) return EvSplit(0, targetEv)
        val hwSteps = (targetEv / evStepSize).roundToInt().coerceIn(minEvSteps, maxEvSteps)
        val residual = targetEv - (hwSteps * evStepSize)
        return EvSplit(hardwareSteps = hwSteps, residualEv = residual)
    }
}

data class LiveTelemetry(
    val iso: Int = 100,
    val shutterNs: Long = 4_000_000L,
    val meteredExposureProduct: Double = 100.0 * 4_000_000.0,
    val aeLocked: Boolean = false
)

object AnalogStops {
    /** Smooth gentle Lighten/Darken wheel response scale (matches calibrated R-Film behavior). */
    const val GENTLE_EV_SCALE: Float = 0.60f

    fun effectiveExposureEv(userEv: Float): Float {
        return userEv.coerceIn(-2.0f, 2.0f) * GENTLE_EV_SCALE
    }

    val SHUTTER_STOPS_NS: List<Long> = listOf(
        62_500L, 125_000L, 250_000L, 500_000L, 1_000_000L, 2_000_000L,
        4_000_000L, 8_000_000L, 16_666_667L, 33_333_333L, 66_666_667L,
        125_000_000L, 250_000_000L, 500_000_000L, 1_000_000_000L
    )

    val EV_COMP_STOPS: List<Float> = listOf(
        -2.0f, -1.8f, -1.6f, -1.4f, -1.2f, -1.0f, -0.8f, -0.6f, -0.4f, -0.2f,
        0.0f,
        0.2f, 0.4f, 0.6f, 0.8f, 1.0f, 1.2f, 1.4f, 1.6f, 1.8f, 2.0f
    )

    fun computeFilmLockedExposure(
        meteredExposureProduct: Double,
        filmMaxIso: Int,
        isoRange: IntRange,
        shutterRangeNs: LongRange,
        maxAutoShutterNs: Long = 500_000_000L
    ): Pair<Int, Long> {
        val targetIso = filmMaxIso.coerceIn(isoRange)
        val safeProduct = meteredExposureProduct.coerceAtLeast(1.0)
        val minShutter = shutterRangeNs.first.coerceAtLeast(1L)
        val maxShutter = minOf(shutterRangeNs.last, maxAutoShutterNs).coerceAtLeast(minShutter)

        val idealShutterNs = (safeProduct / targetIso.toDouble()).toLong()
        if (idealShutterNs < minShutter) {
            val reducedIso = (safeProduct / minShutter.toDouble())
                .roundToInt()
                .coerceIn(isoRange.first, targetIso)
            return reducedIso to minShutter
        }
        return targetIso to idealShutterNs.coerceIn(minShutter, maxShutter)
    }

    fun nearestShutterStop(shutterNs: Long, supported: List<Long>): Long {
        if (supported.isEmpty()) return shutterNs
        return supported.minByOrNull {
            abs(ln(it.toDouble()) - ln(shutterNs.coerceAtLeast(1L).toDouble()))
        } ?: supported.first()
    }

    fun computeRelativeEv(
        manualIso: Int,
        manualShutterNs: Long,
        meteredExposureProduct: Double
    ): Float {
        if (manualIso <= 0 || manualShutterNs <= 0L || meteredExposureProduct <= 0.0) return 0f
        val manualProduct = manualIso.toDouble() * manualShutterNs.toDouble()
        return (ln(manualProduct / meteredExposureProduct) / ln(2.0)).toFloat().coerceIn(-3.0f, 3.0f)
    }

    fun formatShutter(shutterNs: Long): String {
        if (shutterNs <= 0L) return "--"
        val seconds = shutterNs / 1_000_000_000.0
        return if (seconds >= 0.75) {
            val rounded = (seconds * 10.0).roundToInt() / 10.0
            if (rounded == rounded.toInt().toDouble()) "${rounded.toInt()}\"" else "$rounded\""
        } else {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/$denom"
        }
    }

    fun formatEv(ev: Float): String {
        val rounded = (ev * 10f).roundToInt() / 10f
        return when {
            abs(rounded) < 0.05f -> "0.0"
            rounded > 0f -> "+%.1f".format(rounded)
            else -> "%.1f".format(rounded)
        }
    }
}
