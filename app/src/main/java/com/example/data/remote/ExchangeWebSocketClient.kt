package com.example.data.remote

import com.example.domain.model.AggTrade
import com.example.domain.model.Candle
import com.example.domain.model.CoinMarket
import com.example.domain.model.ExchangeType
import com.example.domain.model.OrderBookLevel
import com.example.domain.model.OrderBookSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.TreeMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

sealed interface ExchangeStreamEvent {
    data class Trade(val trade: AggTrade) : ExchangeStreamEvent
    data class Depth(val snapshot: OrderBookSnapshot) : ExchangeStreamEvent
    data class Kline(val candle: Candle, val isClosed: Boolean) : ExchangeStreamEvent
    data class Connected(val exchange: ExchangeType, val latencyMs: Long) : ExchangeStreamEvent
    data class Disconnected(val exchange: ExchangeType, val reason: String) : ExchangeStreamEvent
}

class ExchangeWebSocketClient(
    private val httpClient: OkHttpClient
) {
    private var activeSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private val isDisposed = AtomicBoolean(false)
    private val connectStartMs = AtomicLong(0L)
    private val lastDepthEmitMs = AtomicLong(0L)

    // Incremental order-book state for Bybit delta updates
    private val bidMap = TreeMap<Double, Double>(compareByDescending { it })
    private val askMap = TreeMap<Double, Double>()

    @Volatile
    var depthThrottleMs: Long = 100L

    fun connect(
        scope: CoroutineScope,
        exchange: ExchangeType,
        coin: CoinMarket,
        timeframe: Timeframe,
        onEvent: (ExchangeStreamEvent) -> Unit
    ) {
        disconnect()
        isDisposed.set(false)
        bidMap.clear()
        askMap.clear()
        connectStartMs.set(System.currentTimeMillis())

        val wsUrl = buildStreamUrl(exchange, coin.exchangeSymbol, timeframe)
        val request = Request.Builder()
            .url(wsUrl)
            .header("User-Agent", "OrderFlowPro-Android/1.0")
            .build()

        activeSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (isDisposed.get()) {
                    webSocket.close(1000, "Disposed")
                    return
                }
                val latency = (System.currentTimeMillis() - connectStartMs.get()).coerceAtLeast(1L)
                sendSubscriptions(webSocket, exchange, coin.exchangeSymbol, timeframe)
                onEvent(ExchangeStreamEvent.Connected(exchange, latency))
                startHeartbeat(scope, webSocket, exchange)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (isDisposed.get()) return
                if (text == "pong" || text == "ping") return
                runCatching {
                    parseMessage(exchange, timeframe, text, onEvent)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (isDisposed.get()) return
                heartbeatJob?.cancel()
                val reason = t.message?.take(80) ?: "Stream interrupted"
                onEvent(ExchangeStreamEvent.Disconnected(exchange, reason))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (isDisposed.get()) return
                heartbeatJob?.cancel()
                if (code != 1000) {
                    onEvent(ExchangeStreamEvent.Disconnected(exchange, reason.ifBlank { "Closed ($code)" }))
                }
            }
        })
    }

    fun disconnect() {
        isDisposed.set(true)
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeSocket?.close(1000, "Client switched stream")
        activeSocket = null
    }

    private fun buildStreamUrl(exchange: ExchangeType, exchangeSymbol: String, timeframe: Timeframe): String {
        return when (exchange) {
            ExchangeType.BINANCE -> {
                val lower = exchangeSymbol.lowercase()
                val klineInterval = timeframe.binanceInterval
                "wss://data-stream.binance.vision/stream?streams=${lower}@aggTrade/${lower}@depth20@100ms/${lower}@kline_${klineInterval}"
            }
            ExchangeType.BYBIT -> ExchangeType.BYBIT.wsBaseUrl
            ExchangeType.OKX -> ExchangeType.OKX.wsBaseUrl
            ExchangeType.HYPERLIQUID -> ExchangeType.HYPERLIQUID.wsBaseUrl
        }
    }

    private fun sendSubscriptions(
        ws: WebSocket,
        exchange: ExchangeType,
        exchangeSymbol: String,
        timeframe: Timeframe
    ) {
        when (exchange) {
            ExchangeType.BINANCE -> {
                // Combined URL already subscribes automatically
            }
            ExchangeType.BYBIT -> {
                val payload = JSONObject().apply {
                    put("op", "subscribe")
                    put("args", JSONArray().apply {
                        put("publicTrade.$exchangeSymbol")
                        put("orderbook.50.$exchangeSymbol")
                        put("kline.${timeframe.bybitInterval}.$exchangeSymbol")
                    })
                }
                ws.send(payload.toString())
            }
            ExchangeType.OKX -> {
                val payload = JSONObject().apply {
                    put("op", "subscribe")
                    put("args", JSONArray().apply {
                        put(JSONObject().put("channel", "trades").put("instId", exchangeSymbol))
                        put(JSONObject().put("channel", "books5").put("instId", exchangeSymbol))
                        put(JSONObject().put("channel", timeframe.okxWsChannel).put("instId", exchangeSymbol))
                    })
                }
                ws.send(payload.toString())
            }
            ExchangeType.HYPERLIQUID -> {
                val subTrades = JSONObject()
                    .put("method", "subscribe")
                    .put("subscription", JSONObject().put("type", "trades").put("coin", exchangeSymbol))
                val subBook = JSONObject()
                    .put("method", "subscribe")
                    .put("subscription", JSONObject().put("type", "l2Book").put("coin", exchangeSymbol))
                val subCandle = JSONObject()
                    .put("method", "subscribe")
                    .put(
                        "subscription",
                        JSONObject()
                            .put("type", "candle")
                            .put("coin", exchangeSymbol)
                            .put("interval", timeframe.hyperliquidInterval)
                    )
                ws.send(subTrades.toString())
                ws.send(subBook.toString())
                ws.send(subCandle.toString())
            }
        }
    }

    private fun startHeartbeat(scope: CoroutineScope, ws: WebSocket, exchange: ExchangeType) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !isDisposed.get()) {
                delay(18_000L)
                when (exchange) {
                    ExchangeType.BYBIT -> ws.send("""{"op":"ping"}""")
                    ExchangeType.OKX -> ws.send("ping")
                    ExchangeType.HYPERLIQUID -> ws.send("""{"method":"ping"}""")
                    ExchangeType.BINANCE -> { /* OkHttp handles RFC6455 pingInterval */ }
                }
            }
        }
    }

    private fun parseMessage(
        exchange: ExchangeType,
        timeframe: Timeframe,
        text: String,
        onEvent: (ExchangeStreamEvent) -> Unit
    ) {
        when (exchange) {
            ExchangeType.BINANCE -> parseBinanceMessage(text, onEvent)
            ExchangeType.BYBIT -> parseBybitMessage(text, timeframe, onEvent)
            ExchangeType.OKX -> parseOkxMessage(text, timeframe, onEvent)
            ExchangeType.HYPERLIQUID -> parseHyperliquidMessage(text, onEvent)
        }
    }

    private fun parseBinanceMessage(text: String, onEvent: (ExchangeStreamEvent) -> Unit) {
        val root = JSONObject(text)
        val stream = root.optString("stream")
        val data = root.optJSONObject("data") ?: root

        when {
            stream.contains("@aggTrade") || data.optString("e") == "aggTrade" -> {
                val price = data.optString("p").toDoubleOrNull() ?: return
                val qty = data.optString("q").toDoubleOrNull() ?: return
                onEvent(
                    ExchangeStreamEvent.Trade(
                        AggTrade(
                            id = data.optLong("a"),
                            price = price,
                            quantity = qty,
                            timestamp = data.optLong("T", System.currentTimeMillis()),
                            isBuyerMaker = data.optBoolean("m")
                        )
                    )
                )
            }
            stream.contains("@depth") || data.has("bids") -> {
                val now = System.currentTimeMillis()
                if (now - lastDepthEmitMs.get() < depthThrottleMs) return
                lastDepthEmitMs.set(now)
                val bids = parsePairLevels(data.optJSONArray("bids"))
                val asks = parsePairLevels(data.optJSONArray("asks"))
                if (bids.isNotEmpty() || asks.isNotEmpty()) {
                    onEvent(ExchangeStreamEvent.Depth(OrderBookSnapshot(now, bids, asks)))
                }
            }
            stream.contains("@kline") || data.optString("e") == "kline" -> {
                val k = data.optJSONObject("k") ?: return
                val open = k.optString("o").toDoubleOrNull() ?: return
                val high = k.optString("h").toDoubleOrNull() ?: return
                val low = k.optString("l").toDoubleOrNull() ?: return
                val close = k.optString("c").toDoubleOrNull() ?: return
                val vol = k.optString("v").toDoubleOrNull() ?: 0.0
                val buyVol = k.optString("V").toDoubleOrNull() ?: (vol * 0.5)
                val sellVol = (vol - buyVol).coerceAtLeast(0.0)
                onEvent(
                    ExchangeStreamEvent.Kline(
                        candle = Candle(
                            openTime = k.optLong("t"),
                            closeTime = k.optLong("T"),
                            open = open,
                            high = high,
                            low = low,
                            close = close,
                            volume = vol,
                            buyVolume = buyVol,
                            sellVolume = sellVol,
                            tradeCount = k.optInt("n", 0)
                        ),
                        isClosed = k.optBoolean("x", false)
                    )
                )
            }
        }
    }

    private fun parseBybitMessage(
        text: String,
        timeframe: Timeframe,
        onEvent: (ExchangeStreamEvent) -> Unit
    ) {
        val root = JSONObject(text)
        val topic = root.optString("topic")
        if (topic.isBlank()) return
        when {
            topic.startsWith("publicTrade.") -> {
                val data = root.optJSONArray("data") ?: return
                for (i in 0 until data.length()) {
                    val o = data.optJSONObject(i) ?: continue
                    val px = o.optString("p").toDoubleOrNull() ?: continue
                    val sz = o.optString("v").toDoubleOrNull() ?: continue
                    val side = o.optString("S")
                    onEvent(
                        ExchangeStreamEvent.Trade(
                            AggTrade(
                                id = o.optString("i").hashCode().toLong(),
                                price = px,
                                quantity = sz,
                                timestamp = o.optLong("T", System.currentTimeMillis()),
                                isBuyerMaker = side.equals("Sell", ignoreCase = true)
                            )
                        )
                    )
                }
            }
            topic.startsWith("orderbook.") -> {
                val type = root.optString("type")
                val data = root.optJSONObject("data") ?: return
                if (type == "snapshot") {
                    bidMap.clear()
                    askMap.clear()
                }
                applyBookDelta(bidMap, data.optJSONArray("b"))
                applyBookDelta(askMap, data.optJSONArray("a"))
                val now = System.currentTimeMillis()
                if (now - lastDepthEmitMs.get() < depthThrottleMs) return
                lastDepthEmitMs.set(now)
                val bids = bidMap.entries.take(30).map { OrderBookLevel(it.key, it.value) }
                val asks = askMap.entries.take(30).map { OrderBookLevel(it.key, it.value) }
                if (bids.isNotEmpty() || asks.isNotEmpty()) {
                    onEvent(ExchangeStreamEvent.Depth(OrderBookSnapshot(now, bids, asks)))
                }
            }
            topic.startsWith("kline.") && timeframe != Timeframe.S1 -> {
                val data = root.optJSONArray("data") ?: return
                for (i in 0 until data.length()) {
                    val o = data.optJSONObject(i) ?: continue
                    val open = o.optString("open").toDoubleOrNull() ?: continue
                    val high = o.optString("high").toDoubleOrNull() ?: continue
                    val low = o.optString("low").toDoubleOrNull() ?: continue
                    val close = o.optString("close").toDoubleOrNull() ?: continue
                    val vol = o.optString("volume").toDoubleOrNull() ?: 0.0
                    val ratio = if (close >= open) 0.56 else 0.44
                    onEvent(
                        ExchangeStreamEvent.Kline(
                            candle = Candle(
                                openTime = o.optLong("start"),
                                closeTime = o.optLong("end"),
                                open = open,
                                high = high,
                                low = low,
                                close = close,
                                volume = vol,
                                buyVolume = vol * ratio,
                                sellVolume = vol * (1.0 - ratio)
                            ),
                            isClosed = o.optBoolean("confirm", false)
                        )
                    )
                }
            }
        }
    }

    private fun parseOkxMessage(
        text: String,
        timeframe: Timeframe,
        onEvent: (ExchangeStreamEvent) -> Unit
    ) {
        val root = JSONObject(text)
        val arg = root.optJSONObject("arg") ?: return
        val channel = arg.optString("channel")
        val data = root.optJSONArray("data") ?: return
        when {
            channel == "trades" -> {
                for (i in 0 until data.length()) {
                    val o = data.optJSONObject(i) ?: continue
                    val px = o.optString("px").toDoubleOrNull() ?: continue
                    val sz = o.optString("sz").toDoubleOrNull() ?: continue
                    onEvent(
                        ExchangeStreamEvent.Trade(
                            AggTrade(
                                id = o.optString("tradeId").toLongOrNull() ?: System.nanoTime(),
                                price = px,
                                quantity = sz,
                                timestamp = o.optString("ts").toLongOrNull() ?: System.currentTimeMillis(),
                                isBuyerMaker = o.optString("side").equals("sell", ignoreCase = true)
                            )
                        )
                    )
                }
            }
            channel.startsWith("books") -> {
                val now = System.currentTimeMillis()
                if (now - lastDepthEmitMs.get() < depthThrottleMs) return
                lastDepthEmitMs.set(now)
                val book = data.optJSONObject(0) ?: return
                val bids = parsePairLevels(book.optJSONArray("bids"))
                val asks = parsePairLevels(book.optJSONArray("asks"))
                if (bids.isNotEmpty() || asks.isNotEmpty()) {
                    onEvent(ExchangeStreamEvent.Depth(OrderBookSnapshot(now, bids, asks)))
                }
            }
            channel.startsWith("candle") && timeframe != Timeframe.S1 -> {
                val row = data.optJSONArray(0) ?: return
                if (row.length() < 6) return
                val openTime = row.optString(0).toLongOrNull() ?: return
                val open = row.optString(1).toDoubleOrNull() ?: return
                val high = row.optString(2).toDoubleOrNull() ?: return
                val low = row.optString(3).toDoubleOrNull() ?: return
                val close = row.optString(4).toDoubleOrNull() ?: return
                val vol = row.optString(5).toDoubleOrNull() ?: 0.0
                val ratio = if (close >= open) 0.56 else 0.44
                onEvent(
                    ExchangeStreamEvent.Kline(
                        candle = Candle(
                            openTime = openTime,
                            closeTime = openTime + timeframe.durationMs - 1L,
                            open = open,
                            high = high,
                            low = low,
                            close = close,
                            volume = vol,
                            buyVolume = vol * ratio,
                            sellVolume = vol * (1.0 - ratio)
                        ),
                        isClosed = row.optString(8) == "1"
                    )
                )
            }
        }
    }

    private fun parseHyperliquidMessage(text: String, onEvent: (ExchangeStreamEvent) -> Unit) {
        val root = JSONObject(text)
        val channel = root.optString("channel")
        when (channel) {
            "trades" -> {
                val data = root.optJSONArray("data") ?: return
                for (i in 0 until data.length()) {
                    val o = data.optJSONObject(i) ?: continue
                    val px = o.optString("px").toDoubleOrNull() ?: continue
                    val sz = o.optString("sz").toDoubleOrNull() ?: continue
                    val side = o.optString("side")
                    onEvent(
                        ExchangeStreamEvent.Trade(
                            AggTrade(
                                id = o.optLong("tid", System.nanoTime()),
                                price = px,
                                quantity = sz,
                                timestamp = o.optLong("time", System.currentTimeMillis()),
                                isBuyerMaker = side == "A"
                            )
                        )
                    )
                }
            }
            "l2Book" -> {
                val now = System.currentTimeMillis()
                if (now - lastDepthEmitMs.get() < depthThrottleMs) return
                lastDepthEmitMs.set(now)
                val levels = root.optJSONObject("data")?.optJSONArray("levels") ?: return
                val bids = parseHlLevels(levels.optJSONArray(0))
                val asks = parseHlLevels(levels.optJSONArray(1))
                if (bids.isNotEmpty() || asks.isNotEmpty()) {
                    onEvent(ExchangeStreamEvent.Depth(OrderBookSnapshot(now, bids, asks)))
                }
            }
            "candle" -> {
                val o = root.optJSONObject("data") ?: return
                val open = o.optString("o").toDoubleOrNull() ?: return
                val high = o.optString("h").toDoubleOrNull() ?: return
                val low = o.optString("l").toDoubleOrNull() ?: return
                val close = o.optString("c").toDoubleOrNull() ?: return
                val vol = o.optString("v").toDoubleOrNull() ?: 0.0
                val ratio = if (close >= open) 0.56 else 0.44
                onEvent(
                    ExchangeStreamEvent.Kline(
                        candle = Candle(
                            openTime = o.optLong("t"),
                            closeTime = o.optLong("T"),
                            open = open,
                            high = high,
                            low = low,
                            close = close,
                            volume = vol,
                            buyVolume = vol * ratio,
                            sellVolume = vol * (1.0 - ratio),
                            tradeCount = o.optInt("n", 0)
                        ),
                        isClosed = false
                    )
                )
            }
        }
    }

    private fun parsePairLevels(arr: JSONArray?): List<OrderBookLevel> {
        if (arr == null) return emptyList()
        val list = ArrayList<OrderBookLevel>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val px = row.optString(0).toDoubleOrNull() ?: continue
            val sz = row.optString(1).toDoubleOrNull() ?: continue
            if (px > 0.0 && sz > 0.0) list.add(OrderBookLevel(px, sz))
        }
        return list
    }

    private fun parseHlLevels(arr: JSONArray?): List<OrderBookLevel> {
        if (arr == null) return emptyList()
        val list = ArrayList<OrderBookLevel>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val px = o.optString("px").toDoubleOrNull() ?: continue
            val sz = o.optString("sz").toDoubleOrNull() ?: continue
            if (px > 0.0 && sz > 0.0) list.add(OrderBookLevel(px, sz))
        }
        return list
    }

    private fun applyBookDelta(map: TreeMap<Double, Double>, arr: JSONArray?) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val px = row.optString(0).toDoubleOrNull() ?: continue
            val sz = row.optString(1).toDoubleOrNull() ?: continue
            if (sz <= 0.0) map.remove(px) else map[px] = sz
        }
    }
}
