package com.familiasegura.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalAccessibleMode = staticCompositionLocalOf { false }

val EmeraldPrimary = Color(0xFF0F6E56)
val EmeraldDark = Color(0xFF0B5340)
val EmeraldLight = Color(0xFF14846A)
val WarmAmber = Color(0xFFD97706)
val SosCrimson = Color(0xFFC81E1E)

private val FamiliaLightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4F2E7),
    onPrimaryContainer = Color(0xFF063B2D),
    secondary = Color(0xFF1D5B79),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8ECF6),
    onSecondaryContainer = Color(0xFF0B2E40),
    tertiary = WarmAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = SosCrimson,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF13201C),
    surface = Color.White,
    onSurface = Color(0xFF13201C),
    surfaceVariant = Color(0xFFEAF0ED),
    onSurfaceVariant = Color(0xFF2E423B),
    outline = Color(0xFF6E827A),
)

@Composable
fun familiaTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedTextColor = Color(0xFF13201C),
    unfocusedTextColor = Color(0xFF13201C),
    focusedLabelColor = EmeraldPrimary,
    unfocusedLabelColor = Color(0xFF2E423B),
    focusedPlaceholderColor = Color(0xFF5A6E66),
    unfocusedPlaceholderColor = Color(0xFF5A6E66),
    focusedBorderColor = EmeraldPrimary,
    unfocusedBorderColor = Color(0xFF6E827A),
    cursorColor = EmeraldPrimary,
)

@Composable
fun familiaOnboardingTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White.copy(alpha = 0.14f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.White.copy(alpha = 0.95f),
    focusedPlaceholderColor = Color.White.copy(alpha = 0.80f),
    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.80f),
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.White.copy(alpha = 0.75f),
    cursorColor = Color.White,
)

private val FamiliaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun FamiliaSeguraTheme(
    accessibleMode: Boolean,
    content: @Composable () -> Unit,
) {
    val scale = if (accessibleMode) 1.3f else 1.0f
    val typography = Typography(
        headlineMedium = TextStyle(
            fontSize = (24 * scale).sp,
            fontWeight = FontWeight.Bold,
        ),
        titleLarge = TextStyle(
            fontSize = (20 * scale).sp,
            fontWeight = FontWeight.SemiBold,
        ),
        titleMedium = TextStyle(
            fontSize = (16 * scale).sp,
            fontWeight = FontWeight.Medium,
        ),
        bodyLarge = TextStyle(
            fontSize = (16 * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontSize = (14 * scale).sp,
        ),
        labelLarge = TextStyle(
            fontSize = (14 * scale).sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )

    CompositionLocalProvider(LocalAccessibleMode provides accessibleMode) {
        MaterialTheme(
            colorScheme = FamiliaLightColors,
            shapes = FamiliaShapes,
            typography = typography,
            content = content,
        )
    }
}
