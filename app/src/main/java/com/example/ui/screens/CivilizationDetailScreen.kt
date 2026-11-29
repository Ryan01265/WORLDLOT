package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.economy.EconomyConfig
import com.example.core.geo.DynamicGeoPricing
import com.example.core.i18n.LocalStrings
import com.example.ui.components.CivilizationBadge
import com.example.ui.components.GameSectionHeader
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.WorldlotUiState

@Composable
fun CivilizationDetailScreen(
    parcelId: String,
    uiState: WorldlotUiState,
    onBack: () -> Unit,
    onUpgradeParcel: (String) -> Unit
) {
    val strings = LocalStrings.current
    val parcel = uiState.allParcels.firstOrNull { it.parcelId == parcelId }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("civ_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.civilizationDetailTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (parcel != null) {
                val currentCfg = uiState.civilizationLevels
                    .firstOrNull { it.level == parcel.civilizationLevel }
                    ?: EconomyConfig.defaultCivilizationLevels.first()
                val nextCfg = uiState.civilizationLevels
                    .firstOrNull { it.level == parcel.civilizationLevel + 1 }
                val levelColor = EconomyConfig.parseColor(currentCfg.colorHex)
                val parcelZoneEval = DynamicGeoPricing.evaluate(
                    geometry = parcel.toGeometry(),
                    basePricePerKm2W = uiState.baseReferencePriceW,
                    standardAreaSqM = uiState.standardParcelAreaSqM,
                    geoZones = uiState.geoZones,
                    fallbackLocationName = parcel.locationName,
                    baseHourlyIncomeW = currentCfg.hourlyIncomeW
                )
                val isUnmigratedFlat = kotlin.math.abs(parcel.hourlyIncomeW - currentCfg.hourlyIncomeW) < 0.01 &&
                    kotlin.math.abs(parcelZoneEval.hourlyIncomeW - currentCfg.hourlyIncomeW) > 0.01
                val effectiveCurrentIncomeW = if (isUnmigratedFlat) parcelZoneEval.hourlyIncomeW else parcel.hourlyIncomeW

                item {
                    WorldlotCard(
                        modifier = Modifier.fillMaxWidth(),
                        highlighted = true,
                        borderColor = levelColor
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = parcel.locationName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                CivilizationBadge(
                                    level = currentCfg.level.toInt(),
                                    colorHex = currentCfg.colorHex,
                                    label = EconomyConfig.levelName(currentCfg, uiState.activeLanguage)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = levelColor.copy(alpha = 0.2f),
                                border = BorderStroke(2.dp, levelColor),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${currentCfg.level}",
                                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = GameNumericFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = levelColor
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { (currentCfg.level.toFloat() / 20f).coerceIn(0.05f, 1f) },
                            color = levelColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${strings.currentLevelLabel}: ${currentCfg.level} / 20",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(strings.currentIncomeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                WAmountText(amountW = effectiveCurrentIncomeW, color = SuccessGreen)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.currentValueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                WAmountText(amountW = parcel.currentGameValueW)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        if (nextCfg != null) {
                            val projectedNextIncomeW = DynamicGeoPricing.resolveUpgradeIncomeW(
                                geometry = parcel.toGeometry(),
                                areaSqMeters = parcel.areaSqMeters,
                                currentHourlyIncomeW = effectiveCurrentIncomeW,
                                currentLevelBaseIncomeW = currentCfg.hourlyIncomeW,
                                nextLevelBaseIncomeW = nextCfg.hourlyIncomeW,
                                geoZones = uiState.geoZones,
                                standardAreaSqM = uiState.standardParcelAreaSqM
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(strings.nextLevelLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "Lv.${nextCfg.level} • ${EconomyConfig.levelName(nextCfg, uiState.activeLanguage)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${strings.nextIncomeLabel}: +${EconomyConfig.formatW(projectedNextIncomeW)}/h",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SuccessGreen
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(strings.upgradeCostLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        WAmountText(amountW = nextCfg.upgradeCostW)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { onUpgradeParcel(parcel.parcelId) },
                                shape = RoundedCornerShape(14.dp),
                                enabled = uiState.balanceW >= nextCfg.upgradeCostW && !uiState.isActionRunning,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("upgrade_civilization_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.upgradeCivilizationButton)
                            }
                        } else {
                            Text(
                                text = strings.maxLevelReached,
                                style = MaterialTheme.typography.titleMedium,
                                color = CyanAccent
                            )
                        }
                    }
                }
            }

            item {
                GameSectionHeader(title = strings.all20LevelsTitle)
            }

            items(uiState.civilizationLevels, key = { it.level }) { lvl ->
                val isCurrent = parcel?.civilizationLevel == lvl.level
                val lvlColor = EconomyConfig.parseColor(lvl.colorHex)
                val parcelCurrentCfg = parcel?.let { p ->
                    uiState.civilizationLevels.firstOrNull { it.level == p.civilizationLevel }
                }
                val displayedIncomeW = if (parcel != null && parcelCurrentCfg != null) {
                    val parcelEval = DynamicGeoPricing.evaluate(
                        geometry = parcel.toGeometry(),
                        basePricePerKm2W = uiState.baseReferencePriceW,
                        standardAreaSqM = uiState.standardParcelAreaSqM,
                        geoZones = uiState.geoZones,
                        fallbackLocationName = parcel.locationName,
                        baseHourlyIncomeW = parcelCurrentCfg.hourlyIncomeW
                    )
                    val zoneIncomeForLevel = EconomyConfig.estimateParcelHourlyIncomeW(
                        areaSqMeters = parcel.areaSqMeters,
                        levelBaseIncomeW = lvl.hourlyIncomeW,
                        standardAreaSqMeters = uiState.standardParcelAreaSqM,
                        geoMultiplier = parcelEval.multiplier
                    )
                    val isUnmigratedFlat = kotlin.math.abs(parcel.hourlyIncomeW - parcelCurrentCfg.hourlyIncomeW) < 0.01 &&
                        kotlin.math.abs(parcelEval.hourlyIncomeW - parcelCurrentCfg.hourlyIncomeW) > 0.01
                    if (isUnmigratedFlat) {
                        zoneIncomeForLevel
                    } else {
                        val ratio = (parcel.hourlyIncomeW / parcelCurrentCfg.hourlyIncomeW.coerceAtLeast(0.1))
                            .coerceIn(0.60, 8.20)
                        kotlin.math.round((lvl.hourlyIncomeW * ratio) * 100.0) / 100.0
                    }
                } else {
                    lvl.hourlyIncomeW
                }
                WorldlotCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = isCurrent,
                    borderColor = if (isCurrent) lvlColor else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(lvlColor)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Lv.${lvl.level} • ${EconomyConfig.levelName(lvl, uiState.activeLanguage)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${strings.upgradeCostLabel}: ${EconomyConfig.formatW(lvl.upgradeCostW)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        WAmountText(amountW = displayedIncomeW, color = SuccessGreen)
                    }
                }
            }
        }
    }
}
