package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Candle
import com.example.domain.model.PriceFormatter
import com.example.domain.model.VolumeProfileResult
import com.example.domain.model.VolumeProfileSession
import com.example.ui.charts.ChartDrawHelper
import com.example.ui.charts.ChartDrawHelper.drawCandlesticks
import com.example.ui.charts.ChartDrawHelper.drawHorizontalTag
import com.example.ui.charts.ChartDrawHelper.drawLivePriceBadge
import com.example.ui.charts.ChartDrawHelper.drawPriceGridAndAxis
import com.example.ui.charts.ChartDrawHelper.drawTimeAxis
import com.example.ui.charts.chartZoomPan
import com.example.ui.charts.rememberChartViewportState
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ValueAreaBlue
import com.example.ui.theme.VoidBlack

@Composable
fun VolumeProfileScreen(
    candles: List<Candle>,
    profile: VolumeProfileResult?,
    selectedSession: VolumeProfileSession,
    onSelectSession: (VolumeProfileSession) -> Unit,
    onVisibleRangeChanged: (Int, Int) -> Unit,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val viewport = rememberChartViewportState(
        initialVisibleCount = if (compactMode) 36f else 64f,
        minVisibleCount = 12f,
        maxVisibleCount = 240f
    )
    val visibleRange = viewport.visibleRange(candles.size)

    LaunchedEffect(visibleRange.first, visibleRange.last) {
        if (!visibleRange.isEmpty()) {
            onVisibleRangeChanged(visibleRange.first, visibleRange.last)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .testTag(if (compactMode) "dashboard_volume_profile" else "volume_profile_screen")
    ) {
        if (!compactMode) {
            // Session switcher + POC / VAH / VAL telemetry header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    VolumeProfileSession.entries.forEach { session ->
                        val active = session == selectedSession
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) PocGold.copy(alpha = 0.18f) else SlatePanel)
                                .border(
                                    1.dp,
                                    if (active) PocGold else SteelBorder,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable { onSelectSession(session) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                .testTag("vp_session_${session.name.lowercase()}")
                        ) {
                            Text(
                                text = session.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) PocGold else TextSecondary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                if (profile != null) {
                    val buyPct = if (profile.totalVolume > 0) (profile.totalBuyVolume / profile.totalVolume) * 100.0 else 50.0
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "POC ${PriceFormatter.formatPrice(profile.pocPrice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PocGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "B ${String.format("%.0f", buyPct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = BidEmerald
                        )
                    }
                }
            }

            if (profile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlatePanel)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "VAH ${PriceFormatter.formatPrice(profile.vahPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent
                    )
                    Text(
                        text = "VAL ${PriceFormatter.formatPrice(profile.valPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent
                    )
                    Text(
                        text = "VOL ${PriceFormatter.formatCompact(profile.totalVolume)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        if (candles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = PocGold, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Loading Volume Profile...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            VolumeProfileCanvas(
                candles = candles,
                profile = profile,
                viewport = viewport,
                compactMode = compactMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun VolumeProfileCanvas(
    candles: List<Candle>,
    profile: VolumeProfileResult?,
    viewport: com.example.ui.charts.ChartViewportState,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisLabelPx = with(density) { (if (compactMode) 8.sp else 10.sp).toPx() }
    val tagLabelPx = with(density) { (if (compactMode) 8.sp else 9.5.sp).toPx() }

    val axisPaint = remember(axisLabelPx) { ChartDrawHelper.createMonoPaint(TextSecondary, axisLabelPx) }
    val timePaint = remember(axisLabelPx) { ChartDrawHelper.createMonoPaint(TextMuted, axisLabelPx, Paint.Align.CENTER) }
    val tagPaint = remember(tagLabelPx) { ChartDrawHelper.createMonoPaint(TextPrimary, tagLabelPx, bold = true) }
    val badgePaint = remember(axisLabelPx) { ChartDrawHelper.createMonoPaint(VoidBlack, axisLabelPx, bold = true) }

    Canvas(
        modifier = modifier
            .background(VoidBlack)
            .then(
                if (compactMode) Modifier else Modifier.chartZoomPan(viewport, candles.size, 0.72f)
            )
    ) {
        val visibleRange = viewport.visibleRange(candles.size)
        if (visibleRange.isEmpty()) return@Canvas

        val axisWidth = if (compactMode) 52.dp.toPx() else 72.dp.toPx()
        val timeAxisH = if (compactMode) 14.dp.toPx() else 22.dp.toPx()
        val topPad = if (compactMode) 8.dp.toPx() else 14.dp.toPx()
        val plotTop = topPad
        val plotHeight = (size.height - topPad - timeAxisH).coerceAtLeast(24f)
        val totalChartW = (size.width - axisWidth).coerceAtLeast(40f)
        // Dock horizontal volume profile on the right side of candles (26% of plot width)
        val profileAreaW = totalChartW * if (compactMode) 0.30f else 0.27f
        val candlePlotW = totalChartW - profileAreaW
        val axisLeft = size.width - axisWidth

        var minP = Double.POSITIVE_INFINITY
        var maxP = Double.NEGATIVE_INFINITY
        for (i in visibleRange) {
            val c = candles[i]
            if (c.low < minP) minP = c.low
            if (c.high > maxP) maxP = c.high
        }
        if (profile != null && profile.bins.isNotEmpty()) {
            minP = minOf(minP, profile.valPrice)
            maxP = maxOf(maxP, profile.vahPrice)
        }
        val pad = ((maxP - minP).coerceAtLeast(maxP * 0.001)) * 0.08
        minP -= pad
        maxP += pad

        // 1. Shaded 70% Value Area background band
        if (profile != null) {
            val yVah = ChartDrawHelper.priceToY(profile.vahPrice, minP, maxP, plotTop, plotHeight)
                .coerceIn(plotTop, plotTop + plotHeight)
            val yVal = ChartDrawHelper.priceToY(profile.valPrice, minP, maxP, plotTop, plotHeight)
                .coerceIn(plotTop, plotTop + plotHeight)
            if (yVal > yVah) {
                drawRect(
                    color = ValueAreaBlue.copy(alpha = 0.22f),
                    topLeft = Offset(0f, yVah),
                    size = Size(totalChartW, yVal - yVah)
                )
            }
        }

        // 2. Price grid & right axis
        drawPriceGridAndAxis(
            plotLeft = 0f,
            plotTop = plotTop,
            plotWidth = totalChartW,
            plotHeight = plotHeight,
            axisLeft = axisLeft,
            minPrice = minP,
            maxPrice = maxP,
            gridLines = if (compactMode) 3 else 6,
            labelPaint = axisPaint
        )

        // 3. Candlesticks
        drawCandlesticks(
            candles = candles,
            visibleRange = visibleRange,
            plotLeft = 0f,
            plotTop = plotTop,
            plotWidth = candlePlotW,
            plotHeight = plotHeight,
            minPrice = minP,
            maxPrice = maxP
        )

        // 4. Horizontal Volume Profile bars docked on the right side (growing right-to-left)
        if (profile != null && profile.bins.isNotEmpty()) {
            val maxBarW = profileAreaW * 0.94f
            for (bin in profile.bins) {
                val yTop = ChartDrawHelper.priceToY(bin.priceHigh, minP, maxP, plotTop, plotHeight)
                val yBot = ChartDrawHelper.priceToY(bin.priceLow, minP, maxP, plotTop, plotHeight)
                if (yBot < plotTop || yTop > plotTop + plotHeight) continue
                val clampedTop = yTop.coerceIn(plotTop, plotTop + plotHeight)
                val clampedBot = yBot.coerceIn(plotTop, plotTop + plotHeight)
                val barH = (clampedBot - clampedTop - 1.2f).coerceAtLeast(1.5f)

                val totalFrac = (bin.totalVolume / profile.maxBinVolume).toFloat().coerceIn(0f, 1f)
                val totalBarW = maxBarW * totalFrac
                val buyFrac = if (bin.totalVolume > 0.0) (bin.buyVolume / bin.totalVolume).toFloat() else 0.5f
                val buyW = totalBarW * buyFrac
                val sellW = totalBarW - buyW

                val alpha = when {
                    bin.isPoc -> 0.95f
                    bin.inValueArea -> 0.78f
                    else -> 0.34f
                }

                // Sell segment on outer edge, Buy segment against right axis
                val barStartX = axisLeft - totalBarW
                if (sellW > 0.5f) {
                    drawRect(
                        color = AskCrimson.copy(alpha = alpha),
                        topLeft = Offset(barStartX, clampedTop),
                        size = Size(sellW, barH)
                    )
                }
                if (buyW > 0.5f) {
                    drawRect(
                        color = BidEmerald.copy(alpha = alpha),
                        topLeft = Offset(barStartX + sellW, clampedTop),
                        size = Size(buyW, barH)
                    )
                }
                if (bin.isPoc) {
                    drawRect(
                        color = PocGold,
                        topLeft = Offset(barStartX, clampedTop),
                        size = Size(totalBarW, barH),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
                    )
                }
            }

            // 5. POC, VAH, VAL horizontal lines & tags
            val yPoc = ChartDrawHelper.priceToY(profile.pocPrice, minP, maxP, plotTop, plotHeight)
            if (yPoc in plotTop..(plotTop + plotHeight)) {
                drawHorizontalTag("POC", profile.pocPrice, yPoc, 0f, axisLeft, PocGold, dashed = false, paint = tagPaint)
            }
            val yVah = ChartDrawHelper.priceToY(profile.vahPrice, minP, maxP, plotTop, plotHeight)
            if (yVah in plotTop..(plotTop + plotHeight)) {
                drawHorizontalTag("VAH", profile.vahPrice, yVah, 0f, axisLeft, CyanAccent, dashed = true, paint = tagPaint)
            }
            val yVal = ChartDrawHelper.priceToY(profile.valPrice, minP, maxP, plotTop, plotHeight)
            if (yVal in plotTop..(plotTop + plotHeight)) {
                drawHorizontalTag("VAL", profile.valPrice, yVal, 0f, axisLeft, CyanAccent, dashed = true, paint = tagPaint)
            }
        }

        // 6. Live price badge
        val last = candles.last()
        drawLivePriceBadge(
            price = last.close,
            isBullish = last.isBullish,
            minPrice = minP,
            maxPrice = maxP,
            plotLeft = 0f,
            plotTop = plotTop,
            plotWidth = totalChartW,
            plotHeight = plotHeight,
            axisLeft = axisLeft,
            axisWidth = axisWidth,
            badgeTextPaint = badgePaint
        )

        // 7. Time axis
        if (!compactMode) {
            drawTimeAxis(
                candles = candles,
                visibleRange = visibleRange,
                plotLeft = 0f,
                plotWidth = candlePlotW,
                axisY = size.height - 5.dp.toPx(),
                labelPaint = timePaint
            )
        }
    }
}
