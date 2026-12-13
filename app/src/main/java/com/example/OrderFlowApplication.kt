package com.example

import android.app.Application
import com.example.data.local.OrderFlowDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.ExchangeRateLimiter
import com.example.data.remote.ExchangeRestClient
import com.example.data.remote.ExchangeWebSocketClient
import com.example.data.repository.MarketRepository
import com.example.domain.engine.HeatmapRecorderBuffer
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val database: OrderFlowDatabase = OrderFlowDatabase.build(application)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(application)
    val rateLimiter: ExchangeRateLimiter = ExchangeRateLimiter()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val restClient: ExchangeRestClient = ExchangeRestClient(okHttpClient, rateLimiter)
    val wsClient: ExchangeWebSocketClient = ExchangeWebSocketClient(okHttpClient)
    val heatmapBuffer: HeatmapRecorderBuffer = HeatmapRecorderBuffer(maxSlices = 480)

    val repository: MarketRepository = MarketRepository(
        dao = database.orderFlowDao(),
        restClient = restClient,
        wsClient = wsClient,
        heatmapBuffer = heatmapBuffer
    )
}

class OrderFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
