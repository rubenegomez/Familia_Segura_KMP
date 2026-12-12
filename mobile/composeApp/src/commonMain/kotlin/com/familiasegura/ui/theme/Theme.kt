package com.familiasegura.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalAccessibleMode = staticCompositionLocalOf { false }

private val FamiliaLightColors = lightColorScheme(
    primary = Color(0xFF1B5E20),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0A2E0D),
    secondary = Color(0xFF00695C),
    onSecondary = Color.White,
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFFCDD2),
    onErrorContainer = Color(0xFF4E0002),
    background = Color(0xFFF7F9F7),
    surface = Color.White,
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
            typography = typography,
            content = content,
        )
    }
}
