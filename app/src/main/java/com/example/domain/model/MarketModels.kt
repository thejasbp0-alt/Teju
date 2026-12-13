package com.example.domain.model

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

enum class ExchangeType(
    val displayName: String,
    val shortCode: String,
    val restBaseUrl: String,
    val wsBaseUrl: String
) {
    BINANCE(
        displayName = "Binance",
        shortCode = "BIN",
        restBaseUrl = "https://data-api.binance.vision/",
        wsBaseUrl = "wss://data-stream.binance.vision/ws"
    ),
    BYBIT(
        displayName = "Bybit",
        shortCode = "BYB",
        restBaseUrl = "https://api.bybit.com/",
        wsBaseUrl = "wss://stream.bybit.com/v5/public/spot"
    ),
    OKX(
        displayName = "OKX",
        shortCode = "OKX",
        restBaseUrl = "https://www.okx.com/",
        wsBaseUrl = "wss://ws.okx.com:8443/ws/v5/public"
    ),
    HYPERLIQUID(
        displayName = "Hyperliquid",
        shortCode = "HL",
        restBaseUrl = "https://api.hyperliquid.xyz/",
        wsBaseUrl = "wss://api.hyperliquid.xyz/ws"
    )
}

enum class Timeframe(
    val label: String,
    val durationMs: Long,
    val binanceInterval: String,
    val bybitInterval: String,
    val okxBar: String,
    val okxWsChannel: String,
    val hyperliquidInterval: String
) {
    S1("1s", 1_000L, "1s", "1", "1m", "candle1m", "1m"),
    M1("1m", 60_000L, "1m", "1", "1m", "candle1m", "1m"),
    M3("3m", 180_000L, "3m", "3", "3m", "candle3m", "3m"),
    M5("5m", 300_000L, "5m", "5", "5m", "candle5m", "5m"),
    M15("15m", 900_000L, "15m", "15", "15m", "candle15m", "15m"),
    H1("1h", 3_600_000L, "1h", "60", "1H", "candle1H", "1h"),
    H4("4h", 14_400_000L, "4h", "240", "4H", "candle4H", "4h"),
    D1("1D", 86_400_000L, "1d", "D", "1Dutc", "candle1Dutc", "1d")
}

enum class CoinSortMode(val label: String) {
    VOLUME("Volume"),
    GAINERS("Gainers"),
    LOSERS("Losers"),
    FAVORITES("Favorites")
}

enum class VolumeProfileSession(val label: String) {
    VISIBLE("Visible Range"),
    DAY("24H Session"),
    WEEK("7D Week")
}

enum class TerminalTab(val label: String, val shortLabel: String) {
    FOOTPRINT("Footprint", "Footprint"),
    HEATMAP("Bookmap Heatmap", "Heatmap"),
    BIG_TRADES("Big Trades", "Trades"),
    VOLUME_PROFILE("Volume Profile", "Profile"),
    DASHBOARD("Dashboard", "Dash"),
    PRO_CHART("Pro Chart", "Pro")
}

data class CoinMarket(
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val name: String,
    val lastPrice: Double,
    val priceChangePercent24h: Double,
    val quoteVolume24h: Double,
    val high24h: Double = 0.0,
    val low24h: Double = 0.0,
    val exchange: ExchangeType = ExchangeType.BINANCE,
    val exchangeSymbol: String = symbol,
    val isFavorite: Boolean = false,
    val lastViewedAt: Long = 0L
) {
    val pairDisplay: String get() = "$baseAsset/$quoteAsset"
}

data class Candle(
    val openTime: Long,
    val closeTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val buyVolume: Double = volume * 0.5,
    val sellVolume: Double = volume * 0.5,
    val tradeCount: Int = 0
) {
    val isBullish: Boolean get() = close >= open
    val delta: Double get() = buyVolume - sellVolume
    val typicalPrice: Double get() = (high + low + close) / 3.0
}

data class AggTrade(
    val id: Long,
    val price: Double,
    val quantity: Double,
    val timestamp: Long,
    val isBuyerMaker: Boolean
) {
    val isBuy: Boolean get() = !isBuyerMaker
    val notionalUsd: Double get() = price * quantity
}

