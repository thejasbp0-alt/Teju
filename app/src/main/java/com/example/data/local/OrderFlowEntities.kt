package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "coins",
    primaryKeys = ["exchange", "symbol"],
    indices = [
        Index(value = ["exchange", "quoteVolume24h"]),
        Index(value = ["isFavorite"])
    ]
)
data class CoinEntity(
    val exchange: String,
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val name: String,
    val lastPrice: Double,
    val priceChangePercent24h: Double,
    val quoteVolume24h: Double,
    val high24h: Double,
    val low24h: Double,
    val exchangeSymbol: String,
    val isFavorite: Boolean = false,
    val lastViewedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "candles",
    primaryKeys = ["exchange", "symbol", "timeframe", "openTime"],
    indices = [
        Index(value = ["exchange", "symbol", "timeframe", "openTime"])
    ]
)
data class CandleEntity(
    val exchange: String,
    val symbol: String,
    val timeframe: String,
    val openTime: Long,
    val closeTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val buyVolume: Double,
    val sellVolume: Double,
    val tradeCount: Int
)

@Entity(tableName = "indicator_presets")
data class IndicatorPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val configJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
