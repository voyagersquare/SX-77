package com.voyagersquare.sx77.gl

import com.voyagersquare.sx77.film.PolaroidFilmProfile
import com.voyagersquare.sx77.film.PolaroidShotVariation
import java.util.Locale

/**
 * Pure-ASCII EXIF metadata builder for SX-77 Polaroid SX-70 JPEG prints.
 */
object PolaroidExifMetadata {
    const val KEY_MAKE = "Make"
    const val KEY_MODEL = "Model"
    const val KEY_LENS_MAKE = "LensMake"
    const val KEY_LENS_MODEL = "LensModel"
    const val KEY_IMAGE_DESCRIPTION = "ImageDescription"
    const val KEY_USER_COMMENT = "UserComment"
    const val KEY_SOFTWARE = "Software"

    fun buildFilmTags(
        profile: PolaroidFilmProfile,
        variation: PolaroidShotVariation,
        equivalent35mm: Int,
        aperture: Float,
        fromRaw: Boolean,
        deviceManufacturer: String,
        deviceModel: String
    ): Map<String, String> {
        val filmName = toPureAscii(profile.displayName)
        val ratedIso = profile.nominalIso
        val sourceTag = if (fromRaw) "RAW16" else "STD"
        val focalPart = if (equivalent35mm > 0) "${equivalent35mm}mm" else "45mm"
        val aperturePart = if (aperture > 0f) {
            " f/" + String.format(Locale.US, "%.2f", aperture)
        } else ""
        val deviceName = formatDeviceName(deviceManufacturer, deviceModel)
        val frameTag = variation.frameTone.family.name

        return linkedMapOf(
            KEY_MAKE to "SX-77",
            KEY_MODEL to "$filmName (ISO $ratedIso)",
            KEY_LENS_MAKE to "SX-77",
            KEY_LENS_MODEL to "SX-70 Instant $focalPart - $filmName",
            KEY_IMAGE_DESCRIPTION to "Film: $filmName | SX-70 88x107mm | ISO $ratedIso | $focalPart (SX-77 $sourceTag)",
            KEY_USER_COMMENT to "Film: $filmName | ISO: $ratedIso | Frame: $frameTag | Lens: $focalPart$aperturePart | Device: $deviceName | Pipeline: SX-77 $sourceTag",
            KEY_SOFTWARE to "SX-77 - $filmName"
        )
    }

    private fun formatDeviceName(manufacturer: String, model: String): String {
        val cleanMfg = toPureAscii(manufacturer).trim()
        val cleanModel = toPureAscii(model).trim()
        return when {
            cleanModel.isEmpty() && cleanMfg.isEmpty() -> "Android"
            cleanMfg.isEmpty() -> cleanModel
            cleanModel.isEmpty() -> cleanMfg
            cleanModel.startsWith(cleanMfg, ignoreCase = true) -> cleanModel
            else -> "$cleanMfg $cleanModel"
        }
    }

    fun toPureAscii(input: String): String {
        return buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    '\u00B7', '\u2022' -> append('-')
                    '\u2013', '\u2014' -> append('-')
                    else -> if (ch.code in 0x20..0x7E) append(ch)
                }
            }
        }
    }
}
