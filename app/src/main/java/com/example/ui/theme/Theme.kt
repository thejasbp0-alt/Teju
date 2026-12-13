package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val OrderFlowDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = VoidBlack,
    primaryContainer = ValueAreaBlue,
    onPrimaryContainer = TextPrimary,
    secondary = BidEmerald,
    onSecondary = VoidBlack,
    secondaryContainer = BidEmeraldMuted,
    onSecondaryContainer = BidEmerald,
    tertiary = PocGold,
    onTertiary = VoidBlack,
    error = AskCrimson,
    onError = VoidBlack,
    errorContainer = AskCrimsonMuted,
    onErrorContainer = AskCrimson,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlatePanel,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = SlatePanel,
    surfaceContainerHigh = SlateElevated,
    outline = SteelBorder,
    outlineVariant = GridLineColor
)

val OrderFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun OrderFlowProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OrderFlowDarkColorScheme,
        typography = OrderFlowTypography,
        shapes = OrderFlowShapes,
        content = content
    )
}
