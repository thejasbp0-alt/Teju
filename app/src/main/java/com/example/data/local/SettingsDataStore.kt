package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.ExchangeType
import com.example.domain.model.Timeframe
import com.example.domain.model.VolumeProfileSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "orderflow_settings"
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val PREFERRED_EXCHANGE = stringPreferencesKey("preferred_exchange")
        val AUTO_FALLBACK = booleanPreferencesKey("auto_fallback")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val BACKGROUND_RECORDING = booleanPreferencesKey("background_recording")
        val BIG_TRADE_THRESHOLD = doublePreferencesKey("big_trade_threshold_usd")
        val VP_SESSION = stringPreferencesKey("vp_session")
        val FP_TICK_MULT = intPreferencesKey("fp_tick_mult")
        val FP_IMBALANCE_RATIO = doublePreferencesKey("fp_imbalance_ratio")
        val SELECTED_SYMBOL = stringPreferencesKey("selected_symbol")
        val SELECTED_TIMEFRAME = stringPreferencesKey("selected_timeframe")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            preferredExchange = prefs[Keys.PREFERRED_EXCHANGE]
                ?.let { runCatching { ExchangeType.valueOf(it) }.getOrNull() }
                ?: ExchangeType.BINANCE,
            autoFallback = prefs[Keys.AUTO_FALLBACK] ?: true,
            batterySaverMode = prefs[Keys.BATTERY_SAVER] ?: false,
            backgroundRecordingEnabled = prefs[Keys.BACKGROUND_RECORDING] ?: false,
            bigTradeThresholdUsd = prefs[Keys.BIG_TRADE_THRESHOLD] ?: 25_000.0,
            volumeProfileSession = prefs[Keys.VP_SESSION]
                ?.let { runCatching { VolumeProfileSession.valueOf(it) }.getOrNull() }
                ?: VolumeProfileSession.VISIBLE,
            footprintTickMultiplier = prefs[Keys.FP_TICK_MULT] ?: 1,
            footprintImbalanceRatio = prefs[Keys.FP_IMBALANCE_RATIO] ?: 3.0
        )
    }

    val selectedSymbolFlow: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_SYMBOL] ?: "BTCUSDT"
    }

    val selectedTimeframeFlow: Flow<Timeframe> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_TIMEFRAME]
            ?.let { runCatching { Timeframe.valueOf(it) }.getOrNull() }
            ?: Timeframe.M1
    }

    suspend fun setPreferredExchange(exchange: ExchangeType) {
        context.settingsDataStore.edit { it[Keys.PREFERRED_EXCHANGE] = exchange.name }
    }

    suspend fun setAutoFallback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_FALLBACK] = enabled }
    }

    suspend fun setBatterySaver(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BATTERY_SAVER] = enabled }
    }

    suspend fun setBackgroundRecording(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BACKGROUND_RECORDING] = enabled }
    }

    suspend fun setBigTradeThreshold(usd: Double) {
        context.settingsDataStore.edit { it[Keys.BIG_TRADE_THRESHOLD] = usd }
    }

    suspend fun setVolumeProfileSession(session: VolumeProfileSession) {
        context.settingsDataStore.edit { it[Keys.VP_SESSION] = session.name }
    }

    suspend fun setFootprintTickMultiplier(mult: Int) {
        context.settingsDataStore.edit { it[Keys.FP_TICK_MULT] = mult }
    }

    suspend fun setFootprintImbalanceRatio(ratio: Double) {
        context.settingsDataStore.edit { it[Keys.FP_IMBALANCE_RATIO] = ratio }
    }

    suspend fun setSelectedSymbol(symbol: String) {
        context.settingsDataStore.edit { it[Keys.SELECTED_SYMBOL] = symbol }
    }

    suspend fun setSelectedTimeframe(timeframe: Timeframe) {
        context.settingsDataStore.edit { it[Keys.SELECTED_TIMEFRAME] = timeframe.name }
    }
}
