package com.voyagersquare.sx77.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SX77Colors {
    val DeepBlack = Color(0xFF0A0A0A)
    val CardDark = Color(0xFF161616)
    val CardBorder = Color(0xFF2B2B2B)
    val ChromeSilver = Color(0xFFE0DDD7)
    val WarmGold = Color(0xFFE5B84B)
    val Sx70Red = Color(0xFFD93829)
    val TealAccent = Color(0xFF478E82)
    val TileBg = Color(0xFF1E1E1E)
    // Iconic Polaroid 5-stripe spectrum
    val StripeBlue = Color(0xFF2A7AC2)
    val StripeGreen = Color(0xFF3A9B5C)
    val StripeYellow = Color(0xFFE8C236)
    val StripeOrange = Color(0xFFE37B2B)
    val StripeRed = Color(0xFFD43A3A)
}

private val SX77DarkScheme = darkColorScheme(
    primary = SX77Colors.WarmGold,
    onPrimary = Color.Black,
    secondary = SX77Colors.TealAccent,
    onSecondary = Color.White,
    background = SX77Colors.DeepBlack,
    onBackground = Color.White,
    surface = SX77Colors.CardDark,
    onSurface = Color.White
)

@Composable
fun SX77Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SX77DarkScheme,
        content = content
    )
}