data class OrderBookLevel(
    val price: Double,
    val quantity: Double
) {
    val notional: Double get() = price * quantity
}

data class OrderBookSnapshot(
    val timestamp: Long,
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>
) {
    val bestBid: Double get() = bids.firstOrNull()?.price ?: 0.0
    val bestAsk: Double get() = asks.firstOrNull()?.price ?: 0.0
    val midPrice: Double
        get() = when {
            bestBid > 0.0 && bestAsk > 0.0 -> (bestBid + bestAsk) * 0.5
            bestBid > 0.0 -> bestBid
            else -> bestAsk
        }
    val spread: Double
        get() = if (bestBid > 0.0 && bestAsk > 0.0) (bestAsk - bestBid).coerceAtLeast(0.0) else 0.0
}

sealed interface ConnectionState {
    data class Connecting(val exchange: ExchangeType) : ConnectionState
    data class Connected(val exchange: ExchangeType, val latencyMs: Long = 0L) : ConnectionState
    data class FallbackActive(
        val preferred: ExchangeType,
        val active: ExchangeType,
        val reason: String
    ) : ConnectionState
    data class Disconnected(
        val exchange: ExchangeType,
        val reason: String,
        val retryInSeconds: Int = 0
    ) : ConnectionState
}

data class AppSettings(
    val preferredExchange: ExchangeType = ExchangeType.BINANCE,
    val autoFallback: Boolean = true,
    val batterySaverMode: Boolean = false,
    val backgroundRecordingEnabled: Boolean = false,
    val bigTradeThresholdUsd: Double = 25_000.0,
    val volumeProfileSession: VolumeProfileSession = VolumeProfileSession.VISIBLE,
    val footprintTickMultiplier: Int = 1,
    val footprintImbalanceRatio: Double = 3.0
)

object PriceFormatter {
    fun formatPrice(price: Double): String {
        if (!price.isFinite() || price == 0.0) return "0.00"
        val absPrice = abs(price)
        return when {
            absPrice >= 10_000.0 -> String.format("%.1f", price)
            absPrice >= 1_000.0 -> String.format("%.2f", price)
            absPrice >= 10.0 -> String.format("%.3f", price)
            absPrice >= 1.0 -> String.format("%.4f", price)
            absPrice >= 0.01 -> String.format("%.5f", price)
            absPrice >= 0.0001 -> String.format("%.6f", price)
            else -> String.format("%.8f", price)
        }
    }

    fun formatCompact(value: Double): String {
        if (!value.isFinite()) return "0"
        val sign = if (value < 0) "-" else ""
        val absVal = abs(value)
        return when {
            absVal >= 1_000_000_000.0 -> "${sign}${String.format("%.2f", absVal / 1_000_000_000.0)}B"
            absVal >= 1_000_000.0 -> "${sign}${String.format("%.2f", absVal / 1_000_000.0)}M"
            absVal >= 1_000.0 -> "${sign}${String.format("%.1f", absVal / 1_000.0)}K"
            absVal >= 100.0 -> "${sign}${String.format("%.0f", absVal)}"
            absVal >= 1.0 -> "${sign}${String.format("%.2f", absVal)}"
            absVal >= 0.01 -> "${sign}${String.format("%.3f", absVal)}"
            else -> "${sign}${String.format("%.4f", absVal)}"
        }
    }

    fun formatUsdCompact(value: Double): String = "$${formatCompact(value)}"

    fun suggestTickSize(price: Double, multiplier: Int = 1): Double {
        if (!price.isFinite() || price <= 0.0) return 0.01
        val exponent = kotlin.math.floor(log10(price)).toInt() - 3
        val baseTick = 10.0.pow(exponent.toDouble()).coerceAtLeast(1e-8)
        return baseTick * multiplier.coerceAtLeast(1)
    }
}

