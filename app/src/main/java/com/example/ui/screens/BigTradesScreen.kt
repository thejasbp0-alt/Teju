package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BigTradeBubble
import com.example.domain.model.Candle
import com.example.domain.model.PriceFormatter
import com.example.ui.charts.ChartDrawHelper
import com.example.ui.charts.ChartDrawHelper.drawCandlesticks
import com.example.ui.charts.ChartDrawHelper.drawLivePriceBadge
import com.example.ui.charts.ChartDrawHelper.drawPriceGridAndAxis
import com.example.ui.charts.ChartDrawHelper.drawTimeAxis
import com.example.ui.charts.chartZoomPan
import com.example.ui.charts.rememberChartViewportState
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.AskCrimsonMuted
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.BidEmeraldMuted
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.sqrt

private val THRESHOLD_PRESETS = listOf(
    1_000.0 to "$1K",
    5_000.0 to "$5K",
    10_000.0 to "$10K",
    25_000.0 to "$25K",
    50_000.0 to "$50K",
    100_000.0 to "$100K",
    250_000.0 to "$250K",
    500_000.0 to "$500K"
)

@Composable
fun BigTradesScreen(
    candles: List<Candle>,
    bigTrades: List<BigTradeBubble>,
    thresholdUsd: Double,
    onSelectThreshold: (Double) -> Unit,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val viewport = rememberChartViewportState(
        initialVisibleCount = if (compactMode) 36f else 56f,
        minVisibleCount = 10f,
        maxVisibleCount = 220f
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .testTag(if (compactMode) "dashboard_big_trades" else "big_trades_screen")
    ) {
        if (!compactMode) {
            // Threshold selector strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    THRESHOLD_PRESETS.forEach { (usd, label) ->
                        val active = thresholdUsd == usd
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) CyanAccent.copy(alpha = 0.18f) else SlatePanel)
                                .border(1.dp, if (active) CyanAccent else SteelBorder, RoundedCornerShape(7.dp))
                                .clickable { onSelectThreshold(usd) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                .testTag("big_trade_threshold_${label.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) CyanAccent else TextSecondary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                Text(
                    text = "${bigTrades.size} prints",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (candles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = BidEmerald, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Listening for Big Trades...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            BigTradesCanvas(
                candles = candles,
                bigTrades = bigTrades,
                thresholdUsd = thresholdUsd,
                viewport = viewport,
                compactMode = compactMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            // Live Whale Tape strip at the bottom
            if (!compactMode) {
                WhaleTapeStrip(bigTrades = bigTrades.takeLast(20).reversed())
            }
        }
    }
}

@Composable
private fun BigTradesCanvas(
    candles: List<Candle>,
    bigTrades: List<BigTradeBubble>,
    thresholdUsd: Double,
    viewport: com.example.ui.charts.ChartViewportState,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisPx = with(density) { (if (compactMode) 8.sp else 10.sp).toPx() }
    val bubbleTextPx = with(density) { (if (compactMode) 7.5.sp else 9.5.sp).toPx() }

    val axisPaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextSecondary, axisPx) }
    val timePaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextMuted, axisPx, Paint.Align.CENTER) }
    val badgePaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(VoidBlack, axisPx, bold = true) }
    val bubblePaint = remember(bubbleTextPx) {
        ChartDrawHelper.createMonoPaint(TextPrimary, bubbleTextPx, Paint.Align.CENTER, bold = true)
    }

    Canvas(
        modifier = modifier
            .background(VoidBlack)
            .then(if (compactMode) Modifier else Modifier.chartZoomPan(viewport, candles.size, 0.85f))
    ) {
        val visibleRange = viewport.visibleRange(candles.size)
        if (visibleRange.isEmpty()) return@Canvas

        val axisWidth = if (compactMode) 52.dp.toPx() else 72.dp.toPx()
        val timeAxisH = if (compactMode) 12.dp.toPx() else 22.dp.toPx()
        val topPad = if (compactMode) 8.dp.toPx() else 14.dp.toPx()
        val plotW = (size.width - axisWidth).coerceAtLeast(36f)
        val plotH = (size.height - topPad - timeAxisH).coerceAtLeast(24f)
        val axisLeft = size.width - axisWidth

        var minP = Double.POSITIVE_INFINITY
        var maxP = Double.NEGATIVE_INFINITY
        for (i in visibleRange) {
            val c = candles[i]
            if (c.low < minP) minP = c.low
            if (c.high > maxP) maxP = c.high
        }
        val pad = ((maxP - minP).coerceAtLeast(maxP * 0.001)) * 0.1
        minP -= pad
        maxP += pad

        drawPriceGridAndAxis(
            plotLeft = 0f,
            plotTop = topPad,
            plotWidth = plotW,
            plotHeight = plotH,
            axisLeft = axisLeft,
            minPrice = minP,
            maxPrice = maxP,
            gridLines = if (compactMode) 3 else 6,
            labelPaint = axisPaint
        )

        drawCandlesticks(
            candles = candles,
            visibleRange = visibleRange,
            plotLeft = 0f,
            plotTop = topPad,
            plotWidth = plotW,
            plotHeight = plotH,
            minPrice = minP,
            maxPrice = maxP,
            dimCandles = true
        )

        // Overlay Big Trade bubbles mapped to exact candle timestamp & execution price
        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val slotW = plotW / count
        val firstOpen = candles[visibleRange.first].openTime
        val lastClose = candles[visibleRange.last].closeTime
        val maxNotional = (bigTrades.maxOfOrNull { it.notionalUsd } ?: thresholdUsd)
            .coerceAtLeast(thresholdUsd * 2.0)

        val minRadius = if (compactMode) 6.dp.toPx() else 13.dp.toPx()
        val maxRadius = if (compactMode) 15.dp.toPx() else 34.dp.toPx()

        for (trade in bigTrades) {
            if (trade.timestamp < firstOpen || trade.timestamp > lastClose + 60_000L) continue
            // Find matching candle slot
            var matchIdx = visibleRange.last
            for (i in visibleRange) {
                val c = candles[i]
                if (trade.timestamp >= c.openTime && trade.timestamp <= c.closeTime) {
                    matchIdx = i
                    break
                }
            }
            val localI = matchIdx - visibleRange.first
            val cx = (localI + 0.5f) * slotW
            val cy = ChartDrawHelper.priceToY(trade.price, minP, maxP, topPad, plotH)
                .coerceIn(topPad + minRadius, topPad + plotH - minRadius)

            val ratio = sqrt((trade.notionalUsd / maxNotional).coerceIn(0.05, 1.0)).toFloat()
            val radius = minRadius + (maxRadius - minRadius) * ratio
            val baseColor = if (trade.isBuy) BidEmerald else AskCrimson

            // Outer glow
            drawCircle(
                color = baseColor.copy(alpha = 0.16f),
                radius = radius * 1.25f,
                center = Offset(cx, cy)
            )
            // Filled translucent bubble
            drawCircle(
                color = baseColor.copy(alpha = 0.36f),
                radius = radius,
                center = Offset(cx, cy)
            )
            // Crisp ring
            drawCircle(
                color = baseColor.copy(alpha = 0.95f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = if (compactMode) 1.2f else 2f)
            )
            // Volume label inside bubble
            if (radius >= 11.dp.toPx() || !compactMode) {
                val label = PriceFormatter.formatUsdCompact(trade.notionalUsd)
                bubblePaint.color = TextPrimary.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    cx,
                    cy + bubblePaint.textSize * 0.35f,
                    bubblePaint
                )
            }
        }

        val last = candles.last()
        drawLivePriceBadge(
            price = last.close,
            isBullish = last.isBullish,
            minPrice = minP,
            maxPrice = maxP,
            plotLeft = 0f,
            plotTop = topPad,
            plotWidth = plotW,
            plotHeight = plotH,
            axisLeft = axisLeft,
            axisWidth = axisWidth,
            badgeTextPaint = badgePaint
        )

        if (!compactMode) {
            drawTimeAxis(
                candles = candles,
                visibleRange = visibleRange,
                plotLeft = 0f,
                plotWidth = plotW,
                axisY = size.height - 5.dp.toPx(),
                labelPaint = timePaint
            )
        }
    }
}

@Composable
private fun WhaleTapeStrip(bigTrades: List<BigTradeBubble>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .border(1.dp, SteelBorder)
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("LIVE WHALE TAPE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = if (bigTrades.isEmpty()) "Lower threshold to see prints" else "Latest ${bigTrades.size} large trades",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Spacer(Modifier.height(4.dp))
        if (bigTrades.isEmpty()) {
            Text(
                text = "Waiting for trades above threshold...",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
            ) {
                items(bigTrades, key = { "${it.id}_${it.timestamp}" }) { t ->
                    val col = if (t.isBuy) BidEmerald else AskCrimson
                    val bg = if (t.isBuy) BidEmeraldMuted else AskCrimsonMuted
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(1.dp, col.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (t.isBuy) "BUY" else "SELL",
                            style = MaterialTheme.typography.labelSmall,
                            color = col,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = PriceFormatter.formatUsdCompact(t.notionalUsd),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "@${PriceFormatter.formatPrice(t.price)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
