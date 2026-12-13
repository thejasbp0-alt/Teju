package com.example.domain.model

data class FootprintCell(
    val priceLevel: Double,
    val sellVolume: Double,
    val buyVolume: Double,
    val isBuyImbalance: Boolean = false,
    val isSellImbalance: Boolean = false,
    val isPoc: Boolean = false
) {
    val totalVolume: Double get() = sellVolume + buyVolume
    val delta: Double get() = buyVolume - sellVolume
}

data class FootprintCandle(
    val openTime: Long,
    val closeTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val tickSize: Double,
    val levels: List<FootprintCell>,
    val pocPrice: Double,
    val totalBuyVolume: Double,
    val totalSellVolume: Double,
    val delta: Double,
    val cumulativeDelta: Double
) {
    val totalVolume: Double get() = totalBuyVolume + totalSellVolume
    val isBullish: Boolean get() = close >= open
}

data class VolumeProfileBin(
    val priceLow: Double,
    val priceHigh: Double,
    val priceMid: Double,
    val buyVolume: Double,
    val sellVolume: Double,
    val isPoc: Boolean = false,
    val inValueArea: Boolean = false
) {
    val totalVolume: Double get() = buyVolume + sellVolume
}

data class VolumeProfileResult(
    val bins: List<VolumeProfileBin>,
    val pocPrice: Double,
    val vahPrice: Double,
    val valPrice: Double,
    val totalVolume: Double,
    val totalBuyVolume: Double,
    val totalSellVolume: Double,
    val maxBinVolume: Double,
    val session: VolumeProfileSession
)

data class BigTradeBubble(
    val id: Long,
    val timestamp: Long,
    val price: Double,
    val quantity: Double,
    val notionalUsd: Double,
    val isBuy: Boolean
)

data class HeatmapSlice(
    val timestamp: Long,
    val midPrice: Double,
    val bestBid: Double,
    val bestAsk: Double,
    val bidLevels: List<OrderBookLevel>,
    val askLevels: List<OrderBookLevel>,
    val trades: List<AggTrade>
)

data class HeatmapState(
    val slices: List<HeatmapSlice> = emptyList(),
    val latestBook: OrderBookSnapshot? = null,
    val isRecording: Boolean = true,
    val isBackgroundRecording: Boolean = false,
    val maxLiquidityObserved: Double = 1.0
)
