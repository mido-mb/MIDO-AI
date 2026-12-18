package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.AppAccentColor
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeMode

@Immutable
data class MidoPalette(
    val stageBlue: Color,
    val onPrimary: Color,
    val navyText: Color,
    val softBlue: Color,
    val tintBlue: Color,
    val surface0: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val outlinePrimary: Color,
    val outlineSecondary: Color,
    val codeBackground: Color,
    val codeText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val errorSurface: Color,
    val errorBorder: Color,
    val isLight: Boolean = false
)

val LocalMidoPalette = staticCompositionLocalOf {
    MidoPalette(
        stageBlue = BrandBlue,
        onPrimary = NavyText,
        navyText = NavyText,
        softBlue = SoftBlue,
        tintBlue = TintBlue,
        surface0 = NavySurface0,
        surface1 = NavySurface1,
        surface2 = NavySurface2,
        surface3 = NavySurface3,
        outlinePrimary = OutlinePrimary,
        outlineSecondary = OutlineSecondary,
        codeBackground = CodeBackground,
        codeText = CodeText,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textTertiary = TextTertiary,
        errorSurface = ErrorSurface,
        errorBorder = ErrorBorder,
        isLight = false
    )
}

private val MidoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun MidoTheme(
    themeMode: AppThemeMode = AppThemeMode.NAVY,
    accentColor: AppAccentColor = AppAccentColor.CYAN,
    fontScale: AppFontScale = AppFontScale.MEDIUM,
    content: @Composable () -> Unit
) {
    val accent = accentColor.color
    val accentSoft = accentColor.softColor
    val onAccent = accentColor.onAccentColor

    val palette = when (themeMode) {
        AppThemeMode.NAVY -> MidoPalette(
            stageBlue = accent,
            onPrimary = onAccent,
            navyText = onAccent,
            softBlue = accentSoft,
            tintBlue = TintBlue,
            surface0 = NavySurface0,
            surface1 = NavySurface1,
            surface2 = NavySurface2,
            surface3 = NavySurface3,
            outlinePrimary = OutlinePrimary,
            outlineSecondary = OutlineSecondary,
            codeBackground = CodeBackground,
            codeText = CodeText,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textTertiary = TextTertiary,
            errorSurface = ErrorSurface,
            errorBorder = ErrorBorder,
            isLight = false
        )
        AppThemeMode.AMOLED -> MidoPalette(
            stageBlue = accent,
            onPrimary = onAccent,
            navyText = onAccent,
            softBlue = accentSoft,
            tintBlue = TintBlue,
            surface0 = Color(0xFF000000),
            surface1 = Color(0xFF0E1116),
            surface2 = Color(0xFF171C24),
            surface3 = Color(0xFF212834),
            outlinePrimary = Color(0xFF2E3747),
            outlineSecondary = Color(0xFF1F2633),
            codeBackground = Color(0xFF05070A),
            codeText = Color(0xFFF1F5F9),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            textTertiary = Color(0xFF64748B),
            errorSurface = Color(0xFF2D1218),
            errorBorder = Color(0xFF6B2A38),
            isLight = false
        )
        AppThemeMode.LIGHT -> MidoPalette(
            stageBlue = accent,
            onPrimary = onAccent,
            navyText = Color(0xFF071A2E),
            softBlue = accentSoft,
            tintBlue = Color(0xFF075985),
            surface0 = Color(0xFFF2F7FC),
            surface1 = Color(0xFFFFFFFF),
            surface2 = Color(0xFFE7F0F9),
            surface3 = Color(0xFFD6E6F6),
            outlinePrimary = Color(0xFFB3C8DE),
            outlineSecondary = Color(0xFFD3E1EF),
            codeBackground = Color(0xFF0E2036),
            codeText = Color(0xFFEAF6FF),
            textPrimary = Color(0xFF071A2E),
            textSecondary = Color(0xFF3E5A78),
            textTertiary = Color(0xFF6A84A0),
            errorSurface = Color(0xFFFEE2E2),
            errorBorder = Color(0xFFFCA5A5),
            isLight = true
        )
    }

    val colorScheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.stageBlue,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surface3,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.softBlue,
            onSecondary = palette.onPrimary,
            background = palette.surface0,
            onBackground = palette.textPrimary,
            surface = palette.surface1,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surface2,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.outlineSecondary,
            outlineVariant = palette.outlinePrimary,
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = palette.errorSurface,
            onErrorContainer = Color(0xFF991B1B)
        )
    } else {
        darkColorScheme(
            primary = palette.stageBlue,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.softBlue,
            onPrimaryContainer = palette.onPrimary,
            secondary = palette.softBlue,
            onSecondary = palette.onPrimary,
            background = palette.surface0,
            onBackground = palette.textPrimary,
            surface = palette.surface1,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surface2,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.outlineSecondary,
            outlineVariant = palette.outlinePrimary,
            error = ErrorRed,
            onError = Color.White,
            errorContainer = palette.errorSurface,
            onErrorContainer = ErrorRed
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * fontScale.scale
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalMidoPalette provides palette,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MidoTypography,
            shapes = MidoShapes,
            content = content
        )
    }
}
