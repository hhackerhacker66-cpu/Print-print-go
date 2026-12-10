package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AppThemeStyle

val PrintGoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Strictly three curated themes only:
 * 1. Classic Professional
 * 2. Modern Blue
 * 3. Premium Purple
 */
@Composable
fun PrintGoTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.MODERN_BLUE,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        AppThemeStyle.CLASSIC_PROFESSIONAL -> ClassicProfessionalColors
        AppThemeStyle.MODERN_BLUE -> ModernBlueColors
        AppThemeStyle.PREMIUM_PURPLE -> PremiumPurpleColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PrintGoTypography,
        shapes = PrintGoShapes,
        content = content
    )
}
