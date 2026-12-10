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

@Composable
fun PrintGoTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.MODERN_BLUE,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        AppThemeStyle.CLASSIC_PROFESSIONAL -> if (darkTheme) ClassicDarkColors else ClassicLightColors
        AppThemeStyle.MODERN_BLUE -> if (darkTheme) ModernBlueDarkColors else ModernBlueLightColors
        AppThemeStyle.PREMIUM_PURPLE -> if (darkTheme) PremiumPurpleDarkColors else PremiumPurpleLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PrintGoTypography,
        shapes = PrintGoShapes,
        content = content
    )
}
