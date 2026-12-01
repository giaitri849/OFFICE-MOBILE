package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemePreference

val LocalUseDarkTheme = staticCompositionLocalOf { false }

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivityOrNull()
  else -> null
}

private val LightColorScheme = lightColorScheme(
  primary = NavyPrimary,
  onPrimary = PureWhite,
  primaryContainer = NavyContainer,
  onPrimaryContainer = OnNavyContainer,
  secondary = SlateSecondary,
  onSecondary = PureWhite,
  secondaryContainer = SlateContainer,
  onSecondaryContainer = OnSlateContainer,
  tertiary = IceTertiary,
  onTertiary = PureWhite,
  tertiaryContainer = IceContainer,
  onTertiaryContainer = OnIceContainer,
  background = SoftWhiteBackground,
  onBackground = InkDark,
  surface = PureWhite,
  onSurface = InkDark,
  surfaceVariant = SurfaceLow,
  onSurfaceVariant = InkMuted,
  surfaceContainerLow = SurfaceLow,
  surfaceContainer = SurfaceCard,
  surfaceContainerHigh = SurfaceHigh,
  outline = OutlineSubtle,
  outlineVariant = OutlineSubtle,
  error = PdfRed,
  onError = PureWhite,
)

private val DarkColorScheme = darkColorScheme(
  primary = DarkPrimaryBlue,
  onPrimary = DarkOnPrimary,
  primaryContainer = DarkPrimaryContainer,
  onPrimaryContainer = DarkOnPrimaryContainer,
  secondary = DarkInkMuted,
  onSecondary = DarkOnPrimary,
  secondaryContainer = DarkNavySurfaceHigh,
  onSecondaryContainer = DarkInkLight,
  tertiary = IceContainer,
  onTertiary = OnIceContainer,
  background = DarkNavyBackground,
  onBackground = DarkInkLight,
  surface = DarkNavySurface,
  onSurface = DarkInkLight,
  surfaceVariant = DarkNavySurfaceHigh,
  onSurfaceVariant = DarkInkMuted,
  surfaceContainerLow = DarkNavySurface,
  surfaceContainer = DarkNavySurface,
  surfaceContainerHigh = DarkNavySurfaceHigh,
  outline = DarkOutline,
  outlineVariant = DarkOutline,
  error = ColorTokens.DarkError,
  onError = DarkOnPrimary,
)

private object ColorTokens {
  val DarkError = androidx.compose.ui.graphics.Color(0xFFFF8A8E)
}

val EduOfficeShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun EduOfficeTheme(
  themePreference: ThemePreference = ThemePreference.LIGHT,
  content: @Composable () -> Unit,
) {
  val useDark = when (themePreference) {
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = view.context.findActivityOrNull()?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !useDark
      controller.isAppearanceLightNavigationBars = !useDark
    }
  }

  CompositionLocalProvider(LocalUseDarkTheme provides useDark) {
    MaterialTheme(
      colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
      typography = EduOfficeTypography,
      shapes = EduOfficeShapes,
      content = content,
    )
  }
}
