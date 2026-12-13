package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CoinMarket
import com.example.domain.model.CoinSortMode
import com.example.domain.model.ExchangeType
import com.example.domain.model.PriceFormatter
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.AskCrimsonMuted
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.BidEmeraldMuted
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoinSearchSheet(
    coins: List<CoinMarket>,
    recentCoins: List<CoinMarket>,
    totalCount: Int,
    activeExchange: ExchangeType,
    searchQuery: String,
    sortMode: CoinSortMode,
    isLoading: Boolean,
    selectedSymbol: String?,
    onSearchQueryChange: (String) -> Unit,
    onSortModeChange: (CoinSortMode) -> Unit,
    onSelectCoin: (CoinMarket) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Markets • ${activeExchange.displayName}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "${coins.size} of $totalCount listed pairs",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close coin search", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Instant search input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("coin_search_input"),
                placeholder = {
                    Text("Search symbol or name (BTC, SOL, PEPE, HYPE...)", color = TextMuted)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = CyanAccent)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = SteelBorder,
                    focusedContainerColor = SlatePanel,
                    unfocusedContainerColor = SlatePanel,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Spacer(Modifier.height(10.dp))

            // Recents quick chips
            if (recentCoins.isNotEmpty() && searchQuery.isBlank()) {
                Text(
                    text = "RECENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recentCoins.forEach { coin ->
                        val isUp = coin.priceChangePercent24h >= 0
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SlatePanel)
                                .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectCoin(coin)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = coin.baseAsset,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${if (isUp) "+" else ""}${String.format("%.1f", coin.priceChangePercent24h)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUp) BidEmerald else AskCrimson
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Sort chips: Volume / Gainers / Losers / Favorites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoinSortMode.entries.forEach { mode ->
                    val selected = mode == sortMode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) CyanAccent.copy(alpha = 0.16f) else SlatePanel)
                            .border(
                                1.dp,
                                if (selected) CyanAccent else SteelBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSortModeChange(mode) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("sort_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) CyanAccent else TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Column headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("PAIR / VOL 24H", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("PRICE / 24H CHG", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            if (isLoading && coins.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = CyanAccent, strokeWidth = 2.5.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Loading full market list...", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            } else if (coins.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (sortMode == CoinSortMode.FAVORITES) "No favorite coins yet. Tap a star to bookmark." else "No matching coins found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(items = coins, key = { "${it.exchange.name}_${it.symbol}" }) { coin ->
                        CoinRowItem(
                            coin = coin,
                            isSelected = coin.symbol == selectedSymbol,
                            onSelect = {
                                onSelectCoin(coin)
                                onDismiss()
                            },
                            onToggleFavorite = { onToggleFavorite(coin.symbol) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoinRowItem(
    coin: CoinMarket,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isUp = coin.priceChangePercent24h >= 0.0
    val changeColor = if (isUp) BidEmerald else AskCrimson
    val changeBg = if (isUp) BidEmeraldMuted else AskCrimsonMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) SlateElevated else SlatePanel)
            .border(
                1.dp,
                if (isSelected) CyanAccent.copy(alpha = 0.6f) else SteelBorder.copy(alpha = 0.6f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = if (coin.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (coin.isFavorite) "Remove favorite" else "Add favorite",
                tint = if (coin.isFavorite) PocGold else TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = coin.baseAsset,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "/${coin.quoteAsset}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
            Text(
                text = "${coin.name} • Vol ${PriceFormatter.formatUsdCompact(coin.quoteVolume24h)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = PriceFormatter.formatPrice(coin.lastPrice),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(changeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${if (isUp) "+" else ""}${String.format("%.2f", coin.priceChangePercent24h)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = changeColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
