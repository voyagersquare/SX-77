package com.voyagersquare.sx77.gl

import android.opengl.GLES30
import android.util.Log
import com.voyagersquare.sx77.film.ChemicalArtifactMode
import com.voyagersquare.sx77.film.PolaroidFilmProfile
import com.voyagersquare.sx77.film.PolaroidShotVariation
import com.voyagersquare.sx77.film.RawColorScience
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

object GlUtils {
    private const val TAG = "SX77GL"

    val FULLSCREEN_QUAD_DATA: FloatArray = floatArrayOf(
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )

    fun createFloatBuffer(data: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
    }

    fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) throw RuntimeException("glCreateShader failed for type $type")
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            Log.e(TAG, "Shader compile failed:\n$info")
            throw RuntimeException("Shader compile failed: $info")
        }
        return shader
    }

    fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        if (program == 0) throw RuntimeException("glCreateProgram failed")
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (linked[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            Log.e(TAG, "Program link failed:\n$info")
            throw RuntimeException("Program link failed: $info")
        }
        return program
    }

    fun bindPolaroidUniforms(
        program: Int,
        profile: PolaroidFilmProfile,
        variation: PolaroidShotVariation,
        grainSeed: Float,
        outWidth: Int,
        outHeight: Int,
        exposureGainMultiplier: Float = 1.0f
    ) {
        val minDim = minOf(outWidth, outHeight).coerceAtLeast(1).toFloat()
        val aspectX = outWidth.toFloat() / minDim
        val aspectY = outHeight.toFloat() / minDim

        setUniform1f(program, "uIsColor", if (profile.isColor) 1.0f else 0.0f)
        setUniform3f(program, "uSpectralWeights", profile.spectralRed, profile.spectralGreen, profile.spectralBlue)
        setUniform1f(program, "uExposureScale", profile.exposureScale * exposureGainMultiplier.coerceIn(0.5f, 2.0f))
        setUniform1f(program, "uToeStrength", profile.toeStrength)
        setUniform1f(program, "uContrast", profile.contrast)
        setUniform1f(program, "uPivot", profile.pivot)
        setUniform1f(program, "uShoulderRollOff", profile.shoulderRollOff)
        setUniform1f(program, "uBlackFloor", profile.blackFloor)
        setUniform1f(program, "uWhitePoint", profile.whitePoint)
        setUniform1f(program, "uDiffusionSoftness", profile.diffusionSoftness)
        setUniform1f(program, "uMottleStrength", profile.mottleStrength)
        setUniform1f(program, "uMottleDensityCells", profile.mottleDensityCells)
        setUniform1f(program, "uColorMottleChroma", profile.colorMottleChroma)
        setUniform1f(program, "uBloomStrength", profile.bloomStrength)
        setUniform1f(program, "uBloomThreshold", profile.bloomThreshold)
        setUniform3f(program, "uHalationTint", profile.halationTintR, profile.halationTintG, profile.halationTintB)
        setUniform1f(program, "uVignetteStrength", profile.vignetteStrength)

        val matLoc = GLES30.glGetUniformLocation(program, "uColorMatrix")
        if (matLoc >= 0) {
            val colMajor = RawColorScience.toColumnMajor(profile.colorMatrix)
            GLES30.glUniformMatrix3fv(matLoc, 1, false, colMajor, 0)
        }
        setUniform3f(program, "uChannelGamma", profile.channelGammaR, profile.channelGammaG, profile.channelGammaB)
        setUniform1f(program, "uSaturation", profile.saturation)
        setUniform1f(program, "uWarmYellowShift", profile.warmYellowShift)
        setUniform1f(program, "uCyanSkyBias", profile.cyanSkyBias)
        setUniform1f(program, "uRedPopBoost", profile.redPopBoost)
        setUniform3f(program, "uShadowTint", profile.shadowTintR, profile.shadowTintG, profile.shadowTintB)
        setUniform3f(program, "uMidtoneTint", profile.midtoneTintR, profile.midtoneTintG, profile.midtoneTintB)
        setUniform3f(program, "uPaperTint", profile.paperTintR, profile.paperTintG, profile.paperTintB)

        // Per-shot Polaroid chemistry drift & procedural chemical artifacts
        setUniform1f(program, "uYellowGreenDrift", variation.yellowGreenDrift)
        setUniform1f(program, "uShadowLiftDrift", variation.shadowLiftDrift)
        setUniform1f(program, "uHighlightCreamDrift", variation.highlightCreamDrift)
        setUniform1f(program, "uEdgeBleedStrength", variation.edgeBleedStrength)
        setUniform1f(program, "uEdgeSealStrength", variation.edgeSealStrength)
        setUniform1f(program, "uPodBandStrength", variation.podBandStrength)
        setUniform1f(program, "uPodBandSign", variation.podBandSign)
        setUniform1f(program, "uRollerLineStrength", variation.rollerLineStrength)
        setUniform1f(program, "uRollerLineY", variation.rollerLineY)
        setUniform1f(program, "uMicroSpeckleStrength", variation.microSpeckleStrength)
        val modeFloat = when (variation.artifactMode) {
            ChemicalArtifactMode.NONE -> 0.0f
            ChemicalArtifactMode.SUBTLE_ROLLER_SPECKLE -> 1.0f
            ChemicalArtifactMode.FEATHERED_SPREAD -> 2.0f
            ChemicalArtifactMode.UNSPREAD_CORNER -> 3.0f
            ChemicalArtifactMode.BOTTOM_OPACIFICATION -> 4.0f
            ChemicalArtifactMode.EMULSION_PATCH_BLISTER -> 5.0f
            ChemicalArtifactMode.EMERALD_POOL_SEAL -> 6.0f
        }
        setUniform1f(program, "uArtifactMode", modeFloat)
        setUniform1f(program, "uArtifactCorner", variation.artifactCorner.toFloat())
        setUniform1f(program, "uArtifactScale", variation.artifactScale)
        setUniform1f(program, "uRedOrangeWashStrength", variation.redOrangeWashStrength)
        setUniform1f(program, "uRedOrangeWashCoverage", variation.redOrangeWashCoverage)
        setUniform1f(program, "uRedOrangeWashAngle", variation.redOrangeWashAngle)
        setUniform1f(program, "uRedOrangeWashHueMix", variation.redOrangeWashHueMix)

        setUniform1f(program, "uGrainSeed", grainSeed)
        setUniform2f(program, "uOutputAspect", aspectX, aspectY)
    }

    fun setUniform1f(program: Int, name: String, value: Float) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform1f(loc, value)
    }

    fun setUniform1i(program: Int, name: String, value: Int) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform1i(loc, value)
    }

    fun setUniform2f(program: Int, name: String, x: Float, y: Float) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform2f(loc, x, y)
    }

    fun setUniform2i(program: Int, name: String, x: Int, y: Int) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform2i(loc, x, y)
    }

    fun setUniform3f(program: Int, name: String, x: Float, y: Float, z: Float) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform3f(loc, x, y, z)
    }

    fun setUniform4f(program: Int, name: String, x: Float, y: Float, z: Float, w: Float) {
        val loc = GLES30.glGetUniformLocation(program, name)
        if (loc >= 0) GLES30.glUniform4f(loc, x, y, z, w)
    }
}
