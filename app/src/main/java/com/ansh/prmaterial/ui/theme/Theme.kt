package com.ansh.prmaterial.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val PrMaterialShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandOliveLight,
    onPrimary = Color(0xFF25291F),
    primaryContainer = Color(0xFF343B2D),
    onPrimaryContainer = Color(0xFFE5E9DC),
    secondary = AccentMossLight,
    onSecondary = Color(0xFF25291F),
    secondaryContainer = Color(0xFF343A2F),
    onSecondaryContainer = Color(0xFFE2E8D8),
    tertiary = SignalRustLight,
    onTertiary = Color(0xFF32190F),
    tertiaryContainer = Color(0xFF48271B),
    onTertiaryContainer = Color(0xFFF0D4C8),
    background = CanvasDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onBackground = InkDark,
    onSurface = InkDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    error = ErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = BrandOlive,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E6D7),
    onPrimaryContainer = Color(0xFF303A28),
    secondary = AccentMoss,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E8DD),
    onSecondaryContainer = Color(0xFF343A2E),
    tertiary = SignalRust,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF1E0D7),
    onTertiaryContainer = Color(0xFF482719),
    background = Canvas,
    surface = Color(0xFFFDFCF8),
    surfaceVariant = SurfaceVariantLight,
    onBackground = Ink,
    onSurface = Ink,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineSoft,
    error = ErrorLight
)

@Composable
fun PrMaterialTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = PrMaterialShapes,
        content = content
    )
}
