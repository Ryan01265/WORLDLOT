package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.economy.EconomyConfig
import com.example.core.i18n.LocalStrings
import com.example.data.model.TransactionType
import com.example.ui.components.GameSectionHeader
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: WorldlotUiState,
    onNavigateMap: () -> Unit,
    onNavigateMyLands: () -> Unit,
    onNavigateMarketplace: () -> Unit,
    onNavigateWallet: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val strings = LocalStrings.current
    val dateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
    val username = uiState.userProfile?.username ?: "Player"
    val avatarUrl = uiState.userProfile?.avatarUrl.orEmpty()
    val playerRank = uiState.playerDirectory.indexOfFirst { it.uid == uiState.userProfile?.uid }
        .takeIf { it >= 0 }?.plus(1)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Empire Commander Hero Card
            item {
                WorldlotCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = VioletAccent,
                    highlighted = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(CyanAccent.copy(alpha = 0.3f), ElectricBlue.copy(alpha = 0.25f))
                                        )
                                    )
                                    .padding(2.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = avatarUrl,
                                            contentDescription = username,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Person,
                                                contentDescription = username,
                                                tint = CyanAccent,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = strings.welcomeBack,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = username,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (playerRank != null) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.EmojiEvents,
                                            contentDescription = null,
                                            tint = WarningAmber,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${strings.empireRankLabel} #$playerRank",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WarningAmber
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = onReplayOnboarding,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_onboarding_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = strings.replayOnboarding,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Empire Metrics Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("home_balance_card")
                                .clickable { onNavigateWallet() },
                            icon = Icons.Outlined.AccountBalanceWallet,
                            label = strings.balanceLabel,
                            value = EconomyConfig.formatW(uiState.balanceW),
                            accent = WarningAmber
                        )
                        MetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_parcels_card")
                                .clickable { onNavigateMyLands() },
                            icon = Icons.Outlined.Landscape,
                            label = strings.ownedParcelsLabel,
                            value = uiState.ownedParcels.size.toString(),
                            accent = CyanAccent
                        )
                        MetricTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.TrendingUp,
                            label = strings.hourlyIncomeLabel,
                            value = "+${EconomyConfig.formatW(uiState.totalHourlyIncomeW)}",
                            accent = SuccessGreen
                        )
                    }
                }
            }

            // Quick Actions
            item {
                GameSectionHeader(title = strings.quickActionsTitle, accentColor = WarningAmber)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNavigateMap,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("quick_world_map_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.openWorldMap,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onNavigateMyLands,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("quick_my_lands_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF176B58),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Outlined.Landscape, contentDescription = null, modifier = Modifier.size(20.dp), tint = SuccessGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.viewMyLands, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onNavigateMarketplace,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, WarningAmber.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("quick_marketplace_button")
                ) {
                    Icon(Icons.Outlined.Storefront, contentDescription = null, modifier = Modifier.size(18.dp), tint = WarningAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.exploreMarketplace, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp), tint = WarningAmber)
                }
            }

            // Recent Activity
            item {
                GameSectionHeader(
                    title = strings.recentTransactionsTitle,
                    accentColor = SuccessGreen,
                    trailing = {
                        TextButton(onClick = onNavigateWallet) {
                            Text(strings.viewAll, color = CyanAccent)
                        }
                    }
                )
            }

            if (uiState.transactions.isEmpty()) {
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
                items(uiState.transactions.take(4), key = { it.transactionId }) { tx ->
                    val (txIcon, txAccent) = when (tx.parsedType) {
                        TransactionType.PARCEL_PURCHASE -> Icons.Outlined.ShoppingCart to ElectricBlue
                        TransactionType.PARCEL_SALE -> Icons.Outlined.Sell to SuccessGreen
                        TransactionType.UPGRADE_EXPENSE -> Icons.Outlined.AutoAwesome to WarningAmber
                        TransactionType.PASSIVE_INCOME -> Icons.Outlined.TrendingUp to SuccessGreen
                        else -> Icons.Outlined.AccountBalanceWallet to CyanAccent
                    }
                    WorldlotCard(modifier = Modifier.fillMaxWidth()) {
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
                                    modifier = Modifier.size(38.dp)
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
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tx.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "--",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            WAmountText(
                                amountW = tx.amountW,
                                color = if (tx.amountW >= 0) SuccessGreen else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Recent Notifications
            item {
                GameSectionHeader(
                    title = strings.recentNotificationsTitle,
                    trailing = {
                        TextButton(onClick = onNavigateNotifications) {
                            Text(strings.viewAll, color = CyanAccent)
                        }
                    }
                )
            }

            if (uiState.notifications.isEmpty()) {
                item {
                    WorldlotCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = strings.noNotificationsYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(uiState.notifications.take(3), key = { it.notificationId }) { notif ->
                    WorldlotCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateNotifications() },
                        borderColor = if (!notif.read) CyanAccent else MaterialTheme.colorScheme.outline
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = (if (!notif.read) CyanAccent else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.15f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = null,
                                        tint = if (!notif.read) CyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = notif.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = notif.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = strings.virtualDisclaimerShort,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.50f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = GameNumericFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
