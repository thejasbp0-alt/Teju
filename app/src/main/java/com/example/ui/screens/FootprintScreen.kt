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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.FootprintCandle
import com.example.domain.model.PriceFormatter
import com.example.ui.charts.ChartDrawHelper
import com.example.ui.charts.ChartDrawHelper.drawLivePriceBadge
import com.example.ui.charts.ChartDrawHelper.drawPriceGridAndAxis
import com.example.ui.charts.chartZoomPan
import com.example.ui.charts.rememberChartViewportState
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GridLineColor
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun FootprintScreen(
    footprintCandles: List<FootprintCandle>,
    tickMultiplier: Int,
    imbalanceRatio: Double,
    onSelectTickMultiplier: (Int) -> Unit,
    onSelectImbalanceRatio: (Double) -> Unit,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val viewport = rememberChartViewportState(
        initialVisibleCount = if (compactMode) 4f else 6f,
        minVisibleCount = 3f,
        maxVisibleCount = 18f
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .testTag(if (compactMode) "dashboard_footprint" else "footprint_screen")
    ) {
        if (!compactMode) {
            val lastFp = footprintCandles.lastOrNull()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(1, 2, 5, 10).forEach { mult ->
                        val active = tickMultiplier == mult
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) CyanAccent.copy(alpha = 0.16f) else SlatePanel)
                                .border(1.dp, if (active) CyanAccent else SteelBorder, RoundedCornerShape(6.dp))
                                .clickable { onSelectTickMultiplier(mult) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("fp_tick_${mult}x")
                        ) {
                            Text(
                                text = "${mult}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) CyanAccent else TextSecondary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                    listOf(2.0 to "200%", 3.0 to "300%").forEach { (ratio, label) ->
                        val active = imbalanceRatio == ratio
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) PocGold.copy(alpha = 0.16f) else SlatePanel)
                                .border(1.dp, if (active) PocGold else SteelBorder, RoundedCornerShape(6.dp))
                                .clickable { onSelectImbalanceRatio(ratio) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) PocGold else TextSecondary
                            )
                        }
                    }
                }

                if (lastFp != null) {
                    val deltaColor = if (lastFp.delta >= 0) BidEmerald else AskCrimson
                    Text(
                        text = "Δ ${PriceFormatter.formatCompact(lastFp.delta)} • POC ${PriceFormatter.formatPrice(lastFp.pocPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = deltaColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (footprintCandles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CyanAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Building Footprint Clusters...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            FootprintCanvas(
                candles = footprintCandles,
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
private fun FootprintCanvas(
    candles: List<FootprintCandle>,
    viewport: com.example.ui.charts.ChartViewportState,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisPx = with(density) { (if (compactMode) 7.5.sp else 9.5.sp).toPx() }
    val cellPx = with(density) { (if (compactMode) 7.sp else 9.sp).toPx() }
    val footerPx = with(density) { (if (compactMode) 7.sp else 9.sp).toPx() }

    val axisPaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextSecondary, axisPx) }
    val badgePaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(VoidBlack, axisPx, bold = true) }
    val sellPaint = remember(cellPx) { ChartDrawHelper.createMonoPaint(TextPrimary, cellPx, Paint.Align.RIGHT) }
    val buyPaint = remember(cellPx) { ChartDrawHelper.createMonoPaint(TextPrimary, cellPx, Paint.Align.LEFT) }
    val sepPaint = remember(cellPx) { ChartDrawHelper.createMonoPaint(TextMuted, cellPx, Paint.Align.CENTER) }
    val footerPaint = remember(footerPx) { ChartDrawHelper.createMonoPaint(TextPrimary, footerPx, Paint.Align.CENTER, bold = true) }

    Canvas(
        modifier = modifier
            .background(VoidBlack)
            .then(if (compactMode) Modifier else Modifier.chartZoomPan(viewport, candles.size, 0.84f))
    ) {
        val visibleRange = viewport.visibleRange(candles.size)
        if (visibleRange.isEmpty()) return@Canvas

        val axisWidth = if (compactMode) 48.dp.toPx() else 70.dp.toPx()
        val footerHeight = if (compactMode) 22.dp.toPx() else 46.dp.toPx()
        val topPad = if (compactMode) 6.dp.toPx() else 12.dp.toPx()
        val plotW = (size.width - axisWidth).coerceAtLeast(40f)
        val plotH = (size.height - topPad - footerHeight).coerceAtLeast(30f)
        val axisLeft = size.width - axisWidth

        var minP = Double.POSITIVE_INFINITY
        var maxP = Double.NEGATIVE_INFINITY
        var maxCellVol = 1e-9
        for (idx in visibleRange) {
            val fp = candles[idx]
            if (fp.low < minP) minP = fp.low
            if (fp.high > maxP) maxP = fp.high
            for (lv in fp.levels) {
                if (lv.priceLevel < minP) minP = lv.priceLevel
                if (lv.priceLevel > maxP) maxP = lv.priceLevel
                if (lv.totalVolume > maxCellVol) maxCellVol = lv.totalVolume
            }
        }
        val pad = ((maxP - minP).coerceAtLeast(maxP * 0.0005)) * 0.08
        minP -= pad
        maxP += pad

        // 1. Price grid & right price axis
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

        // 2. Render each Footprint candle column
        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val colW = plotW / count
        val spineW = (colW * 0.07f).coerceIn(3f, 7f)
        val cellAreaPad = 3f
        val showCellText = colW >= (if (compactMode) 36.dp.toPx() else 52.dp.toPx())

        // Bottom delta/CVD table background
        val footerTop = topPad + plotH
        drawRect(
            color = ObsidianSurface,
            topLeft = Offset(0f, footerTop),
            size = Size(size.width, footerHeight)
        )
        drawLine(
            color = SteelBorder,
            start = Offset(0f, footerTop),
            end = Offset(size.width, footerTop),
            strokeWidth = 1.5f
        )

        for (idx in visibleRange) {
            val fp = candles[idx]
            val localI = idx - visibleRange.first
            val colLeft = localI * colW
            val colRight = colLeft + colW

            // Subtle column separator
            drawLine(
                color = GridLineColor.copy(alpha = 0.7f),
                start = Offset(colRight, topPad),
                end = Offset(colRight, size.height),
                strokeWidth = 1f
            )

            // Left OHLC candle spine
            val spineCenterX = colLeft + spineW * 0.5f + 2f
            val candleColor = if (fp.isBullish) BidEmerald else AskCrimson
            val yHigh = ChartDrawHelper.priceToY(fp.high, minP, maxP, topPad, plotH)
            val yLow = ChartDrawHelper.priceToY(fp.low, minP, maxP, topPad, plotH)
            val yOpen = ChartDrawHelper.priceToY(fp.open, minP, maxP, topPad, plotH)
            val yClose = ChartDrawHelper.priceToY(fp.close, minP, maxP, topPad, plotH)

            drawLine(
                color = candleColor.copy(alpha = 0.85f),
                start = Offset(spineCenterX, yHigh),
                end = Offset(spineCenterX, yLow),
                strokeWidth = 1.5f
            )
            drawRect(
                color = candleColor,
                topLeft = Offset(colLeft + 2f, min(yOpen, yClose)),
                size = Size(spineW, max(2f, abs(yClose - yOpen)))
            )

            // Footprint price-level cluster cells
            val clusterLeft = colLeft + spineW + cellAreaPad + 2f
            val clusterW = (colW - spineW - cellAreaPad * 2f - 3f).coerceAtLeast(8f)
            val clusterCenterX = clusterLeft + clusterW * 0.5f

            val rowPxHeight = if (fp.levels.size > 1) {
                val yA = ChartDrawHelper.priceToY(fp.levels.first().priceLevel, minP, maxP, topPad, plotH)
                val yB = ChartDrawHelper.priceToY(fp.levels.last().priceLevel, minP, maxP, topPad, plotH)
                (abs(yA - yB) / (fp.levels.size - 1)).coerceIn(8f, 34f)
            } else {
                20f
            }

            for (cell in fp.levels) {
                val cy = ChartDrawHelper.priceToY(cell.priceLevel, minP, maxP, topPad, plotH)
                val cellTop = cy - rowPxHeight * 0.46f
                val cellH = (rowPxHeight * 0.90f).coerceAtLeast(4f)
                if (cellTop + cellH < topPad || cellTop > footerTop) continue

                val volFrac = (cell.totalVolume / maxCellVol).toFloat().coerceIn(0.08f, 1f)
                val isBuyDom = cell.buyVolume >= cell.sellVolume
                val baseFill = when {
                    cell.isBuyImbalance -> BidEmerald.copy(alpha = 0.36f + volFrac * 0.25f)
                    cell.isSellImbalance -> AskCrimson.copy(alpha = 0.36f + volFrac * 0.25f)
                    isBuyDom -> BidEmerald.copy(alpha = 0.08f + volFrac * 0.22f)
                    else -> AskCrimson.copy(alpha = 0.08f + volFrac * 0.22f)
                }

                drawRect(
                    color = baseFill,
                    topLeft = Offset(clusterLeft, cellTop),
                    size = Size(clusterW, cellH)
                )

                // POC golden highlight box
                if (cell.isPoc) {
                    drawRect(
                        color = PocGold,
                        topLeft = Offset(clusterLeft, cellTop),
                        size = Size(clusterW, cellH),
                        style = Stroke(width = if (compactMode) 1.4f else 2.2f)
                    )
                }

                // "sell x buy" numbers inside each level
                if (showCellText && cellH >= cellPx * 0.95f) {
                    val baselineY = cy + cellPx * 0.34f
                    sellPaint.color = if (cell.isSellImbalance) AskCrimson.toArgb() else TextPrimary.toArgb()
                    sellPaint.isFakeBoldText = cell.isSellImbalance || cell.isPoc
                    buyPaint.color = if (cell.isBuyImbalance) BidEmerald.toArgb() else TextPrimary.toArgb()
                    buyPaint.isFakeBoldText = cell.isBuyImbalance || cell.isPoc

                    val sellStr = PriceFormatter.formatCompact(cell.sellVolume)
                    val buyStr = PriceFormatter.formatCompact(cell.buyVolume)

                    drawContext.canvas.nativeCanvas.drawText(sellStr, clusterCenterX - 5f, baselineY, sellPaint)
                    drawContext.canvas.nativeCanvas.drawText("×", clusterCenterX, baselineY, sepPaint)
                    drawContext.canvas.nativeCanvas.drawText(buyStr, clusterCenterX + 5f, baselineY, buyPaint)
                }
            }

            // Bottom Delta & Vol / CVD row strictly under each candle
            val deltaColor = if (fp.delta >= 0.0) BidEmerald else AskCrimson
            val deltaRowH = if (compactMode) footerHeight else footerHeight * 0.5f
            drawRect(
                color = deltaColor.copy(alpha = 0.16f),
                topLeft = Offset(colLeft + 1f, footerTop + 1f),
                size = Size((colW - 2f).coerceAtLeast(1f), deltaRowH - 2f)
            )
            footerPaint.color = deltaColor.toArgb()
            val sign = if (fp.delta >= 0) "+" else ""
            drawContext.canvas.nativeCanvas.drawText(
                "$sign${PriceFormatter.formatCompact(fp.delta)}",
                colLeft + colW * 0.5f,
                footerTop + deltaRowH * 0.65f,
                footerPaint
            )

            if (!compactMode) {
                // Second footer row: Total Volume / Timestamp
                val row2Top = footerTop + deltaRowH
                drawRect(
                    color = SlateElevated.copy(alpha = 0.6f),
                    topLeft = Offset(colLeft + 1f, row2Top),
                    size = Size((colW - 2f).coerceAtLeast(1f), footerHeight - deltaRowH - 1f)
                )
                footerPaint.color = TextSecondary.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    "V ${PriceFormatter.formatCompact(fp.totalVolume)}",
                    colLeft + colW * 0.5f,
                    row2Top + (footerHeight - deltaRowH) * 0.65f,
                    footerPaint
                )
            }
        }

        // Row labels on the right footer corner
        footerPaint.color = TextMuted.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            "DELTA",
            axisLeft + axisWidth * 0.5f,
            footerTop + (if (compactMode) footerHeight else footerHeight * 0.5f) * 0.65f,
            footerPaint
        )
        if (!compactMode) {
            drawContext.canvas.nativeCanvas.drawText(
                "VOL",
                axisLeft + axisWidth * 0.5f,
                footerTop + footerHeight * 0.82f,
                footerPaint
            )
        }

        // Live price marker
        val latest = candles.last()
        drawLivePriceBadge(
            price = latest.close,
            isBullish = latest.isBullish,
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
    }
}
