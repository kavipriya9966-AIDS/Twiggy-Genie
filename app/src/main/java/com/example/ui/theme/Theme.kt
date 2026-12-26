package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = CreamSurface,
    primaryContainer = SaffronContainerLight,
    onPrimaryContainer = OnSaffronContainerLight,
    secondary = CardamomTeal,
    onSecondary = CreamSurface,
    secondaryContainer = CardamomContainerLight,
    onSecondaryContainer = OnCardamomContainerLight,
    tertiary = TurmericGold,
    onTertiary = CreamSurface,
    tertiaryContainer = TurmericContainerLight,
    onTertiaryContainer = OnTurmericContainerLight,
    background = AlabasterBg,
    onBackground = EspressoText,
    surface = CreamSurface,
    onSurface = EspressoText,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = CocoaSecondaryText,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = DangerRed,
    onError = CreamSurface,
    errorContainer = DangerContainer,
    onErrorContainer = DangerRed
)

private val ColorErrorDark = androidx.compose.ui.graphics.Color(0xFFFCA5A5)

private val DarkColors = darkColorScheme(
    primary = SaffronDarkPrimary,
    onPrimary = EspressoBg,
    primaryContainer = SaffronDarkContainer,
    onPrimaryContainer = OnSaffronDarkContainer,
    secondary = CardamomDark,
    onSecondary = EspressoBg,
    secondaryContainer = CardamomDarkContainer,
    onSecondaryContainer = OnCardamomDarkContainer,
    tertiary = TurmericDark,
    onTertiary = EspressoBg,
    tertiaryContainer = TurmericDarkContainer,
    onTertiaryContainer = TurmericContainerLight,
    background = EspressoBg,
    onBackground = CreamDarkText,
    surface = EspressoSurface,
    onSurface = CreamDarkText,
    surfaceVariant = EspressoSurfaceVariant,
    onSurfaceVariant = WarmMutedDarkText,
    outline = EspressoOutline,
    outlineVariant = EspressoSurfaceVariant,
    error = ColorErrorDark,
    onError = EspressoBg,
    errorContainer = DangerContainerDark,
    onErrorContainer = DangerContainer
)

val TwiggyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TwiggyGenieTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Keep intentional culinary saffron brand palette across all Android versions
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val _api = Build.VERSION.SDK_INT // keep reference explicit if dynamic theming is toggled later
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TwiggyTypography,
        shapes = TwiggyShapes,
        content = content
    )
}
