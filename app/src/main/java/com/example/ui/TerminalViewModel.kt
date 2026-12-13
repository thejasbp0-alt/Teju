package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.domain.engine.IndicatorEngine
import com.example.domain.engine.OrderFlowAggregator
import com.example.domain.model.AggTrade
import com.example.domain.model.AppSettings
import com.example.domain.model.BigTradeBubble
import com.example.domain.model.Candle
import com.example.domain.model.ChartDrawing
import com.example.domain.model.CoinMarket
import com.example.domain.model.CoinSortMode
import com.example.domain.model.ComputedIndicator
import com.example.domain.model.ConnectionState
import com.example.domain.model.DrawingToolType
import com.example.domain.model.ExchangeType
import com.example.domain.model.FootprintCandle
import com.example.domain.model.HeatmapState
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorPresetItem
import com.example.domain.model.IndicatorType
import com.example.domain.model.OrderBookSnapshot
import com.example.domain.model.TerminalTab
import com.example.domain.model.Timeframe
import com.example.domain.model.VolumeProfileResult
import com.example.domain.model.VolumeProfileSession
import com.example.service.HeatmapRecorderService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class TerminalViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val repo = container.repository
    private val settingsStore = container.settingsDataStore

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val connectionState: StateFlow<ConnectionState> = repo.connectionState
    val activeExchange: StateFlow<ExchangeType> = repo.activeExchange
    val allCoins: StateFlow<List<CoinMarket>> = repo.coins
    val candles: StateFlow<List<Candle>> = repo.candles
    val recentTrades: StateFlow<List<AggTrade>> = repo.recentTrades
    val orderBook: StateFlow<OrderBookSnapshot?> = repo.orderBook
    val heatmapState: StateFlow<HeatmapState> = repo.heatmapState
    val savedPresets: StateFlow<List<IndicatorPresetItem>> = repo.observePresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedTab = MutableStateFlow(TerminalTab.FOOTPRINT)
    val selectedTab: StateFlow<TerminalTab> = _selectedTab.asStateFlow()

    private val _selectedCoin = MutableStateFlow<CoinMarket?>(null)
    val selectedCoin: StateFlow<CoinMarket?> = _selectedCoin.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.M1)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortMode = MutableStateFlow(CoinSortMode.VOLUME)
    val sortMode: StateFlow<CoinSortMode> = _sortMode.asStateFlow()

    private val _isLoadingCoins = MutableStateFlow(true)
    val isLoadingCoins: StateFlow<Boolean> = _isLoadingCoins.asStateFlow()

    private val _expandedDashboardTab = MutableStateFlow<TerminalTab?>(null)
    val expandedDashboardTab: StateFlow<TerminalTab?> = _expandedDashboardTab.asStateFlow()

    // Pro Chart indicators & drawings
    private val _activeIndicators = MutableStateFlow(
        listOf(
            IndicatorConfig("ema_21", IndicatorType.EMA, mapOf("period" to 21.0), 0xFFF59E0B),
            IndicatorConfig("vwap_1", IndicatorType.VWAP, emptyMap(), 0xFFE879F9),
            IndicatorConfig("bb_20", IndicatorType.BOLLINGER_BANDS, mapOf("period" to 20.0, "stdDev" to 2.0), 0xFF38BDF8),
            IndicatorConfig("rsi_14", IndicatorType.RSI, mapOf("period" to 14.0), 0xFFA78BFA)
        )
    )
    val activeIndicators: StateFlow<List<IndicatorConfig>> = _activeIndicators.asStateFlow()

    private val _activeDrawingTool = MutableStateFlow(DrawingToolType.NONE)
    val activeDrawingTool: StateFlow<DrawingToolType> = _activeDrawingTool.asStateFlow()

    private val _drawings = MutableStateFlow<List<ChartDrawing>>(emptyList())
    val drawings: StateFlow<List<ChartDrawing>> = _drawings.asStateFlow()

    // Visible range indices for Volume Profile "Visible Range" session
    private val _vpVisibleRange = MutableStateFlow(0 to 240)

    // ---- Derived Off-Main-Thread Flows ----

    val filteredCoins: StateFlow<List<CoinMarket>> = combine(
        allCoins,
        searchQuery,
        sortMode
    ) { list, query, sort ->
        val q = query.trim()
        val matched = if (q.isEmpty()) {
            list
        } else {
            list.filter { coin ->
                coin.symbol.contains(q, ignoreCase = true) ||
                    coin.baseAsset.contains(q, ignoreCase = true) ||
                    coin.name.contains(q, ignoreCase = true) ||
                    coin.pairDisplay.contains(q, ignoreCase = true)
            }
        }
        when (sort) {
            CoinSortMode.VOLUME -> matched.sortedWith(
                compareByDescending<CoinMarket> { it.isFavorite && q.isEmpty() && sort == CoinSortMode.FAVORITES }
                    .thenByDescending { it.quoteVolume24h }
            )
            CoinSortMode.GAINERS -> matched.sortedByDescending { it.priceChangePercent24h }
            CoinSortMode.LOSERS -> matched.sortedBy { it.priceChangePercent24h }
            CoinSortMode.FAVORITES -> matched.filter { it.isFavorite }.sortedByDescending { it.quoteVolume24h }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentCoins: StateFlow<List<CoinMarket>> = allCoins
        .combine(selectedCoin) { list, _ ->
            list.filter { it.lastViewedAt > 0L }
                .sortedByDescending { it.lastViewedAt }
                .take(10)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val footprintCandles: StateFlow<List<FootprintCandle>> = combine(
        candles,
        repo.liveTradesByCandle,
        settings
    ) { cList, liveMap, cfg ->
        OrderFlowAggregator.buildFootprintCandles(
            candles = cList,
            liveTradesByCandle = liveMap,
            tickMultiplier = cfg.footprintTickMultiplier,
            imbalanceRatio = cfg.footprintImbalanceRatio
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val volumeProfile: StateFlow<VolumeProfileResult?> = combine(
        candles,
        settings,
        _vpVisibleRange
    ) { cList, cfg, visRange ->
        OrderFlowAggregator.computeVolumeProfile(
            candles = cList,
            session = cfg.volumeProfileSession,
            visibleStartIndex = visRange.first,
            visibleEndIndex = visRange.second,
            binCount = 44
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val bigTrades: StateFlow<List<BigTradeBubble>> = combine(
        recentTrades,
        settings
    ) { trades, cfg ->
        OrderFlowAggregator.filterBigTrades(trades, cfg.bigTradeThresholdUsd)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val computedIndicators: StateFlow<List<ComputedIndicator>> = combine(
        candles,
        activeIndicators
    ) { cList, indConfigs ->
        IndicatorEngine.computeAll(cList, indConfigs)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            // Keep selectedCoin ticker price synced with live allCoins stream
            allCoins.collect { list ->
                val cur = _selectedCoin.value ?: return@collect
                val updated = list.firstOrNull { it.symbol == cur.symbol && it.exchange == cur.exchange }
                if (updated != null && updated != cur) {
                    _selectedCoin.value = updated
                }
            }
        }
        bootstrapTerminal()
    }

    private fun bootstrapTerminal() {
        viewModelScope.launch {
            _isLoadingCoins.value = true
            val initialSettings = settingsStore.settingsFlow.first()
            val savedSymbol = settingsStore.selectedSymbolFlow.first()
            val savedTf = settingsStore.selectedTimeframeFlow.first()
            _selectedTimeframe.value = savedTf
            repo.setBatterySaver(initialSettings.batterySaverMode)

            val (_, loadedCoins) = repo.loadCoinsWithFallback(
                preferred = initialSettings.preferredExchange,
                allowFallback = initialSettings.autoFallback
            )
            _isLoadingCoins.value = false

            val defaultCoin = loadedCoins.firstOrNull { it.symbol.equals(savedSymbol, ignoreCase = true) }
                ?: loadedCoins.firstOrNull { it.baseAsset == "BTC" && (it.quoteAsset == "USDT" || it.quoteAsset == "USDC") }
                ?: loadedCoins.firstOrNull()

            if (defaultCoin != null) {
                selectCoin(defaultCoin)
            }
        }
    }

    fun selectTab(tab: TerminalTab) {
        _selectedTab.value = tab
        if (tab != TerminalTab.DASHBOARD) {
            _expandedDashboardTab.value = null
        }
    }

    fun expandDashboardPanel(tab: TerminalTab?) {
        _expandedDashboardTab.value = tab
    }

    fun selectCoin(coin: CoinMarket) {
        _selectedCoin.value = coin
        _drawings.value = emptyList()
        viewModelScope.launch {
            settingsStore.setSelectedSymbol(coin.symbol)
            repo.markCoinViewed(coin.symbol)
        }
        repo.subscribeMarket(coin, _selectedTimeframe.value)
        if (settings.value.backgroundRecordingEnabled) {
            HeatmapRecorderService.start(getApplication(), coin.pairDisplay)
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (_selectedTimeframe.value == timeframe) return
        _selectedTimeframe.value = timeframe
        viewModelScope.launch {
            settingsStore.setSelectedTimeframe(timeframe)
        }
        _selectedCoin.value?.let { coin ->
            repo.subscribeMarket(coin, timeframe)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortMode(mode: CoinSortMode) {
        _sortMode.value = mode
    }

    fun toggleFavorite(symbol: String) {
        viewModelScope.launch { repo.toggleFavorite(symbol) }
    }

    fun updateVisibleRangeForProfile(startIndex: Int, endIndex: Int) {
        val current = _vpVisibleRange.value
        if (current.first != startIndex || current.second != endIndex) {
            _vpVisibleRange.value = startIndex to endIndex
        }
    }

    fun retryConnection() {
        viewModelScope.launch {
            if (allCoins.value.isEmpty()) {
                bootstrapTerminal()
            } else {
                repo.manualRetry()
            }
        }
    }

    // ---- Settings Actions ----

    fun switchExchange(exchange: ExchangeType) {
        viewModelScope.launch {
            settingsStore.setPreferredExchange(exchange)
            _isLoadingCoins.value = true
            val currentBase = _selectedCoin.value?.baseAsset ?: "BTC"
            val (_, list) = repo.loadCoinsWithFallback(exchange, settings.value.autoFallback)
            _isLoadingCoins.value = false
            val match = list.firstOrNull {
                it.baseAsset.equals(currentBase, ignoreCase = true) &&
                    (it.quoteAsset == "USDT" || it.quoteAsset == "USDC")
            } ?: list.firstOrNull()
            if (match != null) selectCoin(match)
        }
    }

    fun setAutoFallback(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoFallback(enabled) }
    }

    fun setBatterySaver(enabled: Boolean) {
        repo.setBatterySaver(enabled)
        viewModelScope.launch { settingsStore.setBatterySaver(enabled) }
    }

    fun setBackgroundRecording(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBackgroundRecording(enabled) }
        val app = getApplication<Application>()
        if (enabled) {
            val pair = _selectedCoin.value?.pairDisplay ?: "BTC/USDT"
            HeatmapRecorderService.start(app, pair)
        } else {
            HeatmapRecorderService.stop(app)
        }
    }

    fun setBigTradeThreshold(usd: Double) {
        viewModelScope.launch { settingsStore.setBigTradeThreshold(usd) }
    }

    fun setVolumeProfileSession(session: VolumeProfileSession) {
        viewModelScope.launch { settingsStore.setVolumeProfileSession(session) }
    }

    fun setFootprintTickMultiplier(mult: Int) {
        viewModelScope.launch { settingsStore.setFootprintTickMultiplier(mult) }
    }

    fun setFootprintImbalanceRatio(ratio: Double) {
        viewModelScope.launch { settingsStore.setFootprintImbalanceRatio(ratio) }
    }

    fun toggleHeatmapRecording() {
        repo.setHeatmapRecording(!heatmapState.value.isRecording)
    }

    fun clearHeatmapBuffer() {
        repo.clearHeatmap()
    }

    // ---- Pro Chart Indicators, Presets & Drawings ----

    fun toggleIndicatorType(type: IndicatorType) {
        _activeIndicators.update { current ->
            val existing = current.firstOrNull { it.type == type }
            if (existing != null) {
                current.filterNot { it.type == type }
            } else {
                current + IndicatorConfig(
                    id = "${type.name}_${System.currentTimeMillis()}",
                    type = type
                )
            }
        }
    }

    fun addIndicatorInstance(type: IndicatorType) {
        _activeIndicators.update { current ->
            current + IndicatorConfig(
                id = "${type.name}_${UUID.randomUUID().toString().take(6)}",
                type = type
            )
        }
    }

    fun updateIndicatorConfig(updated: IndicatorConfig) {
        _activeIndicators.update { list ->
            list.map { if (it.id == updated.id) updated else it }
        }
    }

    fun removeIndicator(id: String) {
        _activeIndicators.update { list -> list.filterNot { it.id == id } }
    }

    fun saveIndicatorPreset(name: String) {
        if (name.isBlank()) return
        val snapshot = _activeIndicators.value
        viewModelScope.launch { repo.savePreset(name, snapshot) }
    }

    fun applyIndicatorPreset(preset: IndicatorPresetItem) {
        _activeIndicators.value = preset.configs
    }

    fun deleteIndicatorPreset(id: Long) {
        viewModelScope.launch { repo.deletePreset(id) }
    }

    fun setDrawingTool(tool: DrawingToolType) {
        _activeDrawingTool.value = tool
    }

    fun addDrawing(drawing: ChartDrawing) {
        _drawings.update { it + drawing }
    }

    fun undoDrawing() {
        _drawings.update { if (it.isNotEmpty()) it.dropLast(1) else it }
    }

    fun clearDrawings() {
        _drawings.value = emptyList()
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TerminalViewModel(application, container) as T
        }
    }
}