object CoinNameRegistry {
    private val names = mapOf(
        "BTC" to "Bitcoin",
        "ETH" to "Ethereum",
        "SOL" to "Solana",
        "BNB" to "BNB",
        "XRP" to "XRP Ripple",
        "ADA" to "Cardano",
        "DOGE" to "Dogecoin",
        "AVAX" to "Avalanche",
        "TRX" to "TRON",
        "LINK" to "Chainlink",
        "DOT" to "Polkadot",
        "MATIC" to "Polygon",
        "POL" to "Polygon Ecosystem",
        "SHIB" to "Shiba Inu",
        "LTC" to "Litecoin",
        "BCH" to "Bitcoin Cash",
        "UNI" to "Uniswap",
        "NEAR" to "NEAR Protocol",
        "APT" to "Aptos",
        "SUI" to "Sui",
        "ICP" to "Internet Computer",
        "ARB" to "Arbitrum",
        "OP" to "Optimism",
        "ATOM" to "Cosmos",
        "ETC" to "Ethereum Classic",
        "XLM" to "Stellar",
        "FIL" to "Filecoin",
        "HBAR" to "Hedera",
        "INJ" to "Injective",
        "VET" to "VeChain",
        "MKR" to "Maker",
        "AAVE" to "Aave",
        "GRT" to "The Graph",
        "ALGO" to "Algorand",
        "RENDER" to "Render",
        "RNDR" to "Render",
        "FET" to "Artificial Superintelligence",
        "TAO" to "Bittensor",
        "PEPE" to "Pepe",
        "WIF" to "dogwifhat",
        "BONK" to "Bonk",
        "FLOKI" to "Floki",
        "SEI" to "Sei",
        "TIA" to "Celestia",
        "STX" to "Stacks",
        "IMX" to "Immutable",
        "FTM" to "Fantom",
        "S" to "Sonic",
        "RUNE" to "THORChain",
        "JUP" to "Jupiter",
        "PYTH" to "Pyth Network",
        "WLD" to "Worldcoin",
        "ENA" to "Ethena",
        "ONDO" to "Ondo Finance",
        "TON" to "Toncoin",
        "HYPE" to "Hyperliquid",
        "PENDLE" to "Pendle",
        "CRV" to "Curve DAO",
        "LDO" to "Lido DAO",
        "SNX" to "Synthetix",
        "SAND" to "The Sandbox",
        "MANA" to "Decentraland",
        "AXS" to "Axie Infinity",
        "GALA" to "Gala",
        "CHZ" to "Chiliz",
        "THETA" to "Theta Network",
        "FLOW" to "Flow",
        "EGLD" to "MultiversX",
        "XTZ" to "Tezos",
        "EOS" to "EOS",
        "NEO" to "Neo",
        "KAVA" to "Kava",
        "CAKE" to "PancakeSwap",
        "DYDX" to "dYdX",
        "GMX" to "GMX",
        "COMP" to "Compound",
        "SUSHI" to "SushiSwap",
        "1INCH" to "1inch",
        "ENS" to "Ethereum Name Service",
        "BLUR" to "Blur",
        "STRK" to "Starknet",
        "ZK" to "ZKsync",
        "EIGEN" to "EigenLayer",
        "ZRO" to "LayerZero",
        "NOT" to "Notcoin",
        "ORDI" to "ORDI",
        "SATS" to "1000SATS",
        "POPCAT" to "Popcat",
        "BRETT" to "Brett",
        "PENGU" to "Pudgy Penguins",
        "TRUMP" to "Official Trump",
        "VIRTUAL" to "Virtuals Protocol",
        "AI16Z" to "ai16z",
        "BOME" to "Book of Meme",
        "MEME" to "Memecoin",
        "KAS" to "Kaspa",
        "XMR" to "Monero",
        "ZEC" to "Zcash",
        "DASH" to "Dash",
        "PAXG" to "PAX Gold",
        "USDC" to "USD Coin",
        "FDUSD" to "First Digital USD",
        "DAI" to "Dai"
    )

    fun resolveName(baseAsset: String): String {
        val clean = baseAsset.uppercase().removePrefix("1000").removePrefix("K")
        return names[baseAsset.uppercase()] ?: names[clean] ?: baseAsset.uppercase()
    }
}
