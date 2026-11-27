package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.LocalStrings

@Composable
fun WorldlotGlobeMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onBg = MaterialTheme.colorScheme.onBackground

    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension * 0.42f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        // Subtle outer glow ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.32f), Color.Transparent),
                center = center,
                radius = radius * 1.35f
            ),
            radius = radius * 1.35f,
            center = center
        )

        // Outer meridian ring
        drawCircle(
            brush = Brush.linearGradient(listOf(onBg, secondary, primary)),
            radius = radius,
            center = center,
            style = Stroke(width = this.size.minDimension * 0.065f)
        )

        // Equator
        drawLine(
            color = secondary.copy(alpha = 0.85f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = this.size.minDimension * 0.04f
        )

        // Longitude ellipse
        drawOval(
            color = onBg.copy(alpha = 0.85f),
            topLeft = Offset(center.x - radius * 0.48f, center.y - radius),
            size = Size(radius * 0.96f, radius * 2f),
            style = Stroke(width = this.size.minDimension * 0.04f)
        )

        // Upper & lower parallels
        drawLine(
            color = primary.copy(alpha = 0.7f),
            start = Offset(center.x - radius * 0.82f, center.y - radius * 0.48f),
            end = Offset(center.x + radius * 0.82f, center.y - radius * 0.48f),
            strokeWidth = this.size.minDimension * 0.03f
        )
        drawLine(
            color = primary.copy(alpha = 0.7f),
            start = Offset(center.x - radius * 0.82f, center.y + radius * 0.48f),
            end = Offset(center.x + radius * 0.82f, center.y + radius * 0.48f),
            strokeWidth = this.size.minDimension * 0.03f
        )
    }
}

@Composable
fun WorldlotBrandHeader(
    modifier: Modifier = Modifier,
    showSlogan: Boolean = true,
    compact: Boolean = false
) {
    val strings = LocalStrings.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        WorldlotGlobeMark(size = if (compact) 30.dp else 44.dp)
        Spacer(modifier = Modifier.width(if (compact) 10.dp else 14.dp))
        Column {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                        append("WORLD")
                    }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary)) {
                        append("LOT")
                    }
                },
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            if (showSlogan) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = strings.slogan,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}
