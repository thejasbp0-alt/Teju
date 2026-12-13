package com.example.domain.engine

import com.example.domain.model.AggTrade
import com.example.domain.model.BigTradeBubble
import com.example.domain.model.Candle
import com.example.domain.model.FootprintCandle
import com.example.domain.model.FootprintCell
import com.example.domain.model.HeatmapSlice
import com.example.domain.model.OrderBookSnapshot
import com.example.domain.model.PriceFormatter
import com.example.domain.model.VolumeProfileBin
import com.example.domain.model.VolumeProfileResult
import com.example.domain.model.VolumeProfileSession
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

object OrderFlowAggregator {

    /**
     * Builds Footprint candles combining live recorded per-price-level trade ticks
     * with candle OHLC + taker buy/sell volume distribution for historical bars.
     */
    fun buildFootprintCandles(
        candles: List<Candle>,
        liveTradesByCandle: Map<Long, List<AggTrade>>,
        tickMultiplier: Int,
        imbalanceRatio: Double
    ): List<FootprintCandle> {
        if (candles.isEmpty()) return emptyList()
        val refPrice = candles.last().close
        val baseTick = PriceFormatter.suggestTickSize(refPrice, tickMultiplier)
        var cumulativeDelta = 0.0

        return candles.takeLast(60).map { candle ->
            val range = (candle.high - candle.low).coerceAtLeast(baseTick)
            // Keep bucket count readable (between 4 and 18 levels per candle)
            val effectiveTick = max(baseTick, roundNiceTick(range / 14.0, baseTick))
            val bucketMap = sortedMapOf<Double, Pair<Double, Double>>() // price -> (sell, buy)

            val trades = liveTradesByCandle[candle.openTime]
            if (!trades.isNullOrEmpty()) {
                for (t in trades) {
                    val bucket = quantizePrice(t.price, effectiveTick)
                    val cur = bucketMap[bucket] ?: (0.0 to 0.0)
                    bucketMap[bucket] = if (t.isBuy) {
                        cur.first to (cur.second + t.quantity)
                    } else {
                        (cur.first + t.quantity) to cur.second
                    }
                }
            }

            // If historical candle has fewer live ticks than total kline volume, distribute remaining
            // kline buyVolume / sellVolume across the candle's real OHLC range weighted toward body
            val recordedBuy = bucketMap.values.sumOf { it.second }
            val recordedSell = bucketMap.values.sumOf { it.first }
            val remBuy = (candle.buyVolume - recordedBuy).coerceAtLeast(0.0)
            val remSell = (candle.sellVolume - recordedSell).coerceAtLeast(0.0)

            if (remBuy + remSell > 0.0 || bucketMap.isEmpty()) {
                val lowBucket = quantizePrice(candle.low, effectiveTick)
                val highBucket = quantizePrice(candle.high, effectiveTick)
                val steps = ((highBucket - lowBucket) / effectiveTick).toInt().coerceIn(0, 18)
                val bodyLow = min(candle.open, candle.close)
                val bodyHigh = max(candle.open, candle.close)
                val weights = DoubleArray(steps + 1)
                var weightSum = 0.0
                for (s in 0..steps) {
                    val px = lowBucket + s * effectiveTick
                    val inBody = px in bodyLow..bodyHigh
                    val closeProximity = 1.0 - (abs(px - candle.close) / range).coerceIn(0.0, 1.0)
                    val w = (if (inBody) 2.2 else 0.7) + closeProximity * 1.1
                    weights[s] = w
                    weightSum += w
                }
                val safeSum = weightSum.coerceAtLeast(1e-9)
                for (s in 0..steps) {
                    val px = quantizePrice(lowBucket + s * effectiveTick, effectiveTick)
                    val frac = weights[s] / safeSum
                    // Upper levels bias slightly toward asks (buys), lower levels toward bids (sells)
                    val posFrac = if (steps > 0) s.toDouble() / steps.toDouble() else 0.5
                    val buyWeight = frac * (0.75 + 0.5 * posFrac)
                    val sellWeight = frac * (1.25 - 0.5 * posFrac)
                    val cur = bucketMap[px] ?: (0.0 to 0.0)
                    bucketMap[px] = (cur.first + remSell * sellWeight) to (cur.second + remBuy * buyWeight)
                }
            }

            val sortedPrices = bucketMap.keys.toList() // ascending
            var pocPrice = candle.close
            var maxCellVol = -1.0
            for (px in sortedPrices) {
                val pair = bucketMap[px] ?: continue
                val total = pair.first + pair.second
                if (total > maxCellVol) {
                    maxCellVol = total
                    pocPrice = px
                }
            }

            // Diagonal imbalance comparison (ask[i] vs bid[i-1], bid[i] vs ask[i+1])
            val cells = sortedPrices.mapIndexed { idx, px ->
                val (sell, buy) = bucketMap[px] ?: (0.0 to 0.0)
                val belowSell = if (idx > 0) (bucketMap[sortedPrices[idx - 1]]?.first ?: 0.0) else 0.0
                val aboveBuy = if (idx < sortedPrices.lastIndex) (bucketMap[sortedPrices[idx + 1]]?.second ?: 0.0) else 0.0

                val isBuyImb = buy > 0.0 && (belowSell <= 0.0 && buy >= maxCellVol * 0.35 || (belowSell > 0.0 && buy >= belowSell * imbalanceRatio))
                val isSellImb = sell > 0.0 && (aboveBuy <= 0.0 && sell >= maxCellVol * 0.35 || (aboveBuy > 0.0 && sell >= aboveBuy * imbalanceRatio))

                FootprintCell(
                    priceLevel = px,
                    sellVolume = sell,
                    buyVolume = buy,
                    isBuyImbalance = isBuyImb,
                    isSellImbalance = isSellImb,
                    isPoc = abs(px - pocPrice) < effectiveTick * 0.25
                )
            }

            val totalBuy = cells.sumOf { it.buyVolume }
            val totalSell = cells.sumOf { it.sellVolume }
            val delta = totalBuy - totalSell
            cumulativeDelta += delta

            FootprintCandle(
                openTime = candle.openTime,
                closeTime = candle.closeTime,
                open = candle.open,
                high = candle.high,
                low = candle.low,
                close = candle.close,
                tickSize = effectiveTick,
                levels = cells,
                pocPrice = pocPrice,
                totalBuyVolume = totalBuy,
                totalSellVolume = totalSell,
                delta = delta,
                cumulativeDelta = cumulativeDelta
            )
        }
    }

