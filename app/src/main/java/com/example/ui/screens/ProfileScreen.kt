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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.economy.EconomyConfig
import com.example.core.i18n.LocalStrings
import com.example.ui.components.GameSectionHeader
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ProfileScreen(
    uiState: WorldlotUiState,
    onUpdateUsername: (String, (Boolean) -> Unit) -> Unit,
    onRefreshBots: () -> Unit = {}
) {
    val strings = LocalStrings.current
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    var usernameInput by remember(uiState.userProfile?.username) {
        mutableStateOf(uiState.userProfile?.username ?: "")
    }
    var savedNotice by remember { mutableStateOf(false) }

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
                    highlighted = true
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.size(64.dp)
                        ) {
                            val avatar = uiState.userProfile?.avatarUrl.orEmpty()
                            if (avatar.isNotBlank()) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = usernameInput,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = usernameInput,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = uiState.userProfile?.username ?: "Player",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "${strings.memberSinceLabel}: ${uiState.userProfile?.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "--"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(strings.ownedParcelsLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = uiState.ownedParcels.size.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = GameNumericFontFamily)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(strings.hourlyIncomeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            WAmountText(amountW = uiState.totalHourlyIncomeW, color = SuccessGreen)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            usernameInput = it
                            savedNotice = false
                        },
                        label = { Text(strings.editUsernameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_username_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onUpdateUsername(usernameInput) { ok ->
                                savedNotice = ok
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_save_button")
                    ) {
                        Text(strings.saveProfile)
                    }
                    if (savedNotice) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.profileUpdated,
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessGreen
                        )
                    }
                }
            }

            item {
                GameSectionHeader(title = strings.publicRankingTitle)
            }

            if (uiState.playerDirectory.none { it.uid.startsWith("bot_") }) {
                item {
                    OutlinedButton(
                        onClick = onRefreshBots,
                        enabled = !uiState.isActionRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_refresh_bots_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.refreshMarketplaceAndBots)
                    }
                }
            }

            itemsIndexed(uiState.playerDirectory, key = { _, p -> p.uid }) { index, player ->
                val rankColor = when (index) {
                    0 -> WarningAmber
                    1 -> CyanAccent
                    2 -> SuccessGreen
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                WorldlotCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = index == 0,
                    borderColor = if (index < 3) rankColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = GameNumericFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = rankColor
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(player.username, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${strings.ownedParcelsLabel}: ${player.ownedParcelsCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "+${EconomyConfig.formatW(player.totalHourlyIncomeW)}/h",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = GameNumericFontFamily),
                            color = SuccessGreen
                        )
                    }
                }
            }
        }
    }
}
