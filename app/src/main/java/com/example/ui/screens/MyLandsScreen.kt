package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.i18n.LocalStrings
import com.example.data.model.Parcel
import com.example.ui.components.CivilizationBadge
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState

@Composable
fun MyLandsScreen(
    uiState: WorldlotUiState,
    onOpenWorldMap: () -> Unit,
    onFocusOnMap: (String) -> Unit,
    onOpenCivilizationDetail: (String) -> Unit,
    onClaimPassiveIncome: () -> Unit,
    onCreateListing: (String, Double) -> Unit
) {
    val strings = LocalStrings.current
    var listingTargetParcel by remember { mutableStateOf<Parcel?>(null) }
    var askingPriceInput by remember { mutableStateOf("") }

    val nowMs = System.currentTimeMillis()
    val estimatedAccrued = uiState.ownedParcels.sumOf { parcel ->
        val lastMs = (parcel.lastIncomeCalculatedAt ?: parcel.createdAt)?.toDate()?.time ?: nowMs
        val elapsedHours = ((nowMs - lastMs).coerceIn(0L, 720L * 3_600_000L)) / 3_600_000.0
        elapsedHours * parcel.hourlyIncomeW
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                WorldlotCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = true,
                    accentColor = SuccessGreen
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.totalPassiveIncomeHr,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(
                                amountW = uiState.totalHourlyIncomeW,
                                color = SuccessGreen,
                                large = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = strings.estimatedOfflineAccrued,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(amountW = estimatedAccrued, color = WarningAmber)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onClaimPassiveIncome,
                        enabled = uiState.ownedParcels.isNotEmpty() && !uiState.isActionRunning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SuccessGreen,
                            contentColor = Color(0xFF061326)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("claim_passive_income_button")
                    ) {
                        Icon(Icons.Outlined.HourglassTop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.claimPassiveIncome, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (uiState.ownedParcels.isEmpty()) {
                item {
                    WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = CyanAccent) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Landscape,
                                contentDescription = strings.noParcelsOwnedTitle,
                                tint = CyanAccent,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.noParcelsOwnedTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.noParcelsOwnedBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onOpenWorldMap,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("empty_lands_map_button")
                            ) {
                                Icon(Icons.Outlined.Explore, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.goToWorldMap)
                            }
                        }
                    }
                }
            } else {
                items(uiState.ownedParcels, key = { it.parcelId }) { parcel ->
                    val lvlConfig = uiState.civilizationLevels
                        .firstOrNull { it.level == parcel.civilizationLevel }
                        ?: EconomyConfig.defaultCivilizationLevels.first()
                    val lvlName = EconomyConfig.levelName(lvlConfig, uiState.activeLanguage)
                    val lvlColor = EconomyConfig.parseColor(lvlConfig.colorHex)

                    WorldlotCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = lvlColor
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
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = GeoMath.formatArea(parcel.areaSqMeters, uiState.activeLanguage),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = GameNumericFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (parcel.listedForSale) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = WarningAmber.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = strings.listedOnMarketTag,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = WarningAmber
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            FilledTonalIconButton(
                                onClick = { onFocusOnMap(parcel.parcelId) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = CyanAccent.copy(alpha = 0.18f),
                                    contentColor = CyanAccent
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("parcel_focus_map_button_${parcel.parcelId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = strings.viewOnMapButton
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        CivilizationBadge(
                            level = parcel.civilizationLevel.toInt(),
                            colorHex = lvlConfig.colorHex,
                            label = lvlName
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = strings.currentIncomeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                WAmountText(amountW = parcel.hourlyIncomeW, color = SuccessGreen)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = strings.currentValueLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                WAmountText(amountW = parcel.currentGameValueW, color = WarningAmber)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onOpenCivilizationDetail(parcel.parcelId) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VioletAccent,
                                    contentColor = Color(0xFF0A1026)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("parcel_civilization_button_${parcel.parcelId}")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.civilizationDetailTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!parcel.listedForSale) {
                                OutlinedButton(
                                    onClick = {
                                        listingTargetParcel = parcel
                                        askingPriceInput = parcel.currentGameValueW.toInt().toString()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.2.dp, WarningAmber),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("parcel_list_sale_button_${parcel.parcelId}")
                                ) {
                                    Icon(Icons.Outlined.Sell, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.listForSaleButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    listingTargetParcel?.let { parcel ->
        AlertDialog(
            onDismissRequest = { listingTargetParcel = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.listForSaleButton) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(parcel.locationName, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = askingPriceInput,
                        onValueChange = { askingPriceInput = it },
                        label = { Text(strings.enterAskingPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.testTag("listing_price_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val price = askingPriceInput.toDoubleOrNull()
                        if (price != null && price > 0) {
                            onCreateListing(parcel.parcelId, price)
                            listingTargetParcel = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_listing_button")
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { listingTargetParcel = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
