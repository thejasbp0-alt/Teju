package com.example.domain.model

enum class IndicatorCategory(val label: String) {
    TREND("Trend"),
    MOMENTUM("Momentum"),
    VOLATILITY("Volatility"),
    VOLUME("Volume"),
    LEVELS("Levels")
}

enum class IndicatorType(
    val displayName: String,
    val shortName: String,
    val category: IndicatorCategory,
    val isOverlay: Boolean,
    val defaultParams: Map<String, Double>,
    val defaultColorArgb: Long
) {
    // Trend (8)
    SMA("Simple Moving Average", "SMA", IndicatorCategory.TREND, true, mapOf("period" to 20.0), 0xFF38BDF8),
    EMA("Exponential Moving Average", "EMA", IndicatorCategory.TREND, true, mapOf("period" to 21.0), 0xFFF59E0B),
    WMA("Weighted Moving Average", "WMA", IndicatorCategory.TREND, true, mapOf("period" to 20.0), 0xFFA78BFA),
    VWAP("Volume Weighted Avg Price", "VWAP", IndicatorCategory.TREND, true, emptyMap(), 0xFFE879F9),
    SUPERTREND("Supertrend", "ST", IndicatorCategory.TREND, true, mapOf("period" to 10.0, "multiplier" to 3.0), 0xFF00E676),
    ICHIMOKU("Ichimoku Cloud", "ICHI", IndicatorCategory.TREND, true, mapOf("tenkan" to 9.0, "kijun" to 26.0, "senkouB" to 52.0), 0xFF2DD4BF),
    PARABOLIC_SAR("Parabolic SAR", "PSAR", IndicatorCategory.TREND, true, mapOf("step" to 0.02, "maxStep" to 0.2), 0xFFFACC15),
    ADX("Average Directional Index", "ADX", IndicatorCategory.TREND, false, mapOf("period" to 14.0), 0xFFFB923C),

    // Momentum (7)
    RSI("Relative Strength Index", "RSI", IndicatorCategory.MOMENTUM, false, mapOf("period" to 14.0), 0xFFA78BFA),
    MACD("MACD", "MACD", IndicatorCategory.MOMENTUM, false, mapOf("fast" to 12.0, "slow" to 26.0, "signal" to 9.0), 0xFF38BDF8),
    STOCHASTIC("Stochastic Oscillator", "STOCH", IndicatorCategory.MOMENTUM, false, mapOf("kPeriod" to 14.0, "dPeriod" to 3.0), 0xFF22D3EE),
    STOCH_RSI("Stochastic RSI", "StochRSI", IndicatorCategory.MOMENTUM, false, mapOf("rsiPeriod" to 14.0, "stochPeriod" to 14.0, "kSmooth" to 3.0, "dSmooth" to 3.0), 0xFFF472B6),
    CCI("Commodity Channel Index", "CCI", IndicatorCategory.MOMENTUM, false, mapOf("period" to 20.0), 0xFF34D399),
    WILLIAMS_R("Williams %R", "W%R", IndicatorCategory.MOMENTUM, false, mapOf("period" to 14.0), 0xFFFBBF24),
    ROC("Rate of Change", "ROC", IndicatorCategory.MOMENTUM, false, mapOf("period" to 12.0), 0xFF60A5FA),

    // Volatility (4)
    BOLLINGER_BANDS("Bollinger Bands", "BB", IndicatorCategory.VOLATILITY, true, mapOf("period" to 20.0, "stdDev" to 2.0), 0xFF38BDF8),
    ATR("Average True Range", "ATR", IndicatorCategory.VOLATILITY, false, mapOf("period" to 14.0), 0xFFFB7185),
    KELTNER("Keltner Channels", "KC", IndicatorCategory.VOLATILITY, true, mapOf("period" to 20.0, "atrPeriod" to 10.0, "multiplier" to 2.0), 0xFF818CF8),
    DONCHIAN("Donchian Channels", "DC", IndicatorCategory.VOLATILITY, true, mapOf("period" to 20.0), 0xFF2DD4BF),

    // Volume (4)
    OBV("On-Balance Volume", "OBV", IndicatorCategory.VOLUME, false, emptyMap(), 0xFF34D399),
    CVD("Cumulative Volume Delta", "CVD", IndicatorCategory.VOLUME, false, emptyMap(), 0xFF00E676),
    MFI("Money Flow Index", "MFI", IndicatorCategory.VOLUME, false, mapOf("period" to 14.0), 0xFFC084FC),
    VOLUME_PROFILE_OVERLAY("Volume Profile", "VPVR", IndicatorCategory.VOLUME, true, mapOf("bins" to 36.0), 0xFFF59E0B),

    // Levels (3)
    FIBONACCI("Auto Fibonacci Levels", "FIB", IndicatorCategory.LEVELS, true, mapOf("lookback" to 80.0), 0xFFF59E0B),
    PIVOT_POINTS("Pivot Points", "PIVOT", IndicatorCategory.LEVELS, true, emptyMap(), 0xFF38BDF8),
    SUPPORT_RESISTANCE("Support & Resistance", "S/R", IndicatorCategory.LEVELS, true, mapOf("strength" to 3.0), 0xFFE2E8F0)
}

data class IndicatorConfig(
    val id: String,
    val type: IndicatorType,
    val params: Map<String, Double> = type.defaultParams,
    val colorArgb: Long = type.defaultColorArgb,
    val secondaryColorArgb: Long = 0xFFFF3B5C,
    val enabled: Boolean = true
) {
    fun labelWithParams(): String {
        if (params.isEmpty()) return type.shortName
        val paramSummary = params.values.joinToString(",") {
            if (it % 1.0 == 0.0) it.toInt().toString() else String.format("%.2f", it)
        }
        return "${type.shortName}($paramSummary)"
    }
}

data class IndicatorLineSeries(
    val name: String,
    val values: List<Double?>,
    val colorArgb: Long,
    val isDashed: Boolean = false,
    val isDots: Boolean = false
)

data class IndicatorHistogramSeries(
    val name: String,
    val values: List<Double?>,
    val positiveColorArgb: Long = 0xFF00E676,
    val negativeColorArgb: Long = 0xFFFF3B5C
)

data class IndicatorBandFill(
    val upper: List<Double?>,
    val lower: List<Double?>,
    val bullishColorArgb: Long,
    val bearishColorArgb: Long
)

data class HorizontalLevel(
    val label: String,
    val price: Double,
    val colorArgb: Long,
    val isDashed: Boolean = true
)

data class ComputedIndicator(
    val config: IndicatorConfig,
    val lines: List<IndicatorLineSeries> = emptyList(),
    val histograms: List<IndicatorHistogramSeries> = emptyList(),
    val bandFill: IndicatorBandFill? = null,
    val levels: List<HorizontalLevel> = emptyList(),
    val supertrendDirection: List<Boolean?> = emptyList(),
    val guideLines: List<Double> = emptyList(),
    val volumeProfileOverlay: VolumeProfileResult? = null
)

enum class DrawingToolType(val label: String) {
    NONE("Cursor"),
    TRENDLINE("Trendline"),
    HORIZONTAL_LINE("H-Line"),
    RECTANGLE("Rectangle"),
    FIBONACCI("Fib Retrace")
}

data class ChartDrawing(
    val id: String,
    val type: DrawingToolType,
    val startIndex: Float,
    val startPrice: Double,
    val endIndex: Float,
    val endPrice: Double,
    val colorArgb: Long = 0xFF38BDF8
)

data class IndicatorPresetItem(
    val id: Long,
    val name: String,
    val configs: List<IndicatorConfig>
)
