package com.familiasegura.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Emblema vectorial de Familia Segura: escudo esmeralda/marfil con techo de hogar y punto cálido.
 */
@Composable
fun BrandShieldLogo(
    size: Dp = 64.dp,
    inverted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val bgColor = if (inverted) Color.White else Color(0xFF0F6E56)
        val shieldColor = if (inverted) Color(0xFF0F6E56) else Color.White
        val accentMint = Color(0xFF34D399)
        val accentAmber = Color(0xFFF59E0B)

        // Base redondeada
        drawRoundRect(
            color = bgColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.24f, h * 0.24f),
        )

        // Escudo interior
        val shieldPath = Path().apply {
            moveTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.80f, h * 0.26f)
            lineTo(w * 0.80f, h * 0.52f)
            cubicTo(
                w * 0.80f,
                h * 0.72f,
                w * 0.62f,
                h * 0.83f,
                w * 0.5f,
                h * 0.88f,
            )
            cubicTo(
                w * 0.38f,
                h * 0.83f,
                w * 0.20f,
                h * 0.72f,
                w * 0.20f,
                h * 0.52f,
            )
            lineTo(w * 0.20f, h * 0.26f)
            close()
        }
        drawPath(path = shieldPath, color = shieldColor)

        // Techo de hogar dentro del escudo
        val roofColor = if (inverted) Color.White else Color(0xFF0F6E56)
        val roofPath = Path().apply {
            moveTo(w * 0.33f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.34f)
            lineTo(w * 0.67f, h * 0.50f)
        }
        drawPath(
            path = roofPath,
            color = roofColor,
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Punto de ubicación / corazón familiar
        drawCircle(
            color = accentMint,
            radius = w * 0.085f,
            center = Offset(w * 0.50f, h * 0.59f),
        )
        drawCircle(
            color = accentAmber,
            radius = w * 0.036f,
            center = Offset(w * 0.50f, h * 0.59f),
        )
    }
}
