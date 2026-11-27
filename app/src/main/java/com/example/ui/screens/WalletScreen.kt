package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalStrings
import com.example.data.model.TransactionType
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState
import java.text.SimpleDateFormat
import java.util.Locale

private enum class WalletFilter {
    ALL, PURCHASES, SALES, UPGRADES, INCOME
}

@Composable
fun WalletScreen(uiState: WorldlotUiState) {
    val strings = LocalStrings.current
    var selectedFilter by remember { mutableStateOf(WalletFilter.ALL) }
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    val filtered = uiState.transactions.filter { tx ->
        when (selectedFilter) {
            WalletFilter.ALL -> true
            WalletFilter.PURCHASES -> tx.parsedType == TransactionType.PARCEL_PURCHASE
            WalletFilter.SALES -> tx.parsedType == TransactionType.PARCEL_SALE
            WalletFilter.UPGRADES -> tx.parsedType == TransactionType.UPGRADE_EXPENSE
            WalletFilter.INCOME -> tx.parsedType == TransactionType.PASSIVE_INCOME ||
                tx.parsedType == TransactionType.INITIAL_GRANT
        }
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
                    accentColor = WarningAmber
                ) {
                    Text(
                        text = strings.balanceLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    WAmountText(amountW = uiState.balanceW, color = WarningAmber, large = true)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.virtualDisclaimerShort,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = listOf(
                        WalletFilter.ALL to strings.filterAll,
                        WalletFilter.PURCHASES to strings.filterPurchases,
                        WalletFilter.SALES to strings.filterSales,
                        WalletFilter.UPGRADES to strings.filterUpgrades,
                        WalletFilter.INCOME to strings.filterIncome
                    )
                    items(chips) { (filter, label) ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(label) },
                            modifier = Modifier.testTag("wallet_filter_${filter.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                selectedLabelColor = CyanAccent
                            )
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    WorldlotCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = strings.noTransactionsYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filtered, key = { it.transactionId }) { tx ->
                    val (txIcon, txAccent) = when (tx.parsedType) {
                        TransactionType.PARCEL_PURCHASE -> Icons.Outlined.ShoppingCart to ElectricBlue
                        TransactionType.PARCEL_SALE -> Icons.Outlined.Sell to SuccessGreen
                        TransactionType.UPGRADE_EXPENSE -> Icons.Outlined.AutoAwesome to WarningAmber
                        TransactionType.PASSIVE_INCOME -> Icons.Outlined.TrendingUp to SuccessGreen
                        else -> Icons.Outlined.AccountBalanceWallet to CyanAccent
                    }
                    WorldlotCard(modifier = Modifier.fillMaxWidth(), accentColor = txAccent) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = txAccent.copy(alpha = 0.16f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = txIcon,
                                            contentDescription = null,
                                            tint = txAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = tx.description.ifBlank { tx.type },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = tx.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "--",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            WAmountText(
                                amountW = tx.amountW,
                                color = if (tx.amountW >= 0) SuccessGreen else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
