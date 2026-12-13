package com.example.data.remote

import com.example.domain.model.AggTrade
import com.example.domain.model.Candle
import com.example.domain.model.CoinMarket
import com.example.domain.model.CoinNameRegistry
import com.example.domain.model.ExchangeType
import com.example.domain.model.OrderBookLevel
import com.example.domain.model.OrderBookSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class ExchangeRestClient(
    private val httpClient: OkHttpClient,
    private val rateLimiter: ExchangeRateLimiter
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchAllCoins(exchange: ExchangeType): List<CoinMarket> = withContext(Dispatchers.IO) {
        rateLimiter.awaitSlot(exchange)
        when (exchange) {
            ExchangeType.BINANCE -> fetchBinanceCoins()
            ExchangeType.BYBIT -> fetchBybitCoins()
            ExchangeType.OKX -> fetchOkxCoins()
            ExchangeType.HYPERLIQUID -> fetchHyperliquidCoins()
        }
    }

    suspend fun fetchCandles(
        exchange: ExchangeType,
        coin: CoinMarket,
        timeframe: Timeframe,
        limit: Int = 240
    ): List<Candle> = withContext(Dispatchers.IO) {
        rateLimiter.awaitSlot(exchange)
        when (exchange) {
            ExchangeType.BINANCE -> fetchBinanceCandles(coin.exchangeSymbol, timeframe, limit)
            ExchangeType.BYBIT -> fetchBybitCandles(coin.exchangeSymbol, timeframe, limit)
            ExchangeType.OKX -> fetchOkxCandles(coin.exchangeSymbol, timeframe, limit)
            ExchangeType.HYPERLIQUID -> fetchHyperliquidCandles(coin.exchangeSymbol, timeframe, limit)
        }
    }

    suspend fun fetchOrderBookSnapshot(
        exchange: ExchangeType,
        coin: CoinMarket,
        limit: Int = 50
    ): OrderBookSnapshot = withContext(Dispatchers.IO) {
        rateLimiter.awaitSlot(exchange)
        when (exchange) {
            ExchangeType.BINANCE -> fetchBinanceDepth(coin.exchangeSymbol, limit)
            ExchangeType.BYBIT -> fetchBybitDepth(coin.exchangeSymbol, limit)
            ExchangeType.OKX -> fetchOkxDepth(coin.exchangeSymbol, limit)
            ExchangeType.HYPERLIQUID -> fetchHyperliquidDepth(coin.exchangeSymbol)
        }
    }

    suspend fun fetchRecentTrades(
        exchange: ExchangeType,
        coin: CoinMarket,
        limit: Int = 250
    ): List<AggTrade> = withContext(Dispatchers.IO) {
        rateLimiter.awaitSlot(exchange)
        when (exchange) {
            ExchangeType.BINANCE -> fetchBinanceTrades(coin.exchangeSymbol, limit)
            ExchangeType.BYBIT -> fetchBybitTrades(coin.exchangeSymbol, limit.coerceAtMost(60))
            ExchangeType.OKX -> fetchOkxTrades(coin.exchangeSymbol, limit.coerceAtMost(100))
            ExchangeType.HYPERLIQUID -> emptyList()
        }
    }

    private fun executeGet(exchange: ExchangeType, url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "OrderFlowPro-Android/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 429 || response.code == 418) {
                val retryAfter = response.header("Retry-After")?.toLongOrNull() ?: 8L
                rateLimiter.reportRateLimited(exchange, retryAfter)
                throw IOException("${exchange.displayName} rate limited (${response.code})")
            }
            if (!response.isSuccessful) {
                throw IOException("${exchange.displayName} HTTP ${response.code}")
            }
            return response.body?.string() ?: throw IOException("Empty body from ${exchange.displayName}")
        }
    }

    private fun executePost(exchange: ExchangeType, url: String, jsonBody: String): String {
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .header("User-Agent", "OrderFlowPro-Android/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 429 || response.code == 418) {
                rateLimiter.reportRateLimited(exchange, 8L)
                throw IOException("${exchange.displayName} rate limited (${response.code})")
            }
            if (!response.isSuccessful) {
                throw IOException("${exchange.displayName} HTTP ${response.code}")
            }
            return response.body?.string() ?: throw IOException("Empty body from ${exchange.displayName}")
        }
    }

    // ---- BINANCE (data-api.binance.vision with api.binance.com fallback) ----

    private fun executeBinanceGet(pathAndQuery: String): String {
        return try {
            executeGet(ExchangeType.BINANCE, "https://data-api.binance.vision$pathAndQuery")
        } catch (e: Exception) {
            executeGet(ExchangeType.BINANCE, "https://api.binance.com$pathAndQuery")
        }
    }

    private fun fetchBinanceCoins(): List<CoinMarket> {
        val body = executeBinanceGet("/api/v3/ticker/24hr")
        val arr = JSONArray(body)
        val result = ArrayList<CoinMarket>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val symbol = obj.optString("symbol")
            if (symbol.isBlank()) continue
            val lastPrice = obj.optString("lastPrice").toDoubleOrNull() ?: continue
            if (lastPrice <= 0.0) continue
            val (base, quote) = splitQuoteAsset(symbol) ?: continue
            val quoteVol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
            val changePct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
            val high24h = obj.optString("highPrice").toDoubleOrNull() ?: lastPrice
            val low24h = obj.optString("lowPrice").toDoubleOrNull() ?: lastPrice
            result.add(
                CoinMarket(
                    symbol = "${base}${quote}",
                    baseAsset = base,
                    quoteAsset = quote,
                    name = CoinNameRegistry.resolveName(base),
                    lastPrice = lastPrice,
                    priceChangePercent24h = changePct,
                    quoteVolume24h = quoteVol,
                    high24h = high24h,
                    low24h = low24h,
                    exchange = ExchangeType.BINANCE,
                    exchangeSymbol = symbol
                )
            )
        }
        return result.sortedByDescending { it.quoteVolume24h }
    }

    private fun fetchBinanceCandles(symbol: String, tf: Timeframe, limit: Int): List<Candle> {
        val body = executeBinanceGet("/api/v3/klines?symbol=$symbol&interval=${tf.binanceInterval}&limit=$limit")
        val arr = JSONArray(body)
        val candles = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            if (row.length() < 10) continue
            val openTime = row.optLong(0)
            val open = row.optString(1).toDoubleOrNull() ?: continue
            val high = row.optString(2).toDoubleOrNull() ?: continue
            val low = row.optString(3).toDoubleOrNull() ?: continue
            val close = row.optString(4).toDoubleOrNull() ?: continue
            val volume = row.optString(5).toDoubleOrNull() ?: 0.0
            val closeTime = row.optLong(6)
            val tradeCount = row.optInt(8, 0)
            val takerBuyVol = row.optString(9).toDoubleOrNull() ?: (volume * 0.5)
            val sellVol = (volume - takerBuyVol).coerceAtLeast(0.0)
            candles.add(
                Candle(
                    openTime = openTime,
                    closeTime = closeTime,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = volume,
                    buyVolume = takerBuyVol,
                    sellVolume = sellVol,
                    tradeCount = tradeCount
                )
            )
        }
        return candles
    }

    private fun fetchBinanceDepth(symbol: String, limit: Int): OrderBookSnapshot {
        val body = executeBinanceGet("/api/v3/depth?symbol=$symbol&limit=$limit")
        val obj = JSONObject(body)
        return OrderBookSnapshot(
            timestamp = System.currentTimeMillis(),
            bids = parseLevelArray(obj.optJSONArray("bids")),
            asks = parseLevelArray(obj.optJSONArray("asks"))
        )
    }

    private fun fetchBinanceTrades(symbol: String, limit: Int): List<AggTrade> {
        val body = executeBinanceGet("/api/v3/aggTrades?symbol=$symbol&limit=$limit")
        val arr = JSONArray(body)
        val list = ArrayList<AggTrade>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val price = o.optString("p").toDoubleOrNull() ?: continue
            val qty = o.optString("q").toDoubleOrNull() ?: continue
            list.add(
                AggTrade(
                    id = o.optLong("a"),
                    price = price,
                    quantity = qty,
                    timestamp = o.optLong("T"),
                    isBuyerMaker = o.optBoolean("m")
                )
            )
        }
        return list
    }

    // ---- BYBIT ----

    private fun fetchBybitCoins(): List<CoinMarket> {
        val body = executeGet(ExchangeType.BYBIT, "https://api.bybit.com/v5/market/tickers?category=spot")
        val list = JSONObject(body).optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
        val result = ArrayList<CoinMarket>(list.length())
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val symbol = o.optString("symbol")
            val lastPrice = o.optString("lastPrice").toDoubleOrNull() ?: continue
            if (lastPrice <= 0.0) continue
            val (base, quote) = splitQuoteAsset(symbol) ?: continue
            val changePct = (o.optString("price24hPcnt").toDoubleOrNull() ?: 0.0) * 100.0
            val turnover = o.optString("turnover24h").toDoubleOrNull() ?: 0.0
            val high24h = o.optString("highPrice24h").toDoubleOrNull() ?: lastPrice
            val low24h = o.optString("lowPrice24h").toDoubleOrNull() ?: lastPrice
            result.add(
                CoinMarket(
                    symbol = "${base}${quote}",
                    baseAsset = base,
                    quoteAsset = quote,
                    name = CoinNameRegistry.resolveName(base),
                    lastPrice = lastPrice,
                    priceChangePercent24h = changePct,
                    quoteVolume24h = turnover,
                    high24h = high24h,
                    low24h = low24h,
                    exchange = ExchangeType.BYBIT,
                    exchangeSymbol = symbol
                )
            )
        }
        return result.sortedByDescending { it.quoteVolume24h }
    }

    private fun fetchBybitCandles(symbol: String, tf: Timeframe, limit: Int): List<Candle> {
        val url = "https://api.bybit.com/v5/market/kline?category=spot&symbol=$symbol&interval=${tf.bybitInterval}&limit=$limit"
        val body = executeGet(ExchangeType.BYBIT, url)
        val list = JSONObject(body).optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
        val candles = ArrayList<Candle>(list.length())
        for (i in 0 until list.length()) {
            val row = list.optJSONArray(i) ?: continue
            if (row.length() < 6) continue
            val openTime = row.optString(0).toLongOrNull() ?: continue
            val open = row.optString(1).toDoubleOrNull() ?: continue
            val high = row.optString(2).toDoubleOrNull() ?: continue
            val low = row.optString(3).toDoubleOrNull() ?: continue
            val close = row.optString(4).toDoubleOrNull() ?: continue
            val vol = row.optString(5).toDoubleOrNull() ?: 0.0
            val buyRatio = estimateBuyRatio(open, high, low, close)
            candles.add(
                Candle(
                    openTime = openTime,
                    closeTime = openTime + tf.durationMs - 1L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol,
                    buyVolume = vol * buyRatio,
                    sellVolume = vol * (1.0 - buyRatio)
                )
            )
        }
        return candles.sortedBy { it.openTime }
    }

    private fun fetchBybitDepth(symbol: String, limit: Int): OrderBookSnapshot {
        val url = "https://api.bybit.com/v5/market/orderbook?category=spot&symbol=$symbol&limit=$limit"
        val res = JSONObject(executeGet(ExchangeType.BYBIT, url)).optJSONObject("result")
        return OrderBookSnapshot(
            timestamp = System.currentTimeMillis(),
            bids = parseLevelArray(res?.optJSONArray("b")),
            asks = parseLevelArray(res?.optJSONArray("a"))
        )
    }

    private fun fetchBybitTrades(symbol: String, limit: Int): List<AggTrade> {
        val url = "https://api.bybit.com/v5/market/recent-trade?category=spot&symbol=$symbol&limit=$limit"
        val list = JSONObject(executeGet(ExchangeType.BYBIT, url))
            .optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
        val trades = ArrayList<AggTrade>(list.length())
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val price = o.optString("price").toDoubleOrNull() ?: continue
            val qty = o.optString("size").toDoubleOrNull() ?: continue
            val side = o.optString("side")
            trades.add(
                AggTrade(
                    id = o.optString("execId").hashCode().toLong(),
                    price = price,
                    quantity = qty,
                    timestamp = o.optString("time").toLongOrNull() ?: System.currentTimeMillis(),
                    isBuyerMaker = side.equals("Sell", ignoreCase = true)
                )
            )
        }
        return trades.sortedBy { it.timestamp }
    }

    // ---- OKX ----

    private fun fetchOkxCoins(): List<CoinMarket> {
        val body = executeGet(ExchangeType.OKX, "https://www.okx.com/api/v5/market/tickers?instType=SPOT")
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val result = ArrayList<CoinMarket>(data.length())
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val instId = o.optString("instId")
            val parts = instId.split("-")
            if (parts.size != 2) continue
            val base = parts[0]
            val quote = parts[1]
            val lastPrice = o.optString("last").toDoubleOrNull() ?: continue
            if (lastPrice <= 0.0) continue
            val open24h = o.optString("open24h").toDoubleOrNull() ?: lastPrice
            val changePct = if (open24h > 0.0) ((lastPrice - open24h) / open24h) * 100.0 else 0.0
            val quoteVol = o.optString("volCcy24h").toDoubleOrNull() ?: 0.0
            val high24h = o.optString("high24h").toDoubleOrNull() ?: lastPrice
            val low24h = o.optString("low24h").toDoubleOrNull() ?: lastPrice
            result.add(
                CoinMarket(
                    symbol = "${base}${quote}",
                    baseAsset = base,
                    quoteAsset = quote,
                    name = CoinNameRegistry.resolveName(base),
                    lastPrice = lastPrice,
                    priceChangePercent24h = changePct,
                    quoteVolume24h = quoteVol,
                    high24h = high24h,
                    low24h = low24h,
                    exchange = ExchangeType.OKX,
                    exchangeSymbol = instId
                )
            )
        }
        return result.sortedByDescending { it.quoteVolume24h }
    }

    private fun fetchOkxCandles(instId: String, tf: Timeframe, limit: Int): List<Candle> {
        val safeLimit = limit.coerceAtMost(300)
        val url = "https://www.okx.com/api/v5/market/candles?instId=$instId&bar=${tf.okxBar}&limit=$safeLimit"
        val data = JSONObject(executeGet(ExchangeType.OKX, url)).optJSONArray("data") ?: return emptyList()
        val candles = ArrayList<Candle>(data.length())
        for (i in 0 until data.length()) {
            val row = data.optJSONArray(i) ?: continue
            if (row.length() < 6) continue
            val openTime = row.optString(0).toLongOrNull() ?: continue
            val open = row.optString(1).toDoubleOrNull() ?: continue
            val high = row.optString(2).toDoubleOrNull() ?: continue
            val low = row.optString(3).toDoubleOrNull() ?: continue
            val close = row.optString(4).toDoubleOrNull() ?: continue
            val vol = row.optString(5).toDoubleOrNull() ?: 0.0
            val buyRatio = estimateBuyRatio(open, high, low, close)
            candles.add(
                Candle(
                    openTime = openTime,
                    closeTime = openTime + tf.durationMs - 1L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol,
                    buyVolume = vol * buyRatio,
                    sellVolume = vol * (1.0 - buyRatio)
                )
            )
        }
        return candles.sortedBy { it.openTime }
    }

    private fun fetchOkxDepth(instId: String, limit: Int): OrderBookSnapshot {
        val url = "https://www.okx.com/api/v5/market/books?instId=$instId&sz=$limit"
        val data = JSONObject(executeGet(ExchangeType.OKX, url)).optJSONArray("data")?.optJSONObject(0)
        return OrderBookSnapshot(
            timestamp = System.currentTimeMillis(),
            bids = parseLevelArray(data?.optJSONArray("bids")),
            asks = parseLevelArray(data?.optJSONArray("asks"))
        )
    }

    private fun fetchOkxTrades(instId: String, limit: Int): List<AggTrade> {
        val url = "https://www.okx.com/api/v5/market/trades?instId=$instId&limit=$limit"
        val data = JSONObject(executeGet(ExchangeType.OKX, url)).optJSONArray("data") ?: return emptyList()
        val trades = ArrayList<AggTrade>(data.length())
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val price = o.optString("px").toDoubleOrNull() ?: continue
            val qty = o.optString("sz").toDoubleOrNull() ?: continue
            val side = o.optString("side")
            trades.add(
                AggTrade(
                    id = o.optString("tradeId").toLongOrNull() ?: i.toLong(),
                    price = price,
                    quantity = qty,
                    timestamp = o.optString("ts").toLongOrNull() ?: System.currentTimeMillis(),
                    isBuyerMaker = side.equals("sell", ignoreCase = true)
                )
            )
        }
        return trades.sortedBy { it.timestamp }
    }

    // ---- HYPERLIQUID ----

    private fun fetchHyperliquidCoins(): List<CoinMarket> {
        val body = executePost(
            ExchangeType.HYPERLIQUID,
            "https://api.hyperliquid.xyz/info",
            """{"type":"metaAndAssetCtxs"}"""
        )
        val root = JSONArray(body)
        if (root.length() < 2) return emptyList()
        val universe = root.optJSONObject(0)?.optJSONArray("universe") ?: return emptyList()
        val ctxs = root.optJSONArray(1) ?: return emptyList()
        val count = minOf(universe.length(), ctxs.length())
        val result = ArrayList<CoinMarket>(count)
        for (i in 0 until count) {
            val meta = universe.optJSONObject(i) ?: continue
            val ctx = ctxs.optJSONObject(i) ?: continue
            val coinName = meta.optString("name")
            if (coinName.isBlank()) continue
            val markPx = ctx.optString("markPx").toDoubleOrNull()
                ?: ctx.optString("midPx").toDoubleOrNull()
                ?: continue
            if (markPx <= 0.0) continue
            val prevDayPx = ctx.optString("prevDayPx").toDoubleOrNull() ?: markPx
            val changePct = if (prevDayPx > 0.0) ((markPx - prevDayPx) / prevDayPx) * 100.0 else 0.0
            val dayVol = ctx.optString("dayNtlVlm").toDoubleOrNull() ?: 0.0
            result.add(
                CoinMarket(
                    symbol = "${coinName}USDT",
                    baseAsset = coinName,
                    quoteAsset = "USDC",
                    name = CoinNameRegistry.resolveName(coinName),
                    lastPrice = markPx,
                    priceChangePercent24h = changePct,
                    quoteVolume24h = dayVol,
                    high24h = markPx,
                    low24h = markPx,
                    exchange = ExchangeType.HYPERLIQUID,
                    exchangeSymbol = coinName
                )
            )
        }
        return result.sortedByDescending { it.quoteVolume24h }
    }

    private fun fetchHyperliquidCandles(coin: String, tf: Timeframe, limit: Int): List<Candle> {
        val endTime = System.currentTimeMillis()
        val intervalMs = if (tf == Timeframe.S1) 60_000L else tf.durationMs
        val startTime = endTime - intervalMs * limit
        val payload = JSONObject().apply {
            put("type", "candleSnapshot")
            put("req", JSONObject().apply {
                put("coin", coin)
                put("interval", tf.hyperliquidInterval)
                put("startTime", startTime)
                put("endTime", endTime)
            })
        }.toString()
        val body = executePost(ExchangeType.HYPERLIQUID, "https://api.hyperliquid.xyz/info", payload)
        val arr = JSONArray(body)
        val candles = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val openTime = o.optLong("t")
            val closeTime = o.optLong("T")
            val open = o.optString("o").toDoubleOrNull() ?: continue
            val high = o.optString("h").toDoubleOrNull() ?: continue
            val low = o.optString("l").toDoubleOrNull() ?: continue
            val close = o.optString("c").toDoubleOrNull() ?: continue
            val vol = o.optString("v").toDoubleOrNull() ?: 0.0
            val buyRatio = estimateBuyRatio(open, high, low, close)
            candles.add(
                Candle(
                    openTime = openTime,
                    closeTime = closeTime,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol,
                    buyVolume = vol * buyRatio,
                    sellVolume = vol * (1.0 - buyRatio),
                    tradeCount = o.optInt("n", 0)
                )
            )
        }
        return candles.sortedBy { it.openTime }
    }

    private fun fetchHyperliquidDepth(coin: String): OrderBookSnapshot {
        val payload = JSONObject().apply {
            put("type", "l2Book")
            put("coin", coin)
        }.toString()
        val obj = JSONObject(executePost(ExchangeType.HYPERLIQUID, "https://api.hyperliquid.xyz/info", payload))
        val levels = obj.optJSONArray("levels")
        val bids = parseHyperliquidLevels(levels?.optJSONArray(0))
        val asks = parseHyperliquidLevels(levels?.optJSONArray(1))
        return OrderBookSnapshot(
            timestamp = System.currentTimeMillis(),
            bids = bids,
            asks = asks
        )
    }

    // ---- Helpers ----

    private fun parseLevelArray(arr: JSONArray?): List<OrderBookLevel> {
        if (arr == null) return emptyList()
        val levels = ArrayList<OrderBookLevel>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val px = row.optString(0).toDoubleOrNull() ?: continue
            val sz = row.optString(1).toDoubleOrNull() ?: continue
            if (px > 0.0 && sz > 0.0) {
                levels.add(OrderBookLevel(px, sz))
            }
        }
        return levels
    }

    private fun parseHyperliquidLevels(arr: JSONArray?): List<OrderBookLevel> {
        if (arr == null) return emptyList()
        val levels = ArrayList<OrderBookLevel>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val px = o.optString("px").toDoubleOrNull() ?: continue
            val sz = o.optString("sz").toDoubleOrNull() ?: continue
            if (px > 0.0 && sz > 0.0) {
                levels.add(OrderBookLevel(px, sz))
            }
        }
        return levels
    }

    private fun splitQuoteAsset(symbol: String): Pair<String, String>? {
        val quotes = listOf("USDT", "USDC", "FDUSD", "BUSD", "USD", "BTC", "ETH", "EUR", "TRY")
        for (q in quotes) {
            if (symbol.endsWith(q) && symbol.length > q.length) {
                return symbol.removeSuffix(q) to q
            }
        }
        return null
    }

    private fun estimateBuyRatio(open: Double, high: Double, low: Double, close: Double): Double {
        val range = (high - low).coerceAtLeast(1e-12)
        val closePosition = ((close - low) / range).coerceIn(0.08, 0.92)
        val bodyBias = if (close >= open) 0.08 else -0.08
        return (closePosition + bodyBias).coerceIn(0.1, 0.9)
    }
}
