package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val OnePlusObsidianColorScheme = darkColorScheme(
    primary = OnePlusRed,
    onPrimary = Color.White,
    primaryContainer = DeepCrimsonContainer,
    onPrimaryContainer = CrimsonGlow,
    secondary = SilverSecondary,
    onSecondary = ObsidianBlack,
    secondaryContainer = GunmetalElevated,
    onSecondaryContainer = TitaniumWhite,
    tertiary = EmeraldSuccess,
    onTertiary = ObsidianBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldSuccess,
    background = ObsidianBlack,
    onBackground = TitaniumWhite,
    surface = CarbonSurface,
    onSurface = TitaniumWhite,
    surfaceVariant = GunmetalElevated,
    onSurfaceVariant = SilverSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = GunmetalElevated,
    surfaceContainerHigh = Color(0xFF21242E),
    outline = CharcoalBorder,
    outlineVariant = Color(0xFF1F222B),
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFB4AB)
)

val AITrendPilotShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AITrendPilotTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = OnePlusObsidianColorScheme,
        typography = AITrendPilotTypography,
        shapes = AITrendPilotShapes,
        content = content
    )
}
