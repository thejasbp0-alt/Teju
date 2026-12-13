package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CoinMarket
import com.example.domain.model.ConnectionState
import com.example.domain.model.ExchangeType
import com.example.domain.model.PriceFormatter
import com.example.domain.model.Timeframe
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.AskCrimsonMuted
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.BidEmeraldMuted
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GlobalTerminalHeader(
    selectedCoin: CoinMarket?,
    activeExchange: ExchangeType,
    selectedTimeframe: Timeframe,
    connectionState: ConnectionState,
    batterySaverMode: Boolean,
    isCompactHeight: Boolean,
    onOpenCoinSearch: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onOpenSettings: () -> Unit,
    onRetryConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
    ) {
        // Row 1: Global Coin Search Bar Pill + Live Price + Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (isCompactHeight) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Tappable Search + Selected Coin Pill
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenCoinSearch)
                    .testTag("global_coin_search_bar"),
                color = SlatePanel
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search coins",
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        if (selectedCoin != null) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = selectedCoin.pairDisplay,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    ExchangeBadge(
                                        code = activeExchange.shortCode,
                                        connected = connectionState is ConnectionState.Connected ||
                                            connectionState is ConnectionState.FallbackActive
                                    )
                                }
                                Text(
                                    text = selectedCoin.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "Search all coins...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                    }

                    if (selectedCoin != null) {
                        val isPositive = selectedCoin.priceChangePercent24h >= 0.0
                        val changeColor = if (isPositive) BidEmerald else AskCrimson
                        val changeBg = if (isPositive) BidEmeraldMuted else AskCrimsonMuted
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = PriceFormatter.formatPrice(selectedCoin.lastPrice),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(changeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${if (isPositive) "+" else ""}${String.format("%.2f", selectedCoin.priceChangePercent24h)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = changeColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (batterySaverMode) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AmberWarning.copy(alpha = 0.14f))
                        .border(1.dp, AmberWarning.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.BatteryChargingFull,
                        contentDescription = "Battery saver active",
                        tint = AmberWarning,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlatePanel)
                    .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Open settings",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Row 2: Shared Timeframe Selector (1s, 1m, 3m, 5m, 15m, 1h, 4h, 1D)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val isSelected = tf == selectedTimeframe
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isSelected) CyanAccent.copy(alpha = 0.18f) else SlatePanel)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) CyanAccent else SteelBorder,
                            shape = RoundedCornerShape(7.dp)
                        )
                        .clickable { onSelectTimeframe(tf) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                        .testTag("timeframe_${tf.label}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) CyanAccent else TextSecondary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Connection Status / Connection Lost / Fallback Banner
        ConnectionStatusBanner(
            state = connectionState,
            onRetry = onRetryConnection
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SteelBorder)
        )
    }
}

@Composable
private fun ExchangeBadge(code: String, connected: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(SlateElevated)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (connected) BidEmerald else AmberWarning)
        )
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = TextSecondary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ConnectionStatusBanner(
    state: ConnectionState,
    onRetry: () -> Unit
) {
    val showBanner = state is ConnectionState.Disconnected || state is ConnectionState.FallbackActive
    AnimatedVisibility(
        visible = showBanner,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        when (state) {
            is ConnectionState.Disconnected -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AskCrimsonMuted)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("connection_lost_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = "Connection lost",
                            tint = AskCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        val retryText = if (state.retryInSeconds > 0) " • Retrying in ${state.retryInSeconds}s" else ""
                        Text(
                            text = "Connection Lost (${state.exchange.displayName}): ${state.reason}$retryText",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("retry_connection_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Retry",
                            tint = AskCrimson,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", color = AskCrimson, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            is ConnectionState.FallbackActive -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AmberWarning.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("fallback_active_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Fallback exchange active",
                            tint = AmberWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fallback Active: ${state.active.displayName} (${state.reason})",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            else -> Unit
        }
    }
}
