package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.ComputedIndicator
import com.example.domain.model.HorizontalLevel
import com.example.domain.model.IndicatorBandFill
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorHistogramSeries
import com.example.domain.model.IndicatorLineSeries
import com.example.domain.model.IndicatorType
import com.example.domain.model.VolumeProfileSession
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin technical indicator computation engine.
 * Designed to execute strictly off the main thread (Dispatchers.Default).
 */
object IndicatorEngine {

    fun computeAll(
        candles: List<Candle>,
        configs: List<IndicatorConfig>
    ): List<ComputedIndicator> {
        if (candles.isEmpty()) return emptyList()
        return configs.filter { it.enabled }.map { config ->
            computeSingle(candles, config)
        }
    }

    fun computeSingle(candles: List<Candle>, config: IndicatorConfig): ComputedIndicator {
        val closes = candles.map { it.close }
        val highs = candles.map { it.high }
        val lows = candles.map { it.low }
        val volumes = candles.map { it.volume }
        val p = config.params

        return when (config.type) {
            IndicatorType.SMA -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(1)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("SMA($period)", sma(closes, period), config.colorArgb))
                )
            }

            IndicatorType.EMA -> {
                val period = (p["period"] ?: 21.0).toInt().coerceAtLeast(1)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("EMA($period)", ema(closes, period), config.colorArgb))
                )
            }

            IndicatorType.WMA -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(1)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("WMA($period)", wma(closes, period), config.colorArgb))
                )
            }

            IndicatorType.VWAP -> {
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("VWAP", vwap(candles), config.colorArgb))
                )
            }

            IndicatorType.SUPERTREND -> {
                val period = (p["period"] ?: 10.0).toInt().coerceAtLeast(2)
                val mult = (p["multiplier"] ?: 3.0).coerceAtLeast(0.5)
                val (line, isUp) = supertrend(candles, period, mult)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("Supertrend", line, config.colorArgb)),
                    supertrendDirection = isUp
                )
            }

            IndicatorType.ICHIMOKU -> {
                val tenkanP = (p["tenkan"] ?: 9.0).toInt().coerceAtLeast(2)
                val kijunP = (p["kijun"] ?: 26.0).toInt().coerceAtLeast(2)
                val senkouBP = (p["senkouB"] ?: 52.0).toInt().coerceAtLeast(2)
                val tenkan = midpoint(highs, lows, tenkanP)
                val kijun = midpoint(highs, lows, kijunP)
                val spanA = List(candles.size) { i ->
                    val t = tenkan[i]
                    val k = kijun[i]
                    if (t != null && k != null) (t + k) * 0.5 else null
                }
                val spanB = midpoint(highs, lows, senkouBP)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("Tenkan", tenkan, 0xFF38BDF8),
                        IndicatorLineSeries("Kijun", kijun, 0xFFF59E0B),
                        IndicatorLineSeries("Span A", spanA, 0xFF00E676, isDashed = true),
                        IndicatorLineSeries("Span B", spanB, 0xFFFF3B5C, isDashed = true)
                    ),
                    bandFill = IndicatorBandFill(
                        upper = spanA,
                        lower = spanB,
                        bullishColorArgb = 0x2600E676,
                        bearishColorArgb = 0x26FF3B5C
                    )
                )
            }

            IndicatorType.PARABOLIC_SAR -> {
                val step = (p["step"] ?: 0.02).coerceIn(0.005, 0.2)
                val maxStep = (p["maxStep"] ?: 0.2).coerceIn(step, 0.5)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries(
                            "PSAR",
                            parabolicSar(highs, lows, step, maxStep),
                            config.colorArgb,
                            isDots = true
                        )
                    )
                )
            }

            IndicatorType.ADX -> {
                val period = (p["period"] ?: 14.0).toInt().coerceAtLeast(2)
                val (adxLine, plusDi, minusDi) = adx(candles, period)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("ADX", adxLine, config.colorArgb),
                        IndicatorLineSeries("+DI", plusDi, 0xFF00E676),
                        IndicatorLineSeries("-DI", minusDi, 0xFFFF3B5C)
                    ),
                    guideLines = listOf(20.0, 40.0)
                )
            }

            IndicatorType.RSI -> {
                val period = (p["period"] ?: 14.0).toInt().coerceAtLeast(2)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("RSI($period)", rsi(closes, period), config.colorArgb)),
                    guideLines = listOf(30.0, 50.0, 70.0)
                )
            }

            IndicatorType.MACD -> {
                val fast = (p["fast"] ?: 12.0).toInt().coerceAtLeast(2)
                val slow = (p["slow"] ?: 26.0).toInt().coerceAtLeast(fast + 1)
                val sig = (p["signal"] ?: 9.0).toInt().coerceAtLeast(2)
                val (macdLine, signalLine, hist) = macd(closes, fast, slow, sig)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("MACD", macdLine, config.colorArgb),
                        IndicatorLineSeries("Signal", signalLine, 0xFFF59E0B)
                    ),
                    histograms = listOf(IndicatorHistogramSeries("Hist", hist)),
                    guideLines = listOf(0.0)
                )
            }

            IndicatorType.STOCHASTIC -> {
                val kPeriod = (p["kPeriod"] ?: 14.0).toInt().coerceAtLeast(2)
                val dPeriod = (p["dPeriod"] ?: 3.0).toInt().coerceAtLeast(1)
                val (kLine, dLine) = stochastic(highs, lows, closes, kPeriod, dPeriod)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("%K", kLine, config.colorArgb),
                        IndicatorLineSeries("%D", dLine, 0xFFF59E0B)
                    ),
                    guideLines = listOf(20.0, 80.0)
                )
            }

            IndicatorType.STOCH_RSI -> {
                val rsiP = (p["rsiPeriod"] ?: 14.0).toInt().coerceAtLeast(2)
                val stochP = (p["stochPeriod"] ?: 14.0).toInt().coerceAtLeast(2)
                val kSmooth = (p["kSmooth"] ?: 3.0).toInt().coerceAtLeast(1)
                val dSmooth = (p["dSmooth"] ?: 3.0).toInt().coerceAtLeast(1)
                val (kLine, dLine) = stochRsi(closes, rsiP, stochP, kSmooth, dSmooth)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("K", kLine, config.colorArgb),
                        IndicatorLineSeries("D", dLine, 0xFFF59E0B)
                    ),
                    guideLines = listOf(20.0, 80.0)
                )
            }

            IndicatorType.CCI -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(2)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("CCI($period)", cci(candles, period), config.colorArgb)),
                    guideLines = listOf(-100.0, 0.0, 100.0)
                )
            }

            IndicatorType.WILLIAMS_R -> {
                val period = (p["period"] ?: 14.0).toInt().coerceAtLeast(2)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("W%R($period)", williamsR(highs, lows, closes, period), config.colorArgb)),
                    guideLines = listOf(-80.0, -50.0, -20.0)
                )
            }

            IndicatorType.ROC -> {
                val period = (p["period"] ?: 12.0).toInt().coerceAtLeast(1)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("ROC($period)", roc(closes, period), config.colorArgb)),
                    guideLines = listOf(0.0)
                )
            }

            IndicatorType.BOLLINGER_BANDS -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(2)
                val stdMult = (p["stdDev"] ?: 2.0).coerceAtLeast(0.5)
                val (upper, mid, lower) = bollingerBands(closes, period, stdMult)
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("Upper", upper, config.colorArgb),
                        IndicatorLineSeries("Basis", mid, 0xFFF59E0B, isDashed = true),
                        IndicatorLineSeries("Lower", lower, config.colorArgb)
                    ),
                    bandFill = IndicatorBandFill(
                        upper = upper,
                        lower = lower,
                        bullishColorArgb = 0x1A38BDF8,
                        bearishColorArgb = 0x1A38BDF8
                    )
                )
            }

            IndicatorType.ATR -> {
                val period = (p["period"] ?: 14.0).toInt().coerceAtLeast(2)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("ATR($period)", atr(candles, period), config.colorArgb))
                )
            }

            IndicatorType.KELTNER -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(2)
                val atrP = (p["atrPeriod"] ?: 10.0).toInt().coerceAtLeast(2)
                val mult = (p["multiplier"] ?: 2.0).coerceAtLeast(0.5)
                val basis = ema(closes, period)
                val atrVals = atr(candles, atrP)
                val upper = List(candles.size) { i ->
                    val b = basis[i]
                    val a = atrVals[i]
                    if (b != null && a != null) b + a * mult else null
                }
                val lower = List(candles.size) { i ->
                    val b = basis[i]
                    val a = atrVals[i]
                    if (b != null && a != null) b - a * mult else null
                }
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("KC Upper", upper, config.colorArgb),
                        IndicatorLineSeries("KC Basis", basis, 0xFFE2E8F0, isDashed = true),
                        IndicatorLineSeries("KC Lower", lower, config.colorArgb)
                    ),
                    bandFill = IndicatorBandFill(upper, lower, 0x1A818CF8, 0x1A818CF8)
                )
            }

            IndicatorType.DONCHIAN -> {
                val period = (p["period"] ?: 20.0).toInt().coerceAtLeast(2)
                val upper = rollingMax(highs, period)
                val lower = rollingMin(lows, period)
                val mid = List(candles.size) { i ->
                    val u = upper[i]
                    val l = lower[i]
                    if (u != null && l != null) (u + l) * 0.5 else null
                }
                ComputedIndicator(
                    config = config,
                    lines = listOf(
                        IndicatorLineSeries("DC High", upper, config.colorArgb),
                        IndicatorLineSeries("DC Mid", mid, 0xFF94A3B8, isDashed = true),
                        IndicatorLineSeries("DC Low", lower, config.colorArgb)
                    ),
                    bandFill = IndicatorBandFill(upper, lower, 0x182DD4BF, 0x182DD4BF)
                )
            }

            IndicatorType.OBV -> {
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("OBV", obv(closes, volumes), config.colorArgb))
                )
            }

            IndicatorType.CVD -> {
                val cvdValues = ArrayList<Double?>(candles.size)
                var running = 0.0
                for (c in candles) {
                    running += c.delta
                    cvdValues.add(running)
                }
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("CVD", cvdValues, config.colorArgb)),
                    histograms = listOf(
                        IndicatorHistogramSeries("Delta", candles.map { it.delta })
                    ),
                    guideLines = listOf(0.0)
                )
            }

            IndicatorType.MFI -> {
                val period = (p["period"] ?: 14.0).toInt().coerceAtLeast(2)
                ComputedIndicator(
                    config = config,
                    lines = listOf(IndicatorLineSeries("MFI($period)", mfi(candles, period), config.colorArgb)),
                    guideLines = listOf(20.0, 50.0, 80.0)
                )
            }

            IndicatorType.VOLUME_PROFILE_OVERLAY -> {
                val bins = (p["bins"] ?: 36.0).toInt().coerceIn(16, 64)
                val vp = OrderFlowAggregator.computeVolumeProfile(
                    candles = candles,
                    session = VolumeProfileSession.VISIBLE,
                    binCount = bins
                )
                ComputedIndicator(
                    config = config,
                    volumeProfileOverlay = vp
                )
            }

            IndicatorType.FIBONACCI -> {
                val lookback = (p["lookback"] ?: 80.0).toInt().coerceIn(10, candles.size)
                val slice = candles.takeLast(lookback)
                val swingHigh = slice.maxOf { it.high }
                val swingLow = slice.minOf { it.low }
                val diff = swingHigh - swingLow
                val ratios = listOf(
                    0.0 to "Fib 0.0%",
                    0.236 to "Fib 23.6%",
                    0.382 to "Fib 38.2%",
                    0.5 to "Fib 50.0%",
                    0.618 to "Fib 61.8%",
                    0.786 to "Fib 78.6%",
                    1.0 to "Fib 100%"
                )
                val levels = ratios.map { (r, label) ->
                    val price = swingHigh - diff * r
                    val col = when (r) {
                        0.618, 0.5 -> 0xFFF59E0B
                        0.0, 1.0 -> 0xFF94A3B8
                        else -> config.colorArgb
                    }
                    HorizontalLevel(label, price, col, isDashed = r != 0.618)
                }
                ComputedIndicator(config = config, levels = levels)
            }

            IndicatorType.PIVOT_POINTS -> {
                val lookback = min(24, candles.size)
                val slice = candles.takeLast(lookback)
                val h = slice.maxOf { it.high }
                val l = slice.minOf { it.low }
                val c = slice.last().close
                val pivot = (h + l + c) / 3.0
                val r1 = 2 * pivot - l
                val s1 = 2 * pivot - h
                val r2 = pivot + (h - l)
                val s2 = pivot - (h - l)
                val r3 = h + 2 * (pivot - l)
                val s3 = l - 2 * (h - pivot)
                ComputedIndicator(
                    config = config,
                    levels = listOf(
                        HorizontalLevel("R3", r3, 0xFFFF3B5C),
                        HorizontalLevel("R2", r2, 0xFFFF6B81),
                        HorizontalLevel("R1", r1, 0xFFFB7185),
                        HorizontalLevel("P", pivot, 0xFFF59E0B, isDashed = false),
                        HorizontalLevel("S1", s1, 0xFF34D399),
                        HorizontalLevel("S2", s2, 0xFF10B981),
                        HorizontalLevel("S3", s3, 0xFF00E676)
                    )
                )
            }

            IndicatorType.SUPPORT_RESISTANCE -> {
                val strength = (p["strength"] ?: 3.0).toInt().coerceIn(2, 8)
                val levels = detectSupportResistance(candles, strength)
                ComputedIndicator(config = config, levels = levels)
            }
        }
    }

    // ---- Pure Mathematical Functions ----

    fun sma(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period || period <= 0) return out
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period || period <= 0) return out
        val k = 2.0 / (period + 1.0)
        var prev = values.subList(0, period).average()
        out[period - 1] = prev
        for (i in period until values.size) {
            prev = values[i] * k + prev * (1.0 - k)
            out[i] = prev
        }
        return out
    }

    fun wma(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period || period <= 0) return out
        val denom = period * (period + 1) / 2.0
        for (i in period - 1 until values.size) {
            var sum = 0.0
            for (w in 1..period) {
                sum += values[i - period + w] * w
            }
            out[i] = sum / denom
        }
        return out
    }

    fun vwap(candles: List<Candle>): List<Double?> {
        val out = ArrayList<Double?>(candles.size)
        var cumPv = 0.0
        var cumVol = 0.0
        for (c in candles) {
            val vol = c.volume.coerceAtLeast(1e-9)
            cumPv += c.typicalPrice * vol
            cumVol += vol
            out.add(cumPv / cumVol)
        }
        return out
    }

    fun atr(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        if (candles.size < period + 1) return out
        val tr = DoubleArray(candles.size)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until candles.size) {
            val prevClose = candles[i - 1].close
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - prevClose), abs(candles[i].low - prevClose))
            )
        }
        var sum = 0.0
        for (i in 0 until period) sum += tr[i]
        var prevAtr = sum / period
        out[period - 1] = prevAtr
        for (i in period until candles.size) {
            prevAtr = (prevAtr * (period - 1) + tr[i]) / period
            out[i] = prevAtr
        }
        return out
    }

    fun supertrend(candles: List<Candle>, period: Int, mult: Double): Pair<List<Double?>, List<Boolean?>> {
        val atrVals = atr(candles, period)
        val line = MutableList<Double?>(candles.size) { null }
        val isUp = MutableList<Boolean?>(candles.size) { null }
        val finalUpper = DoubleArray(candles.size)
        val finalLower = DoubleArray(candles.size)
        var trendUp = true

        for (i in candles.indices) {
            val a = atrVals[i] ?: continue
            val hl2 = (candles[i].high + candles[i].low) * 0.5
            val basicUpper = hl2 + mult * a
            val basicLower = hl2 - mult * a

            if (i == 0 || atrVals[i - 1] == null) {
                finalUpper[i] = basicUpper
                finalLower[i] = basicLower
                trendUp = candles[i].close >= hl2
            } else {
                val prevClose = candles[i - 1].close
                finalUpper[i] = if (basicUpper < finalUpper[i - 1] || prevClose > finalUpper[i - 1]) basicUpper else finalUpper[i - 1]
                finalLower[i] = if (basicLower > finalLower[i - 1] || prevClose < finalLower[i - 1]) basicLower else finalLower[i - 1]
                trendUp = when {
                    trendUp && candles[i].close < finalLower[i] -> false
                    !trendUp && candles[i].close > finalUpper[i] -> true
                    else -> trendUp
                }
            }
            isUp[i] = trendUp
            line[i] = if (trendUp) finalLower[i] else finalUpper[i]
        }
        return line to isUp
    }

    fun parabolicSar(highs: List<Double>, lows: List<Double>, step: Double, maxStep: Double): List<Double?> {
        val n = highs.size
        val out = MutableList<Double?>(n) { null }
        if (n < 3) return out
        var isUp = highs[1] >= highs[0]
        var af = step
        var ep = if (isUp) highs[1] else lows[1]
        var sar = if (isUp) lows[0] else highs[0]
        out[1] = sar

        for (i in 2 until n) {
            sar += af * (ep - sar)
            if (isUp) {
                sar = min(sar, min(lows[i - 1], lows[i - 2]))
                if (lows[i] < sar) {
                    isUp = false
                    sar = ep
                    ep = lows[i]
                    af = step
                } else if (highs[i] > ep) {
                    ep = highs[i]
                    af = min(maxStep, af + step)
                }
            } else {
                sar = max(sar, max(highs[i - 1], highs[i - 2]))
                if (highs[i] > sar) {
                    isUp = true
                    sar = ep
                    ep = highs[i]
                    af = step
                } else if (lows[i] < ep) {
                    ep = lows[i]
                    af = min(maxStep, af + step)
                }
            }
            out[i] = sar
        }
        return out
    }

    fun rsi(closes: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(closes.size) { null }
        if (closes.size <= period) return out
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)

        for (i in period + 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
        }
        return out
    }

    fun macd(closes: List<Double>, fast: Int, slow: Int, signal: Int): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val fastEma = ema(closes, fast)
        val slowEma = ema(closes, slow)
        val macdLine = List(closes.size) { i ->
            val f = fastEma[i]
            val s = slowEma[i]
            if (f != null && s != null) f - s else null
        }
        val nonNullStart = macdLine.indexOfFirst { it != null }
        val signalLine = MutableList<Double?>(closes.size) { null }
        if (nonNullStart >= 0) {
            val tail = macdLine.drop(nonNullStart).map { it ?: 0.0 }
            val sigTail = ema(tail, signal)
            for (j in sigTail.indices) {
                signalLine[nonNullStart + j] = sigTail[j]
            }
        }
        val hist = List(closes.size) { i ->
            val m = macdLine[i]
            val s = signalLine[i]
            if (m != null && s != null) m - s else null
        }
        return Triple(macdLine, signalLine, hist)
    }

    fun stochastic(
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        kPeriod: Int,
        dPeriod: Int
    ): Pair<List<Double?>, List<Double?>> {
        val kRaw = MutableList<Double?>(closes.size) { null }
        for (i in kPeriod - 1 until closes.size) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in i - kPeriod + 1..i) {
                if (highs[j] > hh) hh = highs[j]
                if (lows[j] < ll) ll = lows[j]
            }
            val span = (hh - ll).coerceAtLeast(1e-12)
            kRaw[i] = ((closes[i] - ll) / span) * 100.0
        }
        val dLine = smaNullable(kRaw, dPeriod)
        return kRaw to dLine
    }

    fun stochRsi(
        closes: List<Double>,
        rsiPeriod: Int,
        stochPeriod: Int,
        kSmooth: Int,
        dSmooth: Int
    ): Pair<List<Double?>, List<Double?>> {
        val rsiVals = rsi(closes, rsiPeriod)
        val raw = MutableList<Double?>(closes.size) { null }
        for (i in closes.indices) {
            if (i < rsiPeriod + stochPeriod - 1) continue
            var minR = Double.POSITIVE_INFINITY
            var maxR = Double.NEGATIVE_INFINITY
            var valid = true
            for (j in i - stochPeriod + 1..i) {
                val r = rsiVals[j]
                if (r == null) {
                    valid = false
                    break
                }
                if (r < minR) minR = r
                if (r > maxR) maxR = r
            }
            if (valid) {
                val cur = rsiVals[i]!!
                val span = (maxR - minR).coerceAtLeast(1e-9)
                raw[i] = ((cur - minR) / span) * 100.0
            }
        }
        val kLine = smaNullable(raw, kSmooth)
        val dLine = smaNullable(kLine, dSmooth)
        return kLine to dLine
    }

    fun cci(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        val tp = candles.map { it.typicalPrice }
        val tpSma = sma(tp, period)
        for (i in period - 1 until candles.size) {
            val mean = tpSma[i] ?: continue
            var madSum = 0.0
            for (j in i - period + 1..i) madSum += abs(tp[j] - mean)
            val mad = (madSum / period).coerceAtLeast(1e-12)
            out[i] = (tp[i] - mean) / (0.015 * mad)
        }
        return out
    }

    fun williamsR(highs: List<Double>, lows: List<Double>, closes: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(closes.size) { null }
        for (i in period - 1 until closes.size) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in i - period + 1..i) {
                if (highs[j] > hh) hh = highs[j]
                if (lows[j] < ll) ll = lows[j]
            }
            val span = (hh - ll).coerceAtLeast(1e-12)
            out[i] = ((hh - closes[i]) / span) * -100.0
        }
        return out
    }

    fun roc(closes: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(closes.size) { null }
        for (i in period until closes.size) {
            val prev = closes[i - period]
            if (prev != 0.0) out[i] = ((closes[i] - prev) / prev) * 100.0
        }
        return out
    }

    fun bollingerBands(closes: List<Double>, period: Int, stdMult: Double): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val mid = sma(closes, period)
        val upper = MutableList<Double?>(closes.size) { null }
        val lower = MutableList<Double?>(closes.size) { null }
        for (i in period - 1 until closes.size) {
            val m = mid[i] ?: continue
            var sumSq = 0.0
            for (j in i - period + 1..i) {
                val d = closes[j] - m
                sumSq += d * d
            }
            val sd = sqrt(sumSq / period)
            upper[i] = m + stdMult * sd
            lower[i] = m - stdMult * sd
        }
        return Triple(upper, mid, lower)
    }

    fun adx(candles: List<Candle>, period: Int): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val n = candles.size
        val adxOut = MutableList<Double?>(n) { null }
        val pdiOut = MutableList<Double?>(n) { null }
        val mdiOut = MutableList<Double?>(n) { null }
        if (n < period * 2) return Triple(adxOut, pdiOut, mdiOut)

        val tr = DoubleArray(n)
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)
        for (i in 1 until n) {
            val upMove = candles[i].high - candles[i - 1].high
            val downMove = candles[i - 1].low - candles[i].low
            plusDm[i] = if (upMove > downMove && upMove > 0) upMove else 0.0
            minusDm[i] = if (downMove > upMove && downMove > 0) downMove else 0.0
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close))
            )
        }

        var smTr = (1..period).sumOf { tr[it] }
        var smPdm = (1..period).sumOf { plusDm[it] }
        var smMdm = (1..period).sumOf { minusDm[it] }
        val dx = MutableList<Double?>(n) { null }

        for (i in period until n) {
            if (i > period) {
                smTr = smTr - (smTr / period) + tr[i]
                smPdm = smPdm - (smPdm / period) + plusDm[i]
                smMdm = smMdm - (smMdm / period) + minusDm[i]
            }
            val safeTr = smTr.coerceAtLeast(1e-12)
            val pdi = 100.0 * smPdm / safeTr
            val mdi = 100.0 * smMdm / safeTr
            pdiOut[i] = pdi
            mdiOut[i] = mdi
            val denom = (pdi + mdi).coerceAtLeast(1e-12)
            dx[i] = 100.0 * abs(pdi - mdi) / denom
        }

        val firstDxIdx = period * 2 - 1
        if (firstDxIdx < n) {
            var adxPrev = (period..firstDxIdx).mapNotNull { dx[it] }.average()
            adxOut[firstDxIdx] = adxPrev
            for (i in firstDxIdx + 1 until n) {
                val curDx = dx[i] ?: continue
                adxPrev = (adxPrev * (period - 1) + curDx) / period
                adxOut[i] = adxPrev
            }
        }
        return Triple(adxOut, pdiOut, mdiOut)
    }

    fun obv(closes: List<Double>, volumes: List<Double>): List<Double?> {
        val out = ArrayList<Double?>(closes.size)
        var running = 0.0
        for (i in closes.indices) {
            if (i > 0) {
                running += when {
                    closes[i] > closes[i - 1] -> volumes[i]
                    closes[i] < closes[i - 1] -> -volumes[i]
                    else -> 0.0
                }
            }
            out.add(running)
        }
        return out
    }

    fun mfi(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        if (candles.size <= period) return out
        val posMf = DoubleArray(candles.size)
        val negMf = DoubleArray(candles.size)
        for (i in 1 until candles.size) {
            val tpCur = candles[i].typicalPrice
            val tpPrev = candles[i - 1].typicalPrice
            val rawMf = tpCur * candles[i].volume
            if (tpCur > tpPrev) posMf[i] = rawMf else if (tpCur < tpPrev) negMf[i] = rawMf
        }
        for (i in period until candles.size) {
            var pSum = 0.0
            var nSum = 0.0
            for (j in i - period + 1..i) {
                pSum += posMf[j]
                nSum += negMf[j]
            }
            out[i] = if (nSum <= 1e-12) 100.0 else 100.0 - 100.0 / (1.0 + pSum / nSum)
        }
        return out
    }

    private fun midpoint(highs: List<Double>, lows: List<Double>, period: Int): List<Double?> {
        val hh = rollingMax(highs, period)
        val ll = rollingMin(lows, period)
        return List(highs.size) { i ->
            val h = hh[i]
            val l = ll[i]
            if (h != null && l != null) (h + l) * 0.5 else null
        }
    }

    private fun rollingMax(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in period - 1 until values.size) {
            var m = Double.NEGATIVE_INFINITY
            for (j in i - period + 1..i) if (values[j] > m) m = values[j]
            out[i] = m
        }
        return out
    }

    private fun rollingMin(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in period - 1 until values.size) {
            var m = Double.POSITIVE_INFINITY
            for (j in i - period + 1..i) if (values[j] < m) m = values[j]
            out[i] = m
        }
        return out
    }

    private fun smaNullable(values: List<Double?>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in values.indices) {
            if (i < period - 1) continue
            var sum = 0.0
            var count = 0
            for (j in i - period + 1..i) {
                val v = values[j] ?: continue
                sum += v
                count++
            }
            if (count == period) out[i] = sum / period
        }
        return out
    }

    private fun detectSupportResistance(candles: List<Candle>, strength: Int): List<HorizontalLevel> {
        if (candles.size < strength * 2 + 1) return emptyList()
        val lastClose = candles.last().close
        val tolerance = (candles.maxOf { it.high } - candles.minOf { it.low }) * 0.015
        val rawLevels = mutableListOf<Double>()

        for (i in strength until candles.size - strength) {
            val h = candles[i].high
            val l = candles[i].low
            val isSwingHigh = (i - strength..i + strength).all { candles[it].high <= h }
            val isSwingLow = (i - strength..i + strength).all { candles[it].low >= l }
            if (isSwingHigh) rawLevels.add(h)
            if (isSwingLow) rawLevels.add(l)
        }

        // Cluster nearby swing levels
        val clusters = mutableListOf<MutableList<Double>>()
        for (px in rawLevels.sorted()) {
            val existing = clusters.lastOrNull()
            if (existing != null && abs(px - existing.average()) <= tolerance) {
                existing.add(px)
            } else {
                clusters.add(mutableListOf(px))
            }
        }

        return clusters
            .sortedByDescending { it.size }
            .take(6)
            .map { cluster ->
                val avg = cluster.average()
                val isRes = avg >= lastClose
                HorizontalLevel(
                    label = if (isRes) "RES (${cluster.size}x)" else "SUP (${cluster.size}x)",
                    price = avg,
                    colorArgb = if (isRes) 0xFFFF3B5C else 0xFF00E676,
                    isDashed = true
                )
            }
            .sortedByDescending { it.price }
    }
}
