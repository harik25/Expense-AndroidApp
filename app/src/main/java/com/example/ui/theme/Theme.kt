package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppThemeMode

data class BachatColors(
  val background: Color,
  val cardBackground: Color,
  val surface: Color,
  val selectedSegmentBg: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val divider: Color,
  val ink: Color,
  val onInk: Color,
  val successTint: Color,
  val successText: Color,
  val dangerTint: Color,
  val dangerText: Color,
  val warningTint: Color,
  val warningText: Color,
  val indigoTint: Color,
  val indigoText: Color,
  val isDark: Boolean
)

val LightBachatColors = BachatColors(
  background = BachatBackground,
  cardBackground = Color.White,
  surface = BachatSurface,
  selectedSegmentBg = Color.White,
  textPrimary = BachatTextPrimary,
  textSecondary = BachatTextSecondary,
  divider = BachatDivider,
  ink = BachatInk,
  onInk = BachatOnColor,
  successTint = BachatSuccessTint,
  successText = BachatSuccessTextLight,
  dangerTint = BachatDangerTint,
  dangerText = BachatDangerTextLight,
  warningTint = BachatWarningTint,
  warningText = BachatWarningTextLight,
  indigoTint = BachatAccentIndigoTint,
  indigoText = BachatIndigoTextLight,
  isDark = false
)

val DarkBachatColors = BachatColors(
  background = BachatBackgroundDark,
  cardBackground = BachatCardDark,
  surface = BachatSurfaceDark,
  selectedSegmentBg = BachatSelectedSegmentDark,
  textPrimary = BachatTextPrimaryDark,
  textSecondary = BachatTextSecondaryDark,
  divider = BachatDividerDark,
  ink = BachatInkDark,
  onInk = BachatOnInkDark,
  successTint = BachatSuccessTintDark,
  successText = BachatSuccessTextDark,
  dangerTint = BachatDangerTintDark,
  dangerText = BachatDangerTextDark,
  warningTint = BachatWarningTintDark,
  warningText = BachatWarningTextDark,
  indigoTint = BachatAccentIndigoTintDark,
  indigoText = BachatIndigoTextDark,
  isDark = true
)

val LocalBachatColors = staticCompositionLocalOf { LightBachatColors }

object BachatTheme {
  val colors: BachatColors
    @Composable
    get() = LocalBachatColors.current
}

private val LightColorScheme = lightColorScheme(
  primary = BachatInk,
  onPrimary = BachatOnColor,
  primaryContainer = BachatSurface,
  onPrimaryContainer = BachatTextPrimary,
  secondary = BachatTextSecondary,
  onSecondary = BachatOnColor,
  background = BachatBackground,
  onBackground = BachatTextPrimary,
  surface = BachatBackground,
  onSurface = BachatTextPrimary,
  surfaceVariant = BachatSurface,
  onSurfaceVariant = BachatTextSecondary,
  outline = BachatDivider,
  error = BachatDanger,
  onError = BachatOnColor,
  errorContainer = BachatDangerTint,
  onErrorContainer = BachatDangerTextLight
)

private val DarkColorScheme = darkColorScheme(
  primary = BachatInkDark,
  onPrimary = BachatOnInkDark,
  primaryContainer = BachatSurfaceDark,
  onPrimaryContainer = BachatTextPrimaryDark,
  secondary = BachatTextSecondaryDark,
  onSecondary = BachatOnInkDark,
  background = BachatBackgroundDark,
  onBackground = BachatTextPrimaryDark,
  surface = BachatCardDark,
  onSurface = BachatTextPrimaryDark,
  surfaceVariant = BachatSurfaceDark,
  onSurfaceVariant = BachatTextSecondaryDark,
  outline = BachatDividerDark,
  error = BachatDanger,
  onError = BachatOnColor,
  errorContainer = BachatDangerTintDark,
  onErrorContainer = Color(0xFFFCA5A5)
)

@Composable
fun MyApplicationTheme(
  themeMode: AppThemeMode = AppThemeMode.LIGHT,
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit
) {
  val useDarkTheme = when (themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> darkTheme
  }
  val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme
  val bachatColors = if (useDarkTheme) DarkBachatColors else LightBachatColors

  androidx.compose.runtime.CompositionLocalProvider(LocalBachatColors provides bachatColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content
    )
  }
}
