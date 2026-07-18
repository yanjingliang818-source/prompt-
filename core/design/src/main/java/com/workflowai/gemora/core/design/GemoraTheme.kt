package com.workflowai.gemora.core.design

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.workflowai.gemora.core.model.ThemeMode

val GemoraLavender = Color(0xFF8A83DA)
val GemoraMist = Color(0xFFC7C2CE)
val GemoraInk = Color(0xFF17151D)
val GemoraCanvas = Color(0xFFFAF9FC)
val GemoraDarkCanvas = Color(0xFF111016)

/**
 * Fixed visual contract for model-authored scene and tail-status panels.
 *
 * AI output may provide content and semantic theme hints, but it cannot mutate
 * these structural values. Keeping the contract here also prevents one message
 * from leaking its visual style into another message.
 */
object GemoraDynamicUiTokens {
    val sceneSurface: Color = Color(0xFFFFFDFD)
    val sceneInk: Color = Color(0xFF2E2930)
    val sceneLabel: Color = Color(0xFF352F38)
    val sceneCorner: Dp = 13.dp
    val scenePadding: Dp = 15.dp

    val tailSurface: Color = Color(0xFFFFFBF7)
    val tailOuterBorder: Color = Color(0xFFE0B62E)
    val tailInnerBorder: Color = Color(0xFFF19AB8)
    val tailTitle: Color = Color(0xFFD91F68)
    val tailArrow: Color = Color(0xFFE78EAE)
    val tailDivider: Color = Color(0xFFEAB8CA)
    val tailInk: Color = Color(0xFF5B342D)
    val tailMutedInk: Color = Color(0xFF75544C)
    val tailOuterCorner: Dp = 18.dp
    val tailInnerCorner: Dp = 14.dp
    val tailOuterBorderWidth: Dp = 2.dp
    val tailInnerBorderWidth: Dp = 1.25.dp
    val tailFrameGap: Dp = 7.dp
    val tailHorizontalPadding: Dp = 15.dp
    val tailVerticalPadding: Dp = 12.dp

    val panelTitleSize: TextUnit = 18.sp
    val sectionTitleSize: TextUnit = 15.5.sp
    val fieldTextSize: TextUnit = 14.5.sp
    val fieldLineHeight: TextUnit = 21.sp
    val secondaryTextSize: TextUnit = 13.5.sp
}

@Immutable
data class GemoraExtraColors(
    val brandStart: Color,
    val brandEnd: Color,
    val subtleBrand: Color,
    val assistantBubble: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    val memory: Color,
    val role: Color,
    val world: Color,
    val panelSurface: Color,
    val panelText: Color,
)

private val LightExtraColors = GemoraExtraColors(
    brandStart = GemoraMist,
    brandEnd = GemoraLavender,
    subtleBrand = Color(0xFFEDEAF8),
    assistantBubble = Color(0xFFF1EFF5),
    userBubble = Color(0xFF8A83DA),
    onUserBubble = Color.White,
    memory = Color(0xFF17B9E6),
    role = Color(0xFF2ABD66),
    world = Color(0xFF8B7CE8),
    panelSurface = Color(0xFF172030),
    panelText = Color(0xFFF3F7FF),
)

private val DarkExtraColors = LightExtraColors.copy(
    subtleBrand = Color(0xFF2B273C),
    assistantBubble = Color(0xFF24212C),
    userBubble = Color(0xFF938CE4),
    panelSurface = Color(0xFF121927),
)

private val LocalGemoraExtraColors = staticCompositionLocalOf { LightExtraColors }

object GemoraTheme {
    val extraColors: GemoraExtraColors
        @Composable get() = LocalGemoraExtraColors.current

    val brandBrush: Brush
        @Composable get() = Brush.linearGradient(
            listOf(extraColors.brandStart, extraColors.brandEnd),
        )
}

private val LightScheme = lightColorScheme(
    primary = GemoraLavender,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E3F7),
    onPrimaryContainer = Color(0xFF292440),
    secondary = Color(0xFF676170),
    onSecondary = Color.White,
    background = GemoraCanvas,
    onBackground = GemoraInk,
    surface = Color.White,
    onSurface = GemoraInk,
    surfaceVariant = Color(0xFFF0EEF3),
    onSurfaceVariant = Color(0xFF55515D),
    outline = Color(0xFFD1CDD7),
    outlineVariant = Color(0xFFE4E0E8),
    error = Color(0xFFB3261E),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFB9B2FF),
    onPrimary = Color(0xFF292353),
    primaryContainer = Color(0xFF403A6C),
    onPrimaryContainer = Color(0xFFE6E0FF),
    secondary = Color(0xFFCBC3D1),
    onSecondary = Color(0xFF332E38),
    background = GemoraDarkCanvas,
    onBackground = Color(0xFFECE9F0),
    surface = Color(0xFF19171E),
    onSurface = Color(0xFFECE9F0),
    surfaceVariant = Color(0xFF29262F),
    onSurfaceVariant = Color(0xFFCAC5CF),
    outline = Color(0xFF77727D),
    outlineVariant = Color(0xFF3E3A43),
    error = Color(0xFFFFB4AB),
)

private val GemoraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

@Composable
fun GemoraTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalGemoraExtraColors provides if (dark) DarkExtraColors else LightExtraColors) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = GemoraTypography,
            content = content,
        )
    }
}