    /**
     * Computes horizontal Volume Profile (Buy/Sell split, POC, VAH/VAL 70% Value Area)
     * across the selected session range.
     */
    fun computeVolumeProfile(
        candles: List<Candle>,
        session: VolumeProfileSession,
        visibleStartIndex: Int = 0,
        visibleEndIndex: Int = candles.lastIndex,
        binCount: Int = 42
    ): VolumeProfileResult? {
        if (candles.isEmpty()) return null
        val now = candles.last().closeTime
        val scoped = when (session) {
            VolumeProfileSession.VISIBLE -> {
                val s = visibleStartIndex.coerceIn(0, candles.lastIndex)
                val e = visibleEndIndex.coerceIn(s, candles.lastIndex)
                candles.subList(s, e + 1)
            }
            VolumeProfileSession.DAY -> {
                val cutoff = now - 86_400_000L
                candles.filter { it.openTime >= cutoff }.ifEmpty { candles }
            }
            VolumeProfileSession.WEEK -> {
                val cutoff = now - 7L * 86_400_000L
                candles.filter { it.openTime >= cutoff }.ifEmpty { candles }
            }
        }
        if (scoped.isEmpty()) return null

        val minPrice = scoped.minOf { it.low }
        val maxPrice = scoped.maxOf { it.high }
        val range = (maxPrice - minPrice).coerceAtLeast(1e-9)
        val safeBins = binCount.coerceIn(16, 72)
        val binStep = range / safeBins

        val buyBins = DoubleArray(safeBins)
        val sellBins = DoubleArray(safeBins)

        for (c in scoped) {
            val startBin = floor((c.low - minPrice) / binStep).toInt().coerceIn(0, safeBins - 1)
            val endBin = floor((c.high - minPrice) / binStep).toInt().coerceIn(startBin, safeBins - 1)
            val span = (endBin - startBin + 1).coerceAtLeast(1)
            val perBinBuy = c.buyVolume / span
            val perBinSell = c.sellVolume / span
            for (b in startBin..endBin) {
                buyBins[b] += perBinBuy
                sellBins[b] += perBinSell
            }
        }

        val totals = DoubleArray(safeBins) { buyBins[it] + sellBins[it] }
        val totalVol = totals.sum()
        if (totalVol <= 0.0) return null

        var pocIndex = 0
        var maxVol = -1.0
        for (i in 0 until safeBins) {
            if (totals[i] > maxVol) {
                maxVol = totals[i]
                pocIndex = i
            }
        }

        // Expand outward from POC until 70% of total volume is captured (standard Market Profile VA)
        val targetVaVol = totalVol * 0.70
        var vaVol = totals[pocIndex]
        var lowIdx = pocIndex
        var highIdx = pocIndex

        while (vaVol < targetVaVol && (lowIdx > 0 || highIdx < safeBins - 1)) {
            val nextLowVol = if (lowIdx > 0) totals[lowIdx - 1] else -1.0
            val nextHighVol = if (highIdx < safeBins - 1) totals[highIdx + 1] else -1.0
            if (nextHighVol >= nextLowVol && highIdx < safeBins - 1) {
                highIdx++
                vaVol += totals[highIdx]
            } else if (lowIdx > 0) {
                lowIdx--
                vaVol += totals[lowIdx]
            } else {
                break
            }
        }

        val bins = (0 until safeBins).map { i ->
            val pLow = minPrice + i * binStep
            val pHigh = pLow + binStep
            VolumeProfileBin(
                priceLow = pLow,
                priceHigh = pHigh,
                priceMid = (pLow + pHigh) * 0.5,
                buyVolume = buyBins[i],
                sellVolume = sellBins[i],
                isPoc = i == pocIndex,
                inValueArea = i in lowIdx..highIdx
            )
        }

        return VolumeProfileResult(
            bins = bins,
            pocPrice = bins[pocIndex].priceMid,
            vahPrice = bins[highIdx].priceHigh,
            valPrice = bins[lowIdx].priceLow,
            totalVolume = totalVol,
            totalBuyVolume = buyBins.sum(),
            totalSellVolume = sellBins.sum(),
            maxBinVolume = maxVol.coerceAtLeast(1e-9),
            session = session
        )
    }

