package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.model.AccentPalette
import com.example.model.AppThemeMode

@Composable
fun AmusicTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    dynamicColor: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.ELECTRIC_ROSE,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        AppThemeMode.LIGHT -> false
    }
    val isAmoled = themeMode == AppThemeMode.AMOLED

    val (primaryDark, primaryContainerDark, primaryLight, secondaryDark, secondaryLight) = when (accentPalette) {
        AccentPalette.ELECTRIC_ROSE -> Quintet(ElectricRose, ElectricRoseContainer, ElectricRoseLight, NeonCyan, NeonCyanLight)
        AccentPalette.NEON_CYAN -> Quintet(NeonCyan, NeonCyanContainer, NeonCyanLight, VioletPulse, VioletPulseLight)
        AccentPalette.VIOLET_PULSE -> Quintet(VioletPulse, VioletPulseContainer, VioletPulseLight, ElectricRose, ElectricRoseLight)
        AccentPalette.AMBER_GOLD -> Quintet(AmberGold, AmberGoldContainer, AmberGoldLight, ElectricRose, ElectricRoseLight)
        AccentPalette.EMERALD_MINT -> Quintet(EmeraldMint, EmeraldMintContainer, EmeraldMintLight, NeonCyan, NeonCyanLight)
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val base = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (isAmoled) {
                base.copy(
                    background = AmoledBlack,
                    surface = AmoledBlack,
                    surfaceContainerLowest = AmoledBlack,
                    surfaceContainerLow = AmoledSurface,
                    surfaceContainer = AmoledSurface,
                )
            } else {
                base
            }
        }
        useDark -> {
            darkColorScheme(
                primary = primaryDark,
                onPrimary = Color(0xFF0A0812),
                primaryContainer = primaryContainerDark,
                onPrimaryContainer = Color(0xFFFFE4EA),
                secondary = secondaryDark,
                onSecondary = Color(0xFF06131A),
                tertiary = VioletPulse,
                background = if (isAmoled) AmoledBlack else ObsidianBackground,
                onBackground = Color(0xFFF5F3FA),
                surface = if (isAmoled) AmoledBlack else ObsidianSurface,
                onSurface = Color(0xFFF5F3FA),
                surfaceVariant = if (isAmoled) Color(0xFF161322) else ObsidianSurfaceVariant,
                onSurfaceVariant = Color(0xFFB8B0CC),
                surfaceContainerLowest = if (isAmoled) AmoledBlack else ObsidianBackground,
                surfaceContainerLow = if (isAmoled) AmoledSurface else ObsidianSurface,
                surfaceContainer = if (isAmoled) AmoledSurface else ObsidianSurface,
                surfaceContainerHigh = if (isAmoled) Color(0xFF151220) else ObsidianSurfaceVariant,
                outline = Color(0xFF3E3656),
                outlineVariant = Color(0xFF28223A),
            )
        }
        else -> {
            lightColorScheme(
                primary = primaryLight,
                onPrimary = Color.White,
                primaryContainer = primaryDark.copy(alpha = 0.16f),
                onPrimaryContainer = primaryLight,
                secondary = secondaryLight,
                onSecondary = Color.White,
                tertiary = VioletPulseLight,
                background = DaylightBackground,
                onBackground = Color(0xFF181424),
                surface = DaylightSurface,
                onSurface = Color(0xFF181424),
                surfaceVariant = DaylightSurfaceVariant,
                onSurfaceVariant = Color(0xFF534B69),
                surfaceContainerLow = DaylightSurface,
                surfaceContainer = DaylightSurface,
                surfaceContainerHigh = DaylightSurfaceVariant,
                outline = Color(0xFFC8BEDD),
                outlineVariant = Color(0xFFE2DAF2),
            )
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

private data class Quintet<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
