package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class MidoPalette(
    val stageBlue: Color,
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
    val errorBorder: Color
)

val LocalMidoPalette = staticCompositionLocalOf {
    MidoPalette(
        stageBlue = BrandBlue,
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
        errorBorder = ErrorBorder
    )
}

private val DarkMidoColorScheme = darkColorScheme(
    primary = BrandBlue,
    onPrimary = NavyText,
    primaryContainer = SoftBlue,
    onPrimaryContainer = NavyText,
    secondary = SoftBlue,
    onSecondary = NavyText,
    background = NavySurface0,
    onBackground = TextPrimary,
    surface = NavySurface1,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface2,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSecondary,
    outlineVariant = OutlinePrimary,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorSurface,
    onErrorContainer = ErrorRed
)

private val MidoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun MidoTheme(
    content: @Composable () -> Unit
) {
    val palette = MidoPalette(
        stageBlue = BrandBlue,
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
        errorBorder = ErrorBorder
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalMidoPalette provides palette
    ) {
        MaterialTheme(
            colorScheme = DarkMidoColorScheme,
            typography = MidoTypography,
            shapes = MidoShapes,
            content = content
        )
    }
}
