package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderFlowDao {
    @Query("SELECT * FROM coins WHERE exchange = :exchange ORDER BY quoteVolume24h DESC")
    fun observeCoins(exchange: String): Flow<List<CoinEntity>>

    @Query("SELECT * FROM coins WHERE exchange = :exchange ORDER BY quoteVolume24h DESC")
    suspend fun getCoinsOnce(exchange: String): List<CoinEntity>

    @Query("SELECT symbol FROM coins WHERE isFavorite = 1")
    suspend fun getFavoriteSymbols(): List<String>

    @Query("SELECT symbol, lastViewedAt FROM coins WHERE lastViewedAt > 0 ORDER BY lastViewedAt DESC LIMIT 20")
    suspend fun getRecentSymbols(): List<RecentSymbolTuple>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCoins(coins: List<CoinEntity>)

    @Query("UPDATE coins SET isFavorite = :favorite WHERE symbol = :symbol")
    suspend fun setFavorite(symbol: String, favorite: Boolean)

    @Query("UPDATE coins SET lastViewedAt = :timestamp WHERE symbol = :symbol")
    suspend fun markViewed(symbol: String, timestamp: Long)

    @Query(
        "SELECT * FROM candles WHERE exchange = :exchange AND symbol = :symbol AND timeframe = :timeframe ORDER BY openTime ASC"
    )
    suspend fun getCandles(exchange: String, symbol: String, timeframe: String): List<CandleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCandles(candles: List<CandleEntity>)

    @Query(
        "DELETE FROM candles WHERE exchange = :exchange AND symbol = :symbol AND timeframe = :timeframe AND openTime < :minOpenTime"
    )
    suspend fun pruneOldCandles(exchange: String, symbol: String, timeframe: String, minOpenTime: Long)

    @Query("SELECT * FROM indicator_presets ORDER BY createdAt DESC")
    fun observeIndicatorPresets(): Flow<List<IndicatorPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: IndicatorPresetEntity): Long

    @Query("DELETE FROM indicator_presets WHERE id = :id")
    suspend fun deletePreset(id: Long)
}

data class RecentSymbolTuple(
    val symbol: String,
    val lastViewedAt: Long
)
