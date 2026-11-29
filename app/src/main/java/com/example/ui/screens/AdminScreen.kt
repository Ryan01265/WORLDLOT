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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.bots.BotSimulation
import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.i18n.LocalStrings
import com.example.data.model.CivilizationLevelConfig
import com.example.data.model.GeoZoneConfig
import com.example.data.model.UserProfile
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState

@Composable
fun AdminScreen(
    uiState: WorldlotUiState,
    onBack: () -> Unit,
    onRefreshAdminData: () -> Unit,
    onSeedDefaultConfig: () -> Unit,
    onUpdateSetting: (String, String, String) -> Unit,
    onUpdateCivilizationLevel: (CivilizationLevelConfig) -> Unit,
    onAdjustUserWallet: (String, Double, String) -> Unit,
    onUpdateGeoZone: (GeoZoneConfig) -> Unit,
    onSeedBots: () -> Unit,
    onRunBotTurn: () -> Unit,
    onHardReset: () -> Unit
) {
    val strings = LocalStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var adjustTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var adjustDeltaText by remember { mutableStateOf("500") }
    var adjustReasonText by remember { mutableStateOf("") }
    var showHardResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isServerAdmin) {
        if (uiState.isServerAdmin) onRefreshAdminData()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.adminTitle, style = MaterialTheme.typography.headlineSmall)
        }

        if (!uiState.isServerAdmin) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                WorldlotCard(borderColor = MaterialTheme.colorScheme.error) {
                    Text(
                        text = strings.adminAccessDenied,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            return@Column
        }

        val tabs = listOf(
            strings.adminTabStats,
            strings.adminTabUsers,
            strings.adminTabParcels,
            strings.adminTabMarket,
            strings.adminTabTransactions,
            strings.adminTabCivilization,
            strings.adminTabEconomy,
            strings.adminTabGeo
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = CyanAccent,
            modifier = Modifier.widthIn(max = 900.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) }
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        val totalWorldIncome = uiState.allParcels.sumOf { it.hourlyIncomeW }
                        val activeListingsCount = uiState.listings.count { it.status == "ACTIVE" }
                        item {
                            WorldlotCard(
                                modifier = Modifier.fillMaxWidth(),
                                highlighted = true,
                                accentColor = CyanAccent
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminStatBox(
                                        label = strings.adminTabUsers,
                                        value = uiState.adminUsers.size.toString(),
                                        color = ElectricBlue,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminStatBox(
                                        label = strings.adminTotalSupplyLabel,
                                        value = uiState.allParcels.size.toString(),
                                        color = WarningAmber,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminStatBox(
                                        label = strings.adminWorldIncomeLabel,
                                        value = "${EconomyConfig.formatW(totalWorldIncome)}/h",
                                        color = SuccessGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminStatBox(
                                        label = strings.adminTabMarket,
                                        value = "$activeListingsCount / ${uiState.listings.size}",
                                        color = VioletAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onSeedDefaultConfig,
                                    enabled = !uiState.isActionRunning,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SuccessGreen,
                                        contentColor = Color(0xFF061326)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_seed_config_button")
                                ) {
                                    Text(strings.seedDefaultConfigButton, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        val activeBotsCount = uiState.playerDirectory.count { it.uid.startsWith("bot_") }
                        val botParcelsCount = uiState.allParcels.count { it.ownerId.startsWith("bot_") }
                        item {
                            WorldlotCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentColor = VioletAccent
                            ) {
                                Text(
                                    text = strings.adminBotsSectionTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.adminBotsSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminStatBox(
                                        label = strings.adminTabUsers,
                                        value = "$activeBotsCount / ${BotSimulation.bots.size}",
                                        color = VioletAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminStatBox(
                                        label = strings.adminTabParcels,
                                        value = botParcelsCount.toString(),
                                        color = CyanAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onSeedBots,
                                        enabled = !uiState.isActionRunning,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.2.dp, CyanAccent),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAccent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("admin_seed_bots_button")
                                    ) {
                                        Text(strings.adminSeedBotsButton, fontWeight = FontWeight.SemiBold)
                                    }
                                    Button(
                                        onClick = onRunBotTurn,
                                        enabled = !uiState.isActionRunning,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = VioletAccent,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("admin_run_bot_turn_button")
                                    ) {
                                        Text(strings.adminRunBotTurnButton, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        items(uiState.adminUsers, key = { it.uid }) { user ->
                            val playerStats = uiState.playerDirectory.firstOrNull { it.uid == user.uid }
                            WorldlotCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentColor = ElectricBlue
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "UID: ${user.uid}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = GameNumericFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${user.role} • ${user.preferredLanguage}" +
                                                if (playerStats != null) " • ${playerStats.ownedParcelsCount} terr. (+${EconomyConfig.formatW(playerStats.totalHourlyIncomeW)}/h)" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CyanAccent
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        adjustTargetUser = user
                                        adjustDeltaText = "500"
                                        adjustReasonText = ""
                                    },
                                    enabled = !uiState.isActionRunning,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, WarningAmber),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_adjust_wallet_${user.uid}")
                                ) {
                                    Text(strings.adminAdjustBalanceButton, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    2 -> {
                        items(uiState.allParcels, key = { it.parcelId }) { parcel ->
                            WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = VioletAccent) {
                                Text(parcel.locationName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Owner: ${parcel.ownerUsername} (${parcel.ownerId.take(8)})", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "Lv.${parcel.civilizationLevel} | ${GeoMath.formatArea(parcel.areaSqMeters, uiState.activeLanguage)} | ${EconomyConfig.formatW(parcel.currentGameValueW)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                    3 -> {
                        items(uiState.listings, key = { it.listingId }) { listing ->
                            WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = SuccessGreen) {
                                Text("${listing.locationName} (${listing.status})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Seller: ${listing.sellerUsername} | ${EconomyConfig.formatW(listing.askingPriceW)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                    4 -> {
                        items(uiState.adminTransactions, key = { it.transactionId }) { tx ->
                            WorldlotCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${tx.type}: ${EconomyConfig.formatW(tx.amountW)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (tx.amountW >= 0) SuccessGreen else MaterialTheme.colorScheme.error
                                )
                                Text("User: ${tx.userId} | ${tx.description}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    5 -> {
                        items(uiState.civilizationLevels, key = { it.level }) { lvl ->
                            var costText by remember(lvl.upgradeCostW) { mutableStateOf(lvl.upgradeCostW.toString()) }
                            var incomeText by remember(lvl.hourlyIncomeW) { mutableStateOf(lvl.hourlyIncomeW.toString()) }
                            val lvlColor = EconomyConfig.parseColor(lvl.colorHex)
                            WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = lvlColor) {
                                Text("Lv.${lvl.level} • ${lvl.nameIt} / ${lvl.nameEn} (${lvl.colorHex})", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = costText,
                                        onValueChange = { costText = it },
                                        label = { Text(strings.upgradeCostLabel) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = incomeText,
                                        onValueChange = { incomeText = it },
                                        label = { Text(strings.hourlyIncomeLabel) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        val c = costText.toDoubleOrNull() ?: lvl.upgradeCostW
                                        val i = incomeText.toDoubleOrNull() ?: lvl.hourlyIncomeW
                                        onUpdateCivilizationLevel(lvl.copy(upgradeCostW = c, hourlyIncomeW = i))
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.saveSettingButton)
                                }
                            }
                        }
                    }
                    6 -> {
                        items(uiState.gameSettings, key = { it.key }) { setting ->
                            var valueText by remember(setting.value) { mutableStateOf(setting.value) }
                            WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = WarningAmber) {
                                Text(setting.key, style = MaterialTheme.typography.titleSmall.copy(fontFamily = GameNumericFontFamily))
                                Text(setting.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = valueText,
                                    onValueChange = { valueText = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onUpdateSetting(setting.key, valueText, setting.description) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.saveSettingButton)
                                }
                            }
                        }
                    }
                    7 -> {
                        items(uiState.geoZones, key = { it.zoneId }) { zone ->
                            var pop by remember(zone.populationWeight) { mutableStateOf(zone.populationWeight.toString()) }
                            var econ by remember(zone.economicWeight) { mutableStateOf(zone.economicWeight.toString()) }
                            var access by remember(zone.accessibilityWeight) { mutableStateOf(zone.accessibilityWeight.toString()) }
                            var tour by remember(zone.tourismWeight) { mutableStateOf(zone.tourismWeight.toString()) }
                            var infra by remember(zone.infrastructureWeight) { mutableStateOf(zone.infrastructureWeight.toString()) }
                            var terrain by remember(zone.terrainWeight) { mutableStateOf(zone.terrainWeight.toString()) }

                            WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = CyanAccent) {
                                Text(zone.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(zone.sourceAttribution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = pop,
                                        onValueChange = { pop = it },
                                        label = { Text("Pop") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = econ,
                                        onValueChange = { econ = it },
                                        label = { Text("Econ") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = access,
                                        onValueChange = { access = it },
                                        label = { Text("Access") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = tour,
                                        onValueChange = { tour = it },
                                        label = { Text("Tour") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = infra,
                                        onValueChange = { infra = it },
                                        label = { Text("Infra") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = terrain,
                                        onValueChange = { terrain = it },
                                        label = { Text("Terrain") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        onUpdateGeoZone(
                                            zone.copy(
                                                populationWeight = pop.toDoubleOrNull() ?: zone.populationWeight,
                                                economicWeight = econ.toDoubleOrNull() ?: zone.economicWeight,
                                                accessibilityWeight = access.toDoubleOrNull() ?: zone.accessibilityWeight,
                                                tourismWeight = tour.toDoubleOrNull() ?: zone.tourismWeight,
                                                infrastructureWeight = infra.toDoubleOrNull() ?: zone.infrastructureWeight,
                                                terrainWeight = terrain.toDoubleOrNull() ?: zone.terrainWeight
                                            )
                                        )
                                    },
                                    enabled = !uiState.isActionRunning,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_save_geozone_${zone.zoneId}")
                                ) {
                                    Text(strings.adminSaveGeoZoneButton, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    adjustTargetUser?.let { user ->
        AlertDialog(
            onDismissRequest = { adjustTargetUser = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.adminAdjustBalanceTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(user.username, style = MaterialTheme.typography.titleSmall, color = CyanAccent)
                    OutlinedTextField(
                        value = adjustDeltaText,
                        onValueChange = { adjustDeltaText = it },
                        label = { Text(strings.adminAdjustDeltaLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.testTag("admin_adjust_delta_input")
                    )
                    OutlinedTextField(
                        value = adjustReasonText,
                        onValueChange = { adjustReasonText = it },
                        label = { Text(strings.adminAdjustReasonLabel) },
                        singleLine = true,
                        modifier = Modifier.testTag("admin_adjust_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = adjustDeltaText.replace(",", ".").toDoubleOrNull()
                        if (delta != null && delta != 0.0) {
                            onAdjustUserWallet(user.uid, delta, adjustReasonText)
                            adjustTargetUser = null
                        }
                    },
                    modifier = Modifier.testTag("admin_confirm_adjust_button")
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { adjustTargetUser = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showHardResetDialog) {
        AlertDialog(
            onDismissRequest = { showHardResetDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.adminHardResetDialogTitle) },
            text = { Text(strings.adminHardResetDialogBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showHardResetDialog = false
                        onHardReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_hard_reset_button")
                ) {
                    Text(strings.adminHardResetConfirm, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showHardResetDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun AdminStatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    WorldlotCard(modifier = modifier, accentColor = color) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = GameNumericFontFamily),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
