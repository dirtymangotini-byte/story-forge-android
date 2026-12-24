package com.mangotini.storyforge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F4E43),
    onPrimary = Color(0xFFFFF9F0),
    primaryContainer = Color(0xFFD7E8DF),
    onPrimaryContainer = Color(0xFF10332B),
    secondary = Color(0xFF9A512C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF8DDCB),
    onSecondaryContainer = Color(0xFF3B1B0B),
    tertiary = Color(0xFF6A5B2E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEFE4C2),
    onTertiaryContainer = Color(0xFF2A2209),
    background = Color(0xFFFAF5EC),
    onBackground = Color(0xFF211C16),
    surface = Color(0xFFFDF9F1),
    onSurface = Color(0xFF211C16),
    surfaceVariant = Color(0xFFEFE6D8),
    onSurfaceVariant = Color(0xFF5D5346),
    outline = Color(0xFF8B7E6E),
    outlineVariant = Color(0xFFD6C8B6),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    surfaceContainerLowest = Color(0xFFFFFCF7),
    surfaceContainerLow = Color(0xFFF7F1E6),
    surfaceContainer = Color(0xFFF2EBDD),
    surfaceContainerHigh = Color(0xFFECE4D5),
    surfaceContainerHighest = Color(0xFFE5DCCB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCDBB),
    onPrimary = Color(0xFF0C332B),
    primaryContainer = Color(0xFF234F45),
    onPrimaryContainer = Color(0xFFC3EADB),
    secondary = Color(0xFFF0A77F),
    onSecondary = Color(0xFF52230D),
    secondaryContainer = Color(0xFF73381B),
    onSecondaryContainer = Color(0xFFFFDCC8),
    tertiary = Color(0xFFD8C58A),
    onTertiary = Color(0xFF3A2F09),
    tertiaryContainer = Color(0xFF514521),
    onTertiaryContainer = Color(0xFFF5E7BE),
    background = Color(0xFF15130F),
    onBackground = Color(0xFFEDE4D6),
    surface = Color(0xFF1C1915),
    onSurface = Color(0xFFEDE4D6),
    surfaceVariant = Color(0xFF302B24),
    onSurfaceVariant = Color(0xFFD4C4B2),
    outline = Color(0xFF9C8D7B),
    outlineVariant = Color(0xFF4C4439),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    surfaceContainerLowest = Color(0xFF100E0B),
    surfaceContainerLow = Color(0xFF1A1713),
    surfaceContainer = Color(0xFF211D18),
    surfaceContainerHigh = Color(0xFF2B2620),
    surfaceContainerHighest = Color(0xFF363029)
)

private val DisplayFamily = FontFamily.Serif
private val BodyFamily = FontFamily.SansSerif

private val ForgeTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp
    ),
    displaySmall = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp
    )
)

private val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StoryForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ForgeTypography,
        shapes = ForgeShapes,
        content = content
    )
}
