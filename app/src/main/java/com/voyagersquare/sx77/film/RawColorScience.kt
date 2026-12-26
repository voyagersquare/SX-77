package com.voyagersquare.sx77.film

import kotlin.math.abs

/**
 * Pure linear-algebra utilities for transforming Camera2 RAW_SENSOR values into
 * scene-referred linear sRGB prior to Polaroid instant film emulation.
 */
object RawColorScience {

    val XYZ_D50_TO_LINEAR_SRGB: FloatArray = floatArrayOf(
         3.1338561f, -1.6168667f, -0.4906146f,
        -0.9787684f,  1.9161415f,  0.0334540f,
         0.0719453f, -0.2289914f,  1.4052427f
    )

    val XYZ_D65_TO_LINEAR_SRGB: FloatArray = floatArrayOf(
         3.2404542f, -1.5371385f, -0.4985314f,
        -0.9692660f,  1.8760108f,  0.0415560f,
         0.0556434f, -0.2040259f,  1.0572252f
    )

    val IDENTITY_3X3: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    )

    fun wbGainsFromNeutralPoint(nr: Float, ng: Float, nb: Float): FloatArray {
        if (nr <= 0.001f || ng <= 0.001f || nb <= 0.001f) {
            return floatArrayOf(1f, 1f, 1f)
        }
        return floatArrayOf(
            (ng / nr).coerceIn(0.4f, 4.5f),
            1.0f,
            (ng / nb).coerceIn(0.4f, 4.5f)
        )
    }

    fun buildCameraToLinearSrgb(
        forwardMatrixD50: FloatArray?,
        colorTransform: FloatArray?,
        isD65Reference: Boolean = true
    ): FloatArray {
        if (forwardMatrixD50 != null && forwardMatrixD50.size == 9) {
            val mat = multiply3x3(XYZ_D50_TO_LINEAR_SRGB, forwardMatrixD50)
            return normalizeRows(mat)
        }
        if (colorTransform != null && colorTransform.size == 9) {
            val camToXyz = invert3x3(colorTransform)
            if (camToXyz != null) {
                val xyzToSrgb = if (isD65Reference) XYZ_D65_TO_LINEAR_SRGB else XYZ_D50_TO_LINEAR_SRGB
                val mat = multiply3x3(xyzToSrgb, camToXyz)
                return normalizeRows(mat)
            }
        }
        return IDENTITY_3X3.copyOf()
    }

    fun normalizeRows(m: FloatArray): FloatArray {
        val out = m.copyOf()
        for (row in 0 until 3) {
            val i = row * 3
            val sum = out[i] + out[i + 1] + out[i + 2]
            if (abs(sum) > 1e-4f) {
                out[i] /= sum
                out[i + 1] /= sum
                out[i + 2] /= sum
            } else {
                return IDENTITY_3X3.copyOf()
            }
        }
        return out
    }

    fun multiply3x3(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(9)
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                out[r * 3 + c] =
                    a[r * 3 + 0] * b[0 * 3 + c] +
                    a[r * 3 + 1] * b[1 * 3 + c] +
                    a[r * 3 + 2] * b[2 * 3 + c]
            }
        }
        return out
    }

    fun invert3x3(m: FloatArray): FloatArray? {
        val a00 = m[0]; val a01 = m[1]; val a02 = m[2]
        val a10 = m[3]; val a11 = m[4]; val a12 = m[5]
        val a20 = m[6]; val a21 = m[7]; val a22 = m[8]

        val c00 = a11 * a22 - a12 * a21
        val c01 = -(a10 * a22 - a12 * a20)
        val c02 = a10 * a21 - a11 * a20

        val det = a00 * c00 + a01 * c01 + a02 * c02
        if (abs(det) < 1e-6f) return null
        val invDet = 1.0f / det

        val c10 = -(a01 * a22 - a02 * a21)
        val c11 = a00 * a22 - a02 * a20
        val c12 = -(a00 * a21 - a01 * a20)

        val c20 = a01 * a12 - a02 * a11
        val c21 = -(a00 * a12 - a02 * a10)
        val c22 = a00 * a11 - a01 * a10

        return floatArrayOf(
            c00 * invDet, c10 * invDet, c20 * invDet,
            c01 * invDet, c11 * invDet, c21 * invDet,
            c02 * invDet, c12 * invDet, c22 * invDet
        )
    }

    fun toColumnMajor(rowMajor: FloatArray): FloatArray {
        return floatArrayOf(
            rowMajor[0], rowMajor[3], rowMajor[6],
            rowMajor[1], rowMajor[4], rowMajor[7],
            rowMajor[2], rowMajor[5], rowMajor[8]
        )
    }

    fun computeCenterCropScale(srcW: Int, srcH: Int, targetAspect: Float): Pair<Float, Float> {
        if (srcW <= 0 || srcH <= 0 || targetAspect <= 0f) return 1f to 1f
        val srcAspect = srcW.toFloat() / srcH.toFloat()
        return if (srcAspect > targetAspect) {
            (targetAspect / srcAspect) to 1f
        } else {
            1f to (srcAspect / targetAspect)
        }
    }
}
