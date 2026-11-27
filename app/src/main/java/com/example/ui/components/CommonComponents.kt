package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.economy.EconomyConfig
import com.example.core.geo.TerritoryTier
import com.example.core.i18n.LocalStrings
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber

@Composable
fun WorldlotCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    accentColor: Color? = null,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val tint = accentColor ?: if (highlighted) CyanAccent else ElectricBlue
    val bgBrush = if (highlighted || accentColor != null) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF1F386C).copy(alpha = 0.96f),
                Color(0xFF16274E).copy(alpha = 0.98f),
                tint.copy(alpha = if (highlighted) 0.18f else 0.10f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF192D58),
                Color(0xFF122143)
            )
        )
    }
    val effectiveBorder = if (highlighted) {
        Brush.linearGradient(
            colors = listOf(
                tint.copy(alpha = 0.85f),
                ElectricBlue.copy(alpha = 0.55f),
                VioletAccent.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                (accentColor ?: borderColor).copy(alpha = 0.72f),
                borderColor.copy(alpha = 0.40f)
            )
        )
    }

    Surface(
        modifier = modifier
            .shadow(
                elevation = if (highlighted) 10.dp else 4.dp,
                shape = cardShape,
                ambientColor = tint.copy(alpha = 0.25f),
                spotColor = tint.copy(alpha = 0.25f)
            )
            .clip(cardShape)
            .border(width = if (highlighted) 1.4.dp else 1.dp, brush = effectiveBorder, shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .background(bgBrush)
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun WAmountText(
    amountW: Double,
    modifier: Modifier = Modifier,
    color: Color = WarningAmber,
    large: Boolean = false
) {
    Text(
        text = EconomyConfig.formatW(amountW),
        modifier = modifier,
        style = if (large) {
            MaterialTheme.typography.headlineLarge.copy(fontFamily = GameNumericFontFamily)
        } else {
            MaterialTheme.typography.titleMedium.copy(fontFamily = GameNumericFontFamily)
        },
        fontWeight = FontWeight.Bold,
        color = color
    )
}

@Composable
fun GameSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = CyanAccent,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accentColor, ElectricBlue)
                        )
                    )
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun CivilizationBadge(
    level: Int,
    colorHex: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val lvlColor = EconomyConfig.parseColor(colorHex)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = lvlColor.copy(alpha = 0.20f),
        border = BorderStroke(1.dp, lvlColor.copy(alpha = 0.78f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(lvlColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Lv.$level • $label",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun TerritoryTierBadge(
    tier: TerritoryTier,
    tierLabel: String,
    multiplier: Double,
    modifier: Modifier = Modifier
) {
    val accent = when (tier) {
        TerritoryTier.METROPOLIS -> WarningAmber
        TerritoryTier.URBAN_CENTER -> VioletAccent
        TerritoryTier.TOWN -> SuccessGreen
        TerritoryTier.RURAL -> Color(0xFF9CCC65)
        TerritoryTier.NATURAL -> CyanAccent
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.20f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.LocationCity,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$tierLabel • ${String.format(java.util.Locale.US, "%.2fx", multiplier)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun LoadingStateView(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WorldlotGlobeMark(size = 64.dp)
            Spacer(modifier = Modifier.height(18.dp))
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.secondary,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        WorldlotCard(
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = strings.errorPrefix,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRetry,
                    modifier = Modifier.testTag("retry_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.retry)
                }
            }
        }
    }
}
