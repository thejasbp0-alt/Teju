package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSettings
import com.example.domain.model.BigTradeBubble
import com.example.domain.model.Candle
import com.example.domain.model.FootprintCandle
import com.example.domain.model.HeatmapState
import com.example.domain.model.PriceFormatter
import com.example.domain.model.TerminalTab
import com.example.domain.model.VolumeProfileResult
import com.example.domain.model.VolumeProfileSession
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

@Composable
fun DashboardScreen(
    candles: List<Candle>,
    footprintCandles: List<FootprintCandle>,
    heatmapState: HeatmapState,
    bigTrades: List<BigTradeBubble>,
    volumeProfile: VolumeProfileResult?,
    settings: AppSettings,
    expandedPanel: TerminalTab?,
    onExpandPanel: (TerminalTab?) -> Unit,
    onSelectTickMultiplier: (Int) -> Unit,
    onSelectImbalanceRatio: (Double) -> Unit,
    onToggleHeatmapRecording: () -> Unit,
    onClearHeatmap: () -> Unit,
    onSelectBigTradeThreshold: (Double) -> Unit,
    onSelectVpSession: (VolumeProfileSession) -> Unit,
    onVpVisibleRangeChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (expandedPanel != null) {
        BackHandler { onExpandPanel(null) }
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(VoidBlack)
                .testTag("dashboard_expanded_view")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onExpandPanel(null) },
                    modifier = Modifier.testTag("dashboard_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to 2x2 dashboard",
                        tint = CyanAccent
                    )
                }
                Text(
                    text = "${expandedPanel.label} • Full Screen",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (expandedPanel) {
                    TerminalTab.FOOTPRINT -> FootprintScreen(
                        footprintCandles = footprintCandles,
                        tickMultiplier = settings.footprintTickMultiplier,
                        imbalanceRatio = settings.footprintImbalanceRatio,
                        onSelectTickMultiplier = onSelectTickMultiplier,
                        onSelectImbalanceRatio = onSelectImbalanceRatio,
                        compactMode = false
                    )
                    TerminalTab.HEATMAP -> HeatmapScreen(
                        heatmapState = heatmapState,
                        onToggleRecording = onToggleHeatmapRecording,
                        onClearBuffer = onClearHeatmap,
                        compactMode = false
                    )
                    TerminalTab.BIG_TRADES -> BigTradesScreen(
                        candles = candles,
                        bigTrades = bigTrades,
                        thresholdUsd = settings.bigTradeThresholdUsd,
                        onSelectThreshold = onSelectBigTradeThreshold,
                        compactMode = false
                    )
                    TerminalTab.VOLUME_PROFILE -> VolumeProfileScreen(
                        candles = candles,
                        profile = volumeProfile,
                        selectedSession = settings.volumeProfileSession,
                        onSelectSession = onSelectVpSession,
                        onVisibleRangeChanged = onVpVisibleRangeChanged,
                        compactMode = false
                    )
                    else -> Unit
                }
            }
        }
        return
    }

    // Live 2x2 Grid showing all 4 Order-Flow charts simultaneously
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .padding(6.dp)
            .testTag("dashboard_grid"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top Row: Footprint + Bookmap Heatmap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val lastFp = footprintCandles.lastOrNull()
            val fpBadge = lastFp?.let { "Δ ${PriceFormatter.formatCompact(it.delta)}" } ?: "LIVE"
            val fpColor = if ((lastFp?.delta ?: 0.0) >= 0.0) BidEmerald else AskCrimson

            DashboardQuadrantCard(
                title = "Footprint",
                metricBadge = fpBadge,
                badgeColor = fpColor,
                testTag = "quadrant_footprint",
                onExpand = { onExpandPanel(TerminalTab.FOOTPRINT) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                FootprintScreen(
                    footprintCandles = footprintCandles,
                    tickMultiplier = settings.footprintTickMultiplier,
                    imbalanceRatio = settings.footprintImbalanceRatio,
                    onSelectTickMultiplier = onSelectTickMultiplier,
                    onSelectImbalanceRatio = onSelectImbalanceRatio,
                    compactMode = true
                )
            }

            DashboardQuadrantCard(
                title = "Heatmap",
                metricBadge = "${heatmapState.slices.size}f",
                badgeColor = CyanAccent,
                testTag = "quadrant_heatmap",
                onExpand = { onExpandPanel(TerminalTab.HEATMAP) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                HeatmapScreen(
                    heatmapState = heatmapState,
                    onToggleRecording = onToggleHeatmapRecording,
                    onClearBuffer = onClearHeatmap,
                    compactMode = true
                )
            }
        }

        // Bottom Row: Big Trades + Volume Profile
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DashboardQuadrantCard(
                title = "Big Trades",
                metricBadge = "${bigTrades.size} ≥${PriceFormatter.formatUsdCompact(settings.bigTradeThresholdUsd)}",
                badgeColor = BidEmerald,
                testTag = "quadrant_big_trades",
                onExpand = { onExpandPanel(TerminalTab.BIG_TRADES) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                BigTradesScreen(
                    candles = candles,
                    bigTrades = bigTrades,
                    thresholdUsd = settings.bigTradeThresholdUsd,
                    onSelectThreshold = onSelectBigTradeThreshold,
                    compactMode = true
                )
            }

            val pocBadge = volumeProfile?.let { "POC ${PriceFormatter.formatPrice(it.pocPrice)}" } ?: "70% VA"
            DashboardQuadrantCard(
                title = "Vol Profile",
                metricBadge = pocBadge,
                badgeColor = PocGold,
                testTag = "quadrant_volume_profile",
                onExpand = { onExpandPanel(TerminalTab.VOLUME_PROFILE) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                VolumeProfileScreen(
                    candles = candles,
                    profile = volumeProfile,
                    selectedSession = settings.volumeProfileSession,
                    onSelectSession = onSelectVpSession,
                    onVisibleRangeChanged = onVpVisibleRangeChanged,
                    compactMode = true
                )
            }
        }
    }
}

@Composable
private fun DashboardQuadrantCard(
    title: String,
    metricBadge: String,
    badgeColor: Color,
    testTag: String,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianSurface)
            .border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onExpand)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlatePanel)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = metricBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = "Expand $title",
                tint = TextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            content()
        }
    }
}
