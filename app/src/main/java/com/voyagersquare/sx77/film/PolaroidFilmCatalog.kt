package com.voyagersquare.sx77.film

/**
 * Registry of all Polaroid SX-70 instant film emulsions available in SX-77.
 */
object PolaroidFilmCatalog {
    val all: List<PolaroidFilmProfile> = listOf(
        PolaroidTzArtistic.Profile,
        PolaroidSx70.Profile,
        PolaroidBw600.Profile
    )

    fun byId(id: String?): PolaroidFilmProfile {
        return all.firstOrNull { it.id == id } ?: PolaroidTzArtistic.Profile
    }
}
