package com.example.data.repository

import com.example.data.local.CandleEntity
import com.example.data.local.CoinEntity
import com.example.data.local.IndicatorPresetEntity
import com.example.data.local.OrderFlowDao
import com.example.data.remote.ExchangeRestClient
import com.example.data.remote.ExchangeStreamEvent
import com.example.data.remote.ExchangeWebSocketClient
import com.example.domain.engine.HeatmapRecorderBuffer
import com.example.domain.model.AggTrade
import com.example.domain.model.Candle
import com.example.domain.model.CoinMarket
import com.example.domain.model.ConnectionState
import com.example.domain.model.ExchangeType
import com.example.domain.model.HeatmapState
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorPresetItem
import com.example.domain.model.IndicatorType
import com.example.domain.model.OrderBookSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

class MarketRepository(
    private val dao: OrderFlowDao,
    private val restClient: ExchangeRestClient,
    private val wsClient: ExchangeWebSocketClient,
    val heatmapBuffer: HeatmapRecorderBuffer
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeExchange = MutableStateFlow(ExchangeType.BINANCE)
    val activeExchange: StateFlow<ExchangeType> = _activeExchange.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Connecting(ExchangeType.BINANCE))
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _coins = MutableStateFlow<List<CoinMarket>>(emptyList())
    val coins: StateFlow<List<CoinMarket>> = _coins.asStateFlow()

    private val _candles = MutableStateFlow<List<Candle>>(emptyList())
    val candles: StateFlow<List<Candle>> = _candles.asStateFlow()

    private val _recentTrades = MutableStateFlow<List<AggTrade>>(emptyList())
    val recentTrades: StateFlow<List<AggTrade>> = _recentTrades.asStateFlow()

    private val _orderBook = MutableStateFlow<OrderBookSnapshot?>(null)
    val orderBook: StateFlow<OrderBookSnapshot?> = _orderBook.asStateFlow()

    private val _heatmapState = MutableStateFlow(HeatmapState())
    val heatmapState: StateFlow<HeatmapState> = _heatmapState.asStateFlow()

    private val _liveTradesByCandle = MutableStateFlow<Map<Long, List<AggTrade>>>(emptyMap())
    val liveTradesByCandle: StateFlow<Map<Long, List<AggTrade>>> = _liveTradesByCandle.asStateFlow()

    private val tradesPerCandleMap = ConcurrentHashMap<Long, MutableList<AggTrade>>()
    private val tradeRing = ArrayDeque<AggTrade>(1200)
    private var streamJob: Job? = null
    private var reconnectJob: Job? = null
    private var tickerRefreshJob: Job? = null
    private var reconnectAttempt = 0

    @Volatile private var currentCoin: CoinMarket? = null
    @Volatile private var currentTimeframe: Timeframe = Timeframe.M1
    @Volatile private var preferredExchange: ExchangeType = ExchangeType.BINANCE
    @Volatile private var autoFallback: Boolean = true
    @Volatile private var batterySaver: Boolean = false

    fun observePresets(): Flow<List<IndicatorPresetItem>> {
        return dao.observeIndicatorPresets().map { list ->
            list.mapNotNull { entity ->
                runCatching {
                    IndicatorPresetItem(
                        id = entity.id,
                        name = entity.name,
                        configs = deserializeIndicators(entity.configJson)
                    )
                }.getOrNull()
            }
        }
    }

    suspend fun savePreset(name: String, configs: List<IndicatorConfig>) {
        val json = serializeIndicators(configs)
        dao.insertPreset(IndicatorPresetEntity(name = name.trim(), configJson = json))
    }

    suspend fun deletePreset(id: Long) {
        dao.deletePreset(id)
    }

    fun setBatterySaver(enabled: Boolean) {
        batterySaver = enabled
        wsClient.depthThrottleMs = if (enabled) 500L else 100L
    }

    fun setHeatmapRecording(recording: Boolean) {
        heatmapBuffer.isRecording = recording
        _heatmapState.update { it.copy(isRecording = recording) }
    }

    fun setBackgroundRecordingFlag(active: Boolean) {
        _heatmapState.update { it.copy(isBackgroundRecording = active) }
    }

    fun clearHeatmap() {
        heatmapBuffer.clear()
        _heatmapState.update { it.copy(slices = emptyList(), maxLiquidityObserved = 1.0) }
    }

    suspend fun loadCoinsWithFallback(
        preferred: ExchangeType,
        allowFallback: Boolean
    ): Pair<ExchangeType, List<CoinMarket>> {
        preferredExchange = preferred
        autoFallback = allowFallback

        // Emit cached coins immediately so UI never blocks
        val cached = dao.getCoinsOnce(preferred.name).map { it.toDomain() }
        if (cached.isNotEmpty() && _coins.value.isEmpty()) {
            _coins.value = cached
        }

        val candidates = buildExchangeOrder(preferred, allowFallback)
        var lastError = "Network unavailable"

        for (ex in candidates) {
            try {
                val fresh = restClient.fetchAllCoins(ex)
                if (fresh.isNotEmpty()) {
                    val favSet = dao.getFavoriteSymbols().toSet()
                    val recents = dao.getRecentSymbols().associate { it.symbol to it.lastViewedAt }
                    val merged = fresh.map { c ->
                        c.copy(
                            isFavorite = favSet.contains(c.symbol),
                            lastViewedAt = recents[c.symbol] ?: 0L
                        )
                    }
                    dao.upsertCoins(merged.map { it.toEntity() })
                    _activeExchange.value = ex
                    _coins.value = merged
                    if (ex != preferred) {
                        _connectionState.value = ConnectionState.FallbackActive(
                            preferred = preferred,
                            active = ex,
                            reason = "${preferred.displayName} unavailable"
                        )
                    }
                    startPeriodicTickerRefresh(ex)
                    return ex to merged
                }
            } catch (e: Exception) {
                lastError = e.message ?: "Request failed"
            }
        }

        if (cached.isNotEmpty()) {
            _coins.value = cached
            _connectionState.value = ConnectionState.Disconnected(preferred, "Offline cache: $lastError")
            return preferred to cached
        }

        _connectionState.value = ConnectionState.Disconnected(preferred, lastError)
        return preferred to emptyList()
    }

    private fun startPeriodicTickerRefresh(exchange: ExchangeType) {
        tickerRefreshJob?.cancel()
        tickerRefreshJob = repoScope.launch {
            while (isActive) {
                delay(if (batterySaver) 60_000L else 25_000L)
                runCatching {
                    val fresh = restClient.fetchAllCoins(exchange)
                    if (fresh.isNotEmpty()) {
                        val favSet = dao.getFavoriteSymbols().toSet()
                        val recents = dao.getRecentSymbols().associate { it.symbol to it.lastViewedAt }
                        val merged = fresh.map { c ->
                            c.copy(
                                isFavorite = favSet.contains(c.symbol),
                                lastViewedAt = recents[c.symbol] ?: 0L
                            )
                        }
                        _coins.value = merged
                        dao.upsertCoins(merged.map { it.toEntity() })
                    }
                }
            }
        }
    }

    suspend fun toggleFavorite(symbol: String) {
        val current = _coins.value.firstOrNull { it.symbol == symbol } ?: return
        val nextFav = !current.isFavorite
        dao.setFavorite(symbol, nextFav)
        _coins.update { list ->
            list.map { if (it.symbol == symbol) it.copy(isFavorite = nextFav) else it }
        }
    }

    suspend fun markCoinViewed(symbol: String) {
        val now = System.currentTimeMillis()
        dao.markViewed(symbol, now)
        _coins.update { list ->
            list.map { if (it.symbol == symbol) it.copy(lastViewedAt = now) else it }
        }
    }

    fun subscribeMarket(coin: CoinMarket, timeframe: Timeframe) {
        val symbolChanged = currentCoin?.symbol != coin.symbol || currentCoin?.exchange != coin.exchange
        currentCoin = coin
        currentTimeframe = timeframe
        reconnectAttempt = 0
        reconnectJob?.cancel()
        streamJob?.cancel()

        if (symbolChanged) {
            heatmapBuffer.clear()
            _heatmapState.update { it.copy(slices = emptyList(), latestBook = null, maxLiquidityObserved = 1.0) }
            synchronized(tradeRing) { tradeRing.clear() }
            _recentTrades.value = emptyList()
        }
        tradesPerCandleMap.clear()
        _liveTradesByCandle.value = emptyMap()

        streamJob = repoScope.launch {
            val exchange = coin.exchange
            _activeExchange.value = exchange
            _connectionState.value = ConnectionState.Connecting(exchange)

            // 1. Load cached candles from Room immediately
            val cachedCandles = dao.getCandles(exchange.name, coin.symbol, timeframe.name).map { it.toDomain() }
            if (cachedCandles.isNotEmpty()) {
                _candles.value = cachedCandles
            }

            // 2. Fetch fresh REST candles, order book snapshot, and recent trades
            val restSuccess = loadRestMarketBootstrap(exchange, coin, timeframe)
            if (!restSuccess && autoFallback) {
                tryFallbackExchangeForSymbol(coin.baseAsset, timeframe)
                return@launch
            }

            // 3. Open live WebSocket stream
            openWebSocket(exchange, coin, timeframe)
        }
    }

    fun manualRetry() {
        val coin = currentCoin ?: return
        subscribeMarket(coin, currentTimeframe)
    }

    private suspend fun loadRestMarketBootstrap(
        exchange: ExchangeType,
        coin: CoinMarket,
        timeframe: Timeframe
    ): Boolean {
        return try {
            val fetchedCandles = restClient.fetchCandles(exchange, coin, timeframe, limit = 240)
            if (fetchedCandles.isNotEmpty()) {
                _candles.value = fetchedCandles
                dao.upsertCandles(fetchedCandles.map { it.toEntity(exchange.name, coin.symbol, timeframe.name) })
                val keepAfter = fetchedCandles.first().openTime
                dao.pruneOldCandles(exchange.name, coin.symbol, timeframe.name, keepAfter)
            }
            // Fetch initial depth snapshot so Heatmap & Order Book populate immediately
            runCatching {
                val book = restClient.fetchOrderBookSnapshot(exchange, coin, 50)
                _orderBook.value = book
                val (slices, maxLiq) = heatmapBuffer.recordDepthSnapshot(book)
                _heatmapState.update {
                    it.copy(slices = slices, latestBook = book, maxLiquidityObserved = maxLiq)
                }
            }
            // Fetch recent historical aggTrades so Big Trades & Footprint have instant live prints
            runCatching {
                val trades = restClient.fetchRecentTrades(exchange, coin, 300)
                if (trades.isNotEmpty()) {
                    synchronized(tradeRing) {
                        tradeRing.clear()
                        trades.forEach { tradeRing.addLast(it) }
                    }
                    _recentTrades.value = trades
                    bucketTradesIntoCandles(trades, timeframe)
                }
            }
            true
        } catch (e: Exception) {
            _connectionState.value = ConnectionState.Disconnected(
                exchange = exchange,
                reason = e.message ?: "Failed to load market data"
            )
            false
        }
    }

    private fun openWebSocket(exchange: ExchangeType, coin: CoinMarket, timeframe: Timeframe) {
        wsClient.depthThrottleMs = if (batterySaver) 500L else 100L
        wsClient.connect(
            scope = repoScope,
            exchange = exchange,
            coin = coin,
            timeframe = timeframe
        ) { event ->
            when (event) {
                is ExchangeStreamEvent.Connected -> {
                    reconnectAttempt = 0
                    _connectionState.value = if (exchange != preferredExchange) {
                        ConnectionState.FallbackActive(
                            preferred = preferredExchange,
                            active = exchange,
                            reason = "Live via ${exchange.displayName} (${event.latencyMs}ms)"
                        )
                    } else {
                        ConnectionState.Connected(exchange, event.latencyMs)
                    }
                }
                is ExchangeStreamEvent.Disconnected -> {
                    scheduleReconnect(exchange, coin, timeframe, event.reason)
                }
                is ExchangeStreamEvent.Trade -> handleLiveTrade(event.trade, coin, timeframe)
                is ExchangeStreamEvent.Depth -> handleLiveDepth(event.snapshot)
                is ExchangeStreamEvent.Kline -> handleLiveKline(event.candle)
            }
        }
    }

    private fun scheduleReconnect(
        exchange: ExchangeType,
        coin: CoinMarket,
        timeframe: Timeframe,
        reason: String
    ) {
        reconnectJob?.cancel()
        reconnectAttempt++
        val delaySec = min(15, 1 shl (reconnectAttempt - 1).coerceAtMost(4))

        reconnectJob = repoScope.launch {
            if (reconnectAttempt >= 3 && autoFallback) {
                tryFallbackExchangeForSymbol(coin.baseAsset, timeframe)
                return@launch
            }
            for (sec in delaySec downTo 1) {
                _connectionState.value = ConnectionState.Disconnected(
                    exchange = exchange,
                    reason = reason,
                    retryInSeconds = sec
                )
                delay(1_000L)
            }
            if (isActive && currentCoin?.symbol == coin.symbol) {
                _connectionState.value = ConnectionState.Connecting(exchange)
                openWebSocket(exchange, coin, timeframe)
            }
        }
    }

    private suspend fun tryFallbackExchangeForSymbol(baseAsset: String, timeframe: Timeframe) {
        val currentEx = _activeExchange.value
        val candidates = buildExchangeOrder(preferredExchange, true).filter { it != currentEx }
        for (fallbackEx in candidates) {
            try {
                val list = restClient.fetchAllCoins(fallbackEx)
                val match = list.firstOrNull {
                    it.baseAsset.equals(baseAsset, ignoreCase = true) &&
                        (it.quoteAsset == "USDT" || it.quoteAsset == "USDC")
                } ?: list.firstOrNull { it.baseAsset.equals(baseAsset, ignoreCase = true) }
                if (match != null) {
                    _activeExchange.value = fallbackEx
                    _coins.value = list
                    currentCoin = match
                    _connectionState.value = ConnectionState.FallbackActive(
                        preferred = preferredExchange,
                        active = fallbackEx,
                        reason = "Auto-switched from ${currentEx.displayName}"
                    )
                    loadRestMarketBootstrap(fallbackEx, match, timeframe)
                    openWebSocket(fallbackEx, match, timeframe)
                    return
                }
            } catch (_: Exception) {
                // Try next exchange
            }
        }
        _connectionState.value = ConnectionState.Disconnected(
            exchange = currentEx,
            reason = "All exchanges unreachable. Check internet.",
            retryInSeconds = 10
        )
    }

    private fun handleLiveTrade(trade: AggTrade, coin: CoinMarket, timeframe: Timeframe) {
        // 1. Update recent trade ring
        val updatedTrades = synchronized(tradeRing) {
            tradeRing.addLast(trade)
            while (tradeRing.size > 1200) tradeRing.removeFirst()
            tradeRing.toList()
        }
        _recentTrades.value = updatedTrades

        // 2. Feed Heatmap trade bubbles
        heatmapBuffer.recordTrade(trade)

        // 3. Bucket trade into Footprint candle
        val bucketOpen = (trade.timestamp / timeframe.durationMs) * timeframe.durationMs
        val list = tradesPerCandleMap.getOrPut(bucketOpen) { mutableListOf() }
        synchronized(list) {
            list.add(trade)
            if (list.size > 2000) list.removeAt(0)
        }
        if (tradesPerCandleMap.size > 70) {
            val oldestKey = tradesPerCandleMap.keys.minOrNull()
            if (oldestKey != null) tradesPerCandleMap.remove(oldestKey)
        }
        _liveTradesByCandle.value = tradesPerCandleMap.mapValues { (_, v) ->
            synchronized(v) { v.toList() }
        }

        // 4. Update active coin live ticker price in coin list & synthesize 1s candles if needed
        _coins.update { listCoins ->
            listCoins.map {
                if (it.symbol == coin.symbol) it.copy(lastPrice = trade.price) else it
            }
        }

        // Update current forming candle (essential for 1s synthesis on Bybit/OKX/HL & instant tick updates)
        _candles.update { currentList ->
            if (currentList.isEmpty()) {
                listOf(
                    Candle(
                        openTime = bucketOpen,
                        closeTime = bucketOpen + timeframe.durationMs - 1L,
                        open = trade.price,
                        high = trade.price,
                        low = trade.price,
                        close = trade.price,
                        volume = trade.quantity,
                        buyVolume = if (trade.isBuy) trade.quantity else 0.0,
                        sellVolume = if (trade.isBuy) 0.0 else trade.quantity,
                        tradeCount = 1
                    )
                )
            } else {
                val last = currentList.last()
                if (bucketOpen == last.openTime) {
                    val updated = last.copy(
                        high = max(last.high, trade.price),
                        low = min(last.low, trade.price),
                        close = trade.price,
                        volume = last.volume + trade.quantity,
                        buyVolume = last.buyVolume + if (trade.isBuy) trade.quantity else 0.0,
                        sellVolume = last.sellVolume + if (trade.isBuy) 0.0 else trade.quantity,
                        tradeCount = last.tradeCount + 1
                    )
                    currentList.dropLast(1) + updated
                } else if (bucketOpen > last.openTime) {
                    val nextCandle = Candle(
                        openTime = bucketOpen,
                        closeTime = bucketOpen + timeframe.durationMs - 1L,
                        open = last.close,
                        high = max(last.close, trade.price),
                        low = min(last.close, trade.price),
                        close = trade.price,
                        volume = trade.quantity,
                        buyVolume = if (trade.isBuy) trade.quantity else 0.0,
                        sellVolume = if (trade.isBuy) 0.0 else trade.quantity,
                        tradeCount = 1
                    )
                    (currentList + nextCandle).takeLast(320)
                } else {
                    currentList
                }
            }
        }
    }

    private fun handleLiveDepth(snapshot: OrderBookSnapshot) {
        _orderBook.value = snapshot
        val (slices, maxLiq) = heatmapBuffer.recordDepthSnapshot(snapshot)
        _heatmapState.update {
            it.copy(
                slices = slices,
                latestBook = snapshot,
                maxLiquidityObserved = maxLiq
            )
        }
    }

    private fun handleLiveKline(candle: Candle) {
        _candles.update { current ->
            if (current.isEmpty()) {
                listOf(candle)
            } else {
                val last = current.last()
                when {
                    candle.openTime == last.openTime -> current.dropLast(1) + candle
                    candle.openTime > last.openTime -> (current + candle).takeLast(320)
                    else -> current
                }
            }
        }
    }

    private fun bucketTradesIntoCandles(trades: List<AggTrade>, timeframe: Timeframe) {
        for (t in trades) {
            val bucketOpen = (t.timestamp / timeframe.durationMs) * timeframe.durationMs
            val list = tradesPerCandleMap.getOrPut(bucketOpen) { mutableListOf() }
            synchronized(list) { list.add(t) }
        }
        _liveTradesByCandle.value = tradesPerCandleMap.mapValues { (_, v) ->
            synchronized(v) { v.toList() }
        }
    }

    private fun buildExchangeOrder(preferred: ExchangeType, allowFallback: Boolean): List<ExchangeType> {
        if (!allowFallback) return listOf(preferred)
        return listOf(preferred) + ExchangeType.entries.filter { it != preferred }
    }

    private fun CoinEntity.toDomain() = CoinMarket(
        symbol = symbol,
        baseAsset = baseAsset,
        quoteAsset = quoteAsset,
        name = name,
        lastPrice = lastPrice,
        priceChangePercent24h = priceChangePercent24h,
        quoteVolume24h = quoteVolume24h,
        high24h = high24h,
        low24h = low24h,
        exchange = runCatching { ExchangeType.valueOf(exchange) }.getOrDefault(ExchangeType.BINANCE),
        exchangeSymbol = exchangeSymbol,
        isFavorite = isFavorite,
        lastViewedAt = lastViewedAt
    )

    private fun CoinMarket.toEntity() = CoinEntity(
        exchange = exchange.name,
        symbol = symbol,
        baseAsset = baseAsset,
        quoteAsset = quoteAsset,
        name = name,
        lastPrice = lastPrice,
        priceChangePercent24h = priceChangePercent24h,
        quoteVolume24h = quoteVolume24h,
        high24h = high24h,
        low24h = low24h,
        exchangeSymbol = exchangeSymbol,
        isFavorite = isFavorite,
        lastViewedAt = lastViewedAt
    )

    private fun CandleEntity.toDomain() = Candle(
        openTime = openTime,
        closeTime = closeTime,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        buyVolume = buyVolume,
        sellVolume = sellVolume,
        tradeCount = tradeCount
    )

    private fun Candle.toEntity(exchange: String, symbol: String, timeframe: String) = CandleEntity(
        exchange = exchange,
        symbol = symbol,
        timeframe = timeframe,
        openTime = openTime,
        closeTime = closeTime,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        buyVolume = buyVolume,
        sellVolume = sellVolume,
        tradeCount = tradeCount
    )

    private fun serializeIndicators(configs: List<IndicatorConfig>): String {
        val arr = JSONArray()
        for (c in configs) {
            val paramsObj = JSONObject()
            c.params.forEach { (k, v) -> paramsObj.put(k, v) }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("type", c.type.name)
                    .put("color", c.colorArgb)
                    .put("secondaryColor", c.secondaryColorArgb)
                    .put("enabled", c.enabled)
                    .put("params", paramsObj)
            )
        }
        return arr.toString()
    }

    private fun deserializeIndicators(json: String): List<IndicatorConfig> {
        val arr = JSONArray(json)
        val out = ArrayList<IndicatorConfig>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = runCatching { IndicatorType.valueOf(o.optString("type")) }.getOrNull() ?: continue
            val paramsObj = o.optJSONObject("params")
            val params = mutableMapOf<String, Double>()
            if (paramsObj != null) {
                val keys = paramsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    params[k] = paramsObj.optDouble(k)
                }
            }
            out.add(
                IndicatorConfig(
                    id = o.optString("id", "${type.name}_$i"),
                    type = type,
                    params = params.ifEmpty { type.defaultParams },
                    colorArgb = o.optLong("color", type.defaultColorArgb),
                    secondaryColorArgb = o.optLong("secondaryColor", 0xFFFF3B5C),
                    enabled = o.optBoolean("enabled", true)
                )
            )
        }
        return out
    }
}
