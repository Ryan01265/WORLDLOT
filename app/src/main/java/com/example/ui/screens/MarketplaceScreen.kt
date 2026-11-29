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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.i18n.LocalStrings
import com.example.data.model.MarketplaceListing
import com.example.ui.components.CivilizationBadge
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState

private enum class MarketSort {
    PRICE_ASC,
    INCOME_DESC,
    LEVEL_DESC
}

@Composable
fun MarketplaceScreen(
    uiState: WorldlotUiState,
    currentUserId: String,
    onBuyNow: (String) -> Unit,
    onCancelListing: (String) -> Unit,
    onFocusOnMap: (String) -> Unit,
    onRefreshBots: () -> Unit = {}
) {
    val strings = LocalStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSort by remember { mutableStateOf(MarketSort.PRICE_ASC) }
    var buyTargetListing by remember { mutableStateOf<MarketplaceListing?>(null) }

    val allActiveListings = remember(uiState.listings, searchQuery, activeSort) {
        val q = searchQuery.trim().lowercase()
        val filtered = uiState.listings
            .filter { it.status == "ACTIVE" }
            .filter { listing ->
                q.isEmpty() ||
                    listing.locationName.lowercase().contains(q) ||
                    listing.sellerUsername.lowercase().contains(q)
            }
        when (activeSort) {
            MarketSort.PRICE_ASC -> filtered.sortedBy { it.askingPriceW }
            MarketSort.INCOME_DESC -> filtered.sortedByDescending { it.hourlyIncomeW }
            MarketSort.LEVEL_DESC -> filtered.sortedByDescending { it.civilizationLevel }
        }
    }

    val myActiveListings = remember(uiState.listings, searchQuery, activeSort, currentUserId) {
        val q = searchQuery.trim().lowercase()
        val filtered = uiState.listings
            .filter { it.sellerId == currentUserId && it.status == "ACTIVE" }
            .filter { listing ->
                q.isEmpty() || listing.locationName.lowercase().contains(q)
            }
        when (activeSort) {
            MarketSort.PRICE_ASC -> filtered.sortedBy { it.askingPriceW }
            MarketSort.INCOME_DESC -> filtered.sortedByDescending { it.hourlyIncomeW }
            MarketSort.LEVEL_DESC -> filtered.sortedByDescending { it.civilizationLevel }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = CyanAccent,
            modifier = Modifier.widthIn(max = 820.dp)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("market_tab_browse"),
                text = { Text("${strings.tabBrowse} (${allActiveListings.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("market_tab_my_listings"),
                text = { Text("${strings.tabMyListings} (${myActiveListings.size})") }
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.marketSearchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CyanAccent) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("market_search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = activeSort == MarketSort.PRICE_ASC,
                        onClick = { activeSort = MarketSort.PRICE_ASC },
                        label = { Text("${strings.sortByPrice} ↑") },
                        modifier = Modifier.testTag("market_sort_price"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WarningAmber.copy(alpha = 0.24f),
                            selectedLabelColor = WarningAmber
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activeSort == MarketSort.INCOME_DESC,
                        onClick = { activeSort = MarketSort.INCOME_DESC },
                        label = { Text("${strings.sortByIncome} ↓") },
                        modifier = Modifier.testTag("market_sort_income"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SuccessGreen.copy(alpha = 0.24f),
                            selectedLabelColor = SuccessGreen
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activeSort == MarketSort.LEVEL_DESC,
                        onClick = { activeSort = MarketSort.LEVEL_DESC },
                        label = { Text("${strings.sortByLevel} ↓") },
                        modifier = Modifier.testTag("market_sort_level"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletAccent.copy(alpha = 0.24f),
                            selectedLabelColor = VioletAccent
                        )
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val displayed = if (selectedTab == 0) allActiveListings else myActiveListings

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (displayed.isEmpty()) {
                    item {
                        WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = CyanAccent) {
                            Text(
                                text = strings.noListingsAvailable,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (selectedTab == 0 && searchQuery.isBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onRefreshBots,
                                    enabled = !uiState.isActionRunning,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("market_refresh_bots_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.refreshMarketplaceAndBots)
                                }
                            }
                        }
                    }
                } else {
                    items(displayed, key = { it.listingId }) { listing ->
                        ListingCard(
                            listing = listing,
                            uiState = uiState,
                            isOwn = listing.sellerId == currentUserId,
                            onBuyNow = { buyTargetListing = listing },
                            onCancel = { onCancelListing(listing.listingId) },
                            onFocusOnMap = { onFocusOnMap(listing.parcelId) }
                        )
                    }
                }
            }
        }
    }

    buyTargetListing?.let { listing ->
        val balanceAfter = (uiState.balanceW - listing.askingPriceW).coerceAtLeast(0.0)
        AlertDialog(
            onDismissRequest = { buyTargetListing = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.confirmBuyNowTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(listing.locationName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(strings.confirmBuyNowMessage, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${strings.askingPriceLabel}: ${EconomyConfig.formatW(listing.askingPriceW)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = WarningAmber
                    )
                    Text(
                        text = "${strings.balanceAfterPurchaseLabel}: ${EconomyConfig.formatW(balanceAfter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessGreen
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBuyNow(listing.listingId)
                        buyTargetListing = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SuccessGreen,
                        contentColor = Color(0xFF061326)
                    ),
                    modifier = Modifier.testTag("confirm_buy_now_button")
                ) {
                    Text(strings.buyNowButton, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { buyTargetListing = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun ListingCard(
    listing: MarketplaceListing,
    uiState: WorldlotUiState,
    isOwn: Boolean,
    onBuyNow: () -> Unit,
    onCancel: () -> Unit,
    onFocusOnMap: () -> Unit
) {
    val strings = LocalStrings.current
    val lvlCfg = uiState.civilizationLevels
        .firstOrNull { it.level == listing.civilizationLevel }
        ?: EconomyConfig.defaultCivilizationLevels.first()
    val lvlColor = EconomyConfig.parseColor(lvlCfg.colorHex)
    val canAfford = uiState.balanceW >= listing.askingPriceW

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
                    text = listing.locationName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.sellerLabel}: ${listing.sellerUsername}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalIconButton(
                onClick = onFocusOnMap,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = CyanAccent.copy(alpha = 0.18f),
                    contentColor = CyanAccent
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("market_focus_map_${listing.listingId}")
            ) {
                Icon(Icons.Outlined.MyLocation, contentDescription = strings.viewOnMapButton)
            }
            Spacer(modifier = Modifier.width(8.dp))
            WAmountText(amountW = listing.askingPriceW, color = WarningAmber)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CivilizationBadge(
                level = listing.civilizationLevel.toInt(),
                colorHex = lvlCfg.colorHex,
                label = EconomyConfig.levelName(lvlCfg, uiState.activeLanguage)
            )
            Text(
                text = GeoMath.formatArea(listing.areaSqMeters, uiState.activeLanguage),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = GameNumericFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${strings.currentIncomeLabel}: +${EconomyConfig.formatW(listing.hourlyIncomeW)}/h",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = SuccessGreen
        )

        if (!isOwn && !canAfford) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.insufficientBalanceError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (isOwn) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !uiState.isActionRunning,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, CoralAccent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cancel_listing_button_${listing.listingId}")
            ) {
                Text(strings.cancelListingButton, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = onBuyNow,
                enabled = canAfford && !uiState.isActionRunning,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SuccessGreen,
                    contentColor = Color(0xFF061326)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("buy_now_button_${listing.listingId}")
            ) {
                Icon(Icons.Outlined.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${strings.buyNowButton} • ${EconomyConfig.formatW(listing.askingPriceW)}",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