    fun filterBigTrades(trades: List<AggTrade>, thresholdUsd: Double): List<BigTradeBubble> {
        if (trades.isEmpty()) return emptyList()
        return trades.asSequence()
            .filter { it.notionalUsd >= thresholdUsd }
            .map {
                BigTradeBubble(
                    id = it.id,
                    timestamp = it.timestamp,
                    price = it.price,
                    quantity = it.quantity,
                    notionalUsd = it.notionalUsd,
                    isBuy = it.isBuy
                )
            }
            .toList()
    }

    private fun quantizePrice(price: Double, tick: Double): Double {
        return round(price / tick) * tick
    }

    private fun roundNiceTick(raw: Double, minTick: Double): Double {
        if (raw <= minTick) return minTick
        val factor = (raw / minTick).toInt().coerceAtLeast(1)
        val nice = when {
            factor <= 1 -> 1
            factor <= 2 -> 2
            factor <= 5 -> 5
            factor <= 10 -> 10
            factor <= 25 -> 25
            factor <= 50 -> 50
            else -> ((factor + 9) / 10) * 10
        }
        return minTick * nice
    }
}

/**
 * Thread-safe bounded ring buffer recording live order book snapshots and trade prints
 * for the Bookmap Heatmap view (also shared with HeatmapRecorderService in background).
 */
class HeatmapRecorderBuffer(private val maxSlices: Int = 420) {
    private val lock = Any()
    private val slices = ArrayDeque<HeatmapSlice>(maxSlices + 1)
    private val pendingTrades = ArrayList<AggTrade>(64)
    private var latestBook: OrderBookSnapshot? = null
    private var maxLiquidity = 1.0

    @Volatile
    var isRecording: Boolean = true

    fun clear() {
        synchronized(lock) {
            slices.clear()
            pendingTrades.clear()
            latestBook = null
            maxLiquidity = 1.0
        }
    }

    fun recordTrade(trade: AggTrade) {
        if (!isRecording) return
        synchronized(lock) {
            pendingTrades.add(trade)
            if (pendingTrades.size > 200) {
                pendingTrades.removeAt(0)
            }
        }
    }

    fun recordDepthSnapshot(book: OrderBookSnapshot): Pair<List<HeatmapSlice>, Double> {
        synchronized(lock) {
            latestBook = book
            if (isRecording) {
                val tradesSnapshot = if (pendingTrades.isEmpty()) emptyList() else pendingTrades.toList()
                pendingTrades.clear()
                val slice = HeatmapSlice(
                    timestamp = book.timestamp,
                    midPrice = book.midPrice,
                    bestBid = book.bestBid,
                    bestAsk = book.bestAsk,
                    bidLevels = book.bids.take(28),
                    askLevels = book.asks.take(28),
                    trades = tradesSnapshot
                )
                slices.addLast(slice)
                if (slices.size > maxSlices) {
                    slices.removeFirst()
                }
                val sliceMax = maxOf(
                    slice.bidLevels.maxOfOrNull { it.quantity } ?: 0.0,
                    slice.askLevels.maxOfOrNull { it.quantity } ?: 0.0
                )
                // Smooth peak decay so heatmap contrast stays vivid over time
                maxLiquidity = maxOf(sliceMax, maxLiquidity * 0.996).coerceAtLeast(1e-6)
            }
            return slices.toList() to maxLiquidity
        }
    }

    fun snapshot(): Triple<List<HeatmapSlice>, OrderBookSnapshot?, Double> {
        synchronized(lock) {
            return Triple(slices.toList(), latestBook, maxLiquidity)
        }
    }
}
