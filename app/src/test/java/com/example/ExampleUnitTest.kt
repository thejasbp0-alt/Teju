package com.example

import com.example.domain.engine.IndicatorEngine
import com.example.domain.engine.OrderFlowAggregator
import com.example.domain.model.Candle
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorType
import com.example.domain.model.VolumeProfileSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    private fun sampleCandles(count: Int = 120): List<Candle> {
        var price = 60_000.0
        val baseTime = 1_700_000_000_000L
        return (0 until count).map { i ->
            val drift = kotlin.math.sin(i * 0.25) * 180.0 + (i % 5 - 2) * 35.0
            val open = price
            val close = (price + drift).coerceAtLeast(1000.0)
            val high = maxOf(open, close) + 85.0
            val low = minOf(open, close) - 75.0
            price = close
            Candle(
                openTime = baseTime + i * 60_000L,
                closeTime = baseTime + (i + 1) * 60_000L - 1L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 40.0 + (i % 10) * 12.0,
                buyVolume = 24.0 + (i % 7) * 6.0,
                sellVolume = 16.0 + (i % 5) * 6.0,
                tradeCount = 150
            )
        }
    }

    @Test
    fun all26IndicatorsComputeWithoutError() {
        val candles = sampleCandles(120)
        val configs = IndicatorType.entries.map { type ->
            IndicatorConfig(id = type.name, type = type)
        }
        val results = IndicatorEngine.computeAll(candles, configs)
        assertEquals(26, results.size)
        // Verify RSI stays bounded [0, 100]
        val rsi = results.first { it.config.type == IndicatorType.RSI }.lines.first().values.filterNotNull()
        assertTrue(rsi.isNotEmpty())
        assertTrue(rsi.all { it in 0.0..100.0 })
    }

    @Test
    fun volumeProfileComputesPocAndValueAreaBounds() {
        val candles = sampleCandles(80)
        val profile = OrderFlowAggregator.computeVolumeProfile(candles, VolumeProfileSession.VISIBLE)
        assertNotNull(profile)
        assertTrue(profile!!.vahPrice >= profile.pocPrice)
        assertTrue(profile.pocPrice >= profile.valPrice)
    }

    @Test
    fun footprintBuildsLevelsAndPocPerCandle() {
        val candles = sampleCandles(20)
        val fp = OrderFlowAggregator.buildFootprintCandles(candles, emptyMap(), 1, 3.0)
        assertEquals(20, fp.size)
        assertTrue(fp.all { it.levels.isNotEmpty() })
        assertTrue(fp.all { c -> c.levels.any { it.isPoc } })
    }
}
