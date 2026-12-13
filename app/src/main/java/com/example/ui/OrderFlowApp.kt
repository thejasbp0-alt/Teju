package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlignHorizontalRight
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.AlignHorizontalRight
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.TerminalTab
import com.example.ui.components.CoinSearchSheet
import com.example.ui.components.GlobalTerminalHeader
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.BigTradesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FootprintScreen
import com.example.ui.screens.HeatmapScreen
import com.example.ui.screens.ProChartScreen
import com.example.ui.screens.VolumeProfileScreen
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack

@Composable
fun OrderFlowApp(viewModel: TerminalViewModel) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedCoin by viewModel.selectedCoin.collectAsStateWithLifecycle()
    val activeExchange by viewModel.activeExchange.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val allCoins by viewModel.allCoins.collectAsStateWithLifecycle()
    val filteredCoins by viewModel.filteredCoins.collectAsStateWithLifecycle()
    val recentCoins by viewModel.recentCoins.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val isLoadingCoins by viewModel.isLoadingCoins.collectAsStateWithLifecycle()

    val candles by viewModel.candles.collectAsStateWithLifecycle()
    val footprintCandles by viewModel.footprintCandles.collectAsStateWithLifecycle()
    val heatmapState by viewModel.heatmapState.collectAsStateWithLifecycle()
    val bigTrades by viewModel.bigTrades.collectAsStateWithLifecycle()
    val volumeProfile by viewModel.volumeProfile.collectAsStateWithLifecycle()
    val expandedDashboardTab by viewModel.expandedDashboardTab.collectAsStateWithLifecycle()

    val activeIndicators by viewModel.activeIndicators.collectAsStateWithLifecycle()
    val computedIndicators by viewModel.computedIndicators.collectAsStateWithLifecycle()
    val savedPresets by viewModel.savedPresets.collectAsStateWithLifecycle()
    val activeDrawingTool by viewModel.activeDrawingTool.collectAsStateWithLifecycle()
    val drawings by viewModel.drawings.collectAsStateWithLifecycle()

    var showCoinSearch by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    if (selectedTab != TerminalTab.FOOTPRINT && expandedDashboardTab == null) {
        BackHandler {
            viewModel.selectTab(TerminalTab.FOOTPRINT)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        val isWideLandscape = maxWidth >= 600.dp
        val isCompactHeight = maxHeight < 480.dp

        if (isWideLandscape) {
            // Adaptive Landscape / Tablet layout with left NavigationRail
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                NavigationRail(
                    containerColor = ObsidianSurface,
                    contentColor = TextPrimary,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(Modifier.height(6.dp))
                    TerminalTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, isSelected),
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    maxLines = 1
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CyanAccent,
                                selectedTextColor = CyanAccent,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = SlateElevated
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SteelBorder)
                )

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    GlobalTerminalHeader(
                        selectedCoin = selectedCoin,
                        activeExchange = activeExchange,
                        selectedTimeframe = selectedTimeframe,
                        connectionState = connectionState,
                        batterySaverMode = settings.batterySaverMode,
                        isCompactHeight = isCompactHeight,
                        onOpenCoinSearch = { showCoinSearch = true },
                        onSelectTimeframe = viewModel::selectTimeframe,
                        onOpenSettings = { showSettings = true },
                        onRetryConnection = viewModel::retryConnection
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TerminalTabContent(
                            selectedTab = selectedTab,
                            candles = candles,
                            footprintCandles = footprintCandles,
                            heatmapState = heatmapState,
                            bigTrades = bigTrades,
                            volumeProfile = volumeProfile,
                            settings = settings,
                            expandedDashboardTab = expandedDashboardTab,
                            activeIndicators = activeIndicators,
                            computedIndicators = computedIndicators,
                            savedPresets = savedPresets,
                            activeDrawingTool = activeDrawingTool,
                            drawings = drawings,
                            viewModel = viewModel
                        )
                    }
                }
            }
        } else {
            // Portrait Handheld layout with Bottom 6-Tab Terminal Bar
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = VoidBlack,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    GlobalTerminalHeader(
                        selectedCoin = selectedCoin,
                        activeExchange = activeExchange,
                        selectedTimeframe = selectedTimeframe,
                        connectionState = connectionState,
                        batterySaverMode = settings.batterySaverMode,
                        isCompactHeight = isCompactHeight,
                        onOpenCoinSearch = { showCoinSearch = true },
                        onSelectTimeframe = viewModel::selectTimeframe,
                        onOpenSettings = { showSettings = true },
                        onRetryConnection = viewModel::retryConnection,
                        modifier = Modifier.statusBarsPadding()
                    )
                },
                bottomBar = {
                    TerminalBottomBar(
                        selectedTab = selectedTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    TerminalTabContent(
                        selectedTab = selectedTab,
                        candles = candles,
                        footprintCandles = footprintCandles,
                        heatmapState = heatmapState,
                        bigTrades = bigTrades,
                        volumeProfile = volumeProfile,
                        settings = settings,
                        expandedDashboardTab = expandedDashboardTab,
                        activeIndicators = activeIndicators,
                        computedIndicators = computedIndicators,
                        savedPresets = savedPresets,
                        activeDrawingTool = activeDrawingTool,
                        drawings = drawings,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    if (showCoinSearch) {
        CoinSearchSheet(
            coins = filteredCoins,
            recentCoins = recentCoins,
            totalCount = allCoins.size,
            activeExchange = activeExchange,
            searchQuery = searchQuery,
            sortMode = sortMode,
            isLoading = isLoadingCoins,
            selectedSymbol = selectedCoin?.symbol,
            onSearchQueryChange = viewModel::updateSearchQuery,
            onSortModeChange = viewModel::updateSortMode,
            onSelectCoin = viewModel::selectCoin,
            onToggleFavorite = viewModel::toggleFavorite,
            onDismiss = { showCoinSearch = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            activeExchange = activeExchange,
            onSelectExchange = viewModel::switchExchange,
            onSetAutoFallback = viewModel::setAutoFallback,
            onSetBatterySaver = viewModel::setBatterySaver,
            onSetBackgroundRecording = viewModel::setBackgroundRecording,
            onSetFootprintTickMultiplier = viewModel::setFootprintTickMultiplier,
            onSetFootprintImbalanceRatio = viewModel::setFootprintImbalanceRatio,
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun TerminalTabContent(
    selectedTab: TerminalTab,
    candles: List<com.example.domain.model.Candle>,
    footprintCandles: List<com.example.domain.model.FootprintCandle>,
    heatmapState: com.example.domain.model.HeatmapState,
    bigTrades: List<com.example.domain.model.BigTradeBubble>,
    volumeProfile: com.example.domain.model.VolumeProfileResult?,
    settings: com.example.domain.model.AppSettings,
    expandedDashboardTab: TerminalTab?,
    activeIndicators: List<com.example.domain.model.IndicatorConfig>,
    computedIndicators: List<com.example.domain.model.ComputedIndicator>,
    savedPresets: List<com.example.domain.model.IndicatorPresetItem>,
    activeDrawingTool: com.example.domain.model.DrawingToolType,
    drawings: List<com.example.domain.model.ChartDrawing>,
    viewModel: TerminalViewModel
) {
    when (selectedTab) {
        TerminalTab.FOOTPRINT -> FootprintScreen(
            footprintCandles = footprintCandles,
            tickMultiplier = settings.footprintTickMultiplier,
            imbalanceRatio = settings.footprintImbalanceRatio,
            onSelectTickMultiplier = viewModel::setFootprintTickMultiplier,
            onSelectImbalanceRatio = viewModel::setFootprintImbalanceRatio
        )

        TerminalTab.HEATMAP -> HeatmapScreen(
            heatmapState = heatmapState,
            onToggleRecording = viewModel::toggleHeatmapRecording,
            onClearBuffer = viewModel::clearHeatmapBuffer
        )

        TerminalTab.BIG_TRADES -> BigTradesScreen(
            candles = candles,
            bigTrades = bigTrades,
            thresholdUsd = settings.bigTradeThresholdUsd,
            onSelectThreshold = viewModel::setBigTradeThreshold
        )

        TerminalTab.VOLUME_PROFILE -> VolumeProfileScreen(
            candles = candles,
            profile = volumeProfile,
            selectedSession = settings.volumeProfileSession,
            onSelectSession = viewModel::setVolumeProfileSession,
            onVisibleRangeChanged = viewModel::updateVisibleRangeForProfile
        )

        TerminalTab.DASHBOARD -> DashboardScreen(
            candles = candles,
            footprintCandles = footprintCandles,
            heatmapState = heatmapState,
            bigTrades = bigTrades,
            volumeProfile = volumeProfile,
            settings = settings,
            expandedPanel = expandedDashboardTab,
            onExpandPanel = viewModel::expandDashboardPanel,
            onSelectTickMultiplier = viewModel::setFootprintTickMultiplier,
            onSelectImbalanceRatio = viewModel::setFootprintImbalanceRatio,
            onToggleHeatmapRecording = viewModel::toggleHeatmapRecording,
            onClearHeatmap = viewModel::clearHeatmapBuffer,
            onSelectBigTradeThreshold = viewModel::setBigTradeThreshold,
            onSelectVpSession = viewModel::setVolumeProfileSession,
            onVpVisibleRangeChanged = viewModel::updateVisibleRangeForProfile
        )

        TerminalTab.PRO_CHART -> ProChartScreen(
            candles = candles,
            activeIndicators = activeIndicators,
            computedIndicators = computedIndicators,
            savedPresets = savedPresets,
            activeDrawingTool = activeDrawingTool,
            drawings = drawings,
            onToggleIndicatorType = viewModel::toggleIndicatorType,
            onAddIndicatorInstance = viewModel::addIndicatorInstance,
            onUpdateIndicator = viewModel::updateIndicatorConfig,
            onRemoveIndicator = viewModel::removeIndicator,
            onSavePreset = viewModel::saveIndicatorPreset,
            onApplyPreset = viewModel::applyIndicatorPreset,
            onDeletePreset = viewModel::deleteIndicatorPreset,
            onSelectDrawingTool = viewModel::setDrawingTool,
            onAddDrawing = viewModel::addDrawing,
            onUndoDrawing = viewModel::undoDrawing,
            onClearDrawings = viewModel::clearDrawings
        )
    }
}

@Composable
private fun TerminalBottomBar(
    selectedTab: TerminalTab,
    onSelectTab: (TerminalTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SteelBorder)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) SlateElevated else ObsidianSurface)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) CyanAccent.copy(alpha = 0.5f) else ObsidianSurface,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 4.dp)
                        .testTag("nav_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tabIcon(tab, isSelected),
                        contentDescription = tab.label,
                        tint = if (isSelected) CyanAccent else TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = if (isSelected) CyanAccent else TextMuted,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: TerminalTab, selected: Boolean): ImageVector {
    return when (tab) {
        TerminalTab.FOOTPRINT -> if (selected) Icons.Filled.TableChart else Icons.Outlined.TableChart
        TerminalTab.HEATMAP -> if (selected) Icons.Filled.Layers else Icons.Outlined.Layers
        TerminalTab.BIG_TRADES -> if (selected) Icons.Filled.BubbleChart else Icons.Outlined.BubbleChart
        TerminalTab.VOLUME_PROFILE -> if (selected) Icons.Filled.AlignHorizontalRight else Icons.Outlined.AlignHorizontalRight
        TerminalTab.DASHBOARD -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
        TerminalTab.PRO_CHART -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
    }
}
