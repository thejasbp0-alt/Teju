package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.HeatmapState
import com.example.domain.model.PriceFormatter
import com.example.ui.charts.ChartDrawHelper
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GridLineColor
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.max
import kotlin.math.sqrt

@Composable
fun HeatmapScreen(
    heatmapState: HeatmapState,
    onToggleRecording: () -> Unit,
    onClearBuffer: () -> Unit,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .testTag(if (compactMode) "dashboard_heatmap" else "heatmap_screen")
    ) {
        if (!compactMode) {
            val latest = heatmapState.latestBook
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Record / Pause control
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (heatmapState.isRecording) BidEmerald.copy(alpha = 0.16f) else SlatePanel)
                            .border(
                                1.dp,
                                if (heatmapState.isRecording) BidEmerald else SteelBorder,
                                RoundedCornerShape(7.dp)
                            )
                            .clickable(onClick = onToggleRecording)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("heatmap_record_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (heatmapState.isRecording) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Toggle recording",
                            tint = if (heatmapState.isRecording) BidEmerald else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (heatmapState.isRecording) "REC" else "PAUSED",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (heatmapState.isRecording) BidEmerald else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Clear buffer button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(SlatePanel)
                            .border(1.dp, SteelBorder, RoundedCornerShape(7.dp))
                            .clickable(onClick = onClearBuffer)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("heatmap_clear_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear heatmap buffer",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (heatmapState.isBackgroundRecording) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(PocGold.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = null,
                                tint = PocGold,
                                modifier = Modifier.size(8.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("BG REC", style = MaterialTheme.typography.labelSmall, color = PocGold)
                        }
                    }
                }

                // Live spread & depth summary
                if (latest != null) {
                    val totalBid = latest.bids.take(15).sumOf { it.quantity }
                    val totalAsk = latest.asks.take(15).sumOf { it.quantity }
                    val bidPct = if (totalBid + totalAsk > 0) (totalBid / (totalBid + totalAsk) * 100.0) else 50.0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${heatmapState.slices.size} frames",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "BID ${String.format("%.0f", bidPct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (bidPct >= 50.0) BidEmerald else AskCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (heatmapState.slices.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CyanAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Recording live order book liquidity...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            BookmapHeatmapCanvas(
                state = heatmapState,
                compactMode = compactMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun BookmapHeatmapCanvas(
    state: HeatmapState,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisPx = with(density) { (if (compactMode) 7.5.sp else 9.5.sp).toPx() }
    val depthPx = with(density) { (if (compactMode) 6.5.sp else 8.5.sp).toPx() }

    val axisPaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextSecondary, axisPx) }
    val depthPaint = remember(depthPx) { ChartDrawHelper.createMonoPaint(TextPrimary, depthPx, Paint.Align.RIGHT) }

    // Zoom factor (price zoom) & pan offset (vertical price shift / horizontal time zoom)
    var priceZoom by remember { mutableFloatStateOf(1f) }
    var visibleSlicesCount by remember { mutableFloatStateOf(if (compactMode) 80f else 150f) }

    Canvas(
        modifier = modifier
            .background(VoidBlack)
            .then(
                if (compactMode) Modifier else Modifier.pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        priceZoom = (priceZoom * zoom).coerceIn(0.4f, 4.0f)
                        visibleSlicesCount = (visibleSlicesCount - pan.x * 0.25f).coerceIn(30f, 420f)
                    }
                }
            )
    ) {
        val slices = state.slices
        if (slices.isEmpty()) return@Canvas

        val visibleCount = visibleSlicesCount.toInt().coerceIn(1, slices.size)
        val shownSlices = slices.takeLast(visibleCount)
        val latestBook = state.latestBook ?: return@Canvas

        val priceAxisW = if (compactMode) 46.dp.toPx() else 64.dp.toPx()
        val depthLadderW = if (compactMode) 44.dp.toPx() else 84.dp.toPx()
        val heatmapW = (size.width - priceAxisW - depthLadderW).coerceAtLeast(40f)
        val ladderLeft = heatmapW
        val axisLeft = heatmapW + depthLadderW
        val plotTop = if (compactMode) 6.dp.toPx() else 10.dp.toPx()
        val plotH = (size.height - plotTop - 8.dp.toPx()).coerceAtLeast(24f)

        // Compute dynamic price window centered around latest mid-price & visible book range
        val mid = latestBook.midPrice
        val bookLow = latestBook.bids.lastOrNull()?.price ?: (mid * 0.998)
        val bookHigh = latestBook.asks.lastOrNull()?.price ?: (mid * 1.002)
        val baseHalfSpan = max(mid - bookLow, bookHigh - mid).coerceAtLeast(mid * 0.0008)
        val zoomedHalfSpan = baseHalfSpan / priceZoom
        val minP = mid - zoomedHalfSpan
        val maxP = mid + zoomedHalfSpan
        val priceSpan = (maxP - minP).coerceAtLeast(1e-9)

        val maxLiq = state.maxLiquidityObserved.coerceAtLeast(1e-6)
        val sliceW = (heatmapW / shownSlices.size.coerceAtLeast(1)).coerceAtLeast(1.5f)
        val bandH = (plotH / 38f).coerceIn(2.5f, 12f)

        // 1. Render Liquidity Heatmap cells across recorded time slices
        for (i in shownSlices.indices) {
            val s = shownSlices[i]
            val x = i * sliceW
            val cellW = sliceW + 0.8f

            for (bid in s.bidLevels) {
                if (bid.price < minP || bid.price > maxP) continue
                val y = ChartDrawHelper.priceToY(bid.price, minP, maxP, plotTop, plotH)
                val intensity = sqrt((bid.quantity / maxLiq).coerceIn(0.0, 1.0)).toFloat()
                if (intensity < 0.06f) continue
                drawRect(
                    color = thermalBookmapColor(intensity, isBid = true),
                    topLeft = Offset(x, y - bandH * 0.5f),
                    size = Size(cellW, bandH)
                )
            }
            for (ask in s.askLevels) {
                if (ask.price < minP || ask.price > maxP) continue
                val y = ChartDrawHelper.priceToY(ask.price, minP, maxP, plotTop, plotH)
                val intensity = sqrt((ask.quantity / maxLiq).coerceIn(0.0, 1.0)).toFloat()
                if (intensity < 0.06f) continue
                drawRect(
                    color = thermalBookmapColor(intensity, isBid = false),
                    topLeft = Offset(x, y - bandH * 0.5f),
                    size = Size(cellW, bandH)
                )
            }
        }

        // 2. Render Best Bid, Best Ask, and Mid-Price trajectory lines
        val bidPath = Path()
        val askPath = Path()
        val midPath = Path()
        for (i in shownSlices.indices) {
            val s = shownSlices[i]
            val x = (i + 0.5f) * sliceW
            val yBid = ChartDrawHelper.priceToY(s.bestBid, minP, maxP, plotTop, plotH).coerceIn(plotTop, plotTop + plotH)
            val yAsk = ChartDrawHelper.priceToY(s.bestAsk, minP, maxP, plotTop, plotH).coerceIn(plotTop, plotTop + plotH)
            val yMid = ChartDrawHelper.priceToY(s.midPrice, minP, maxP, plotTop, plotH).coerceIn(plotTop, plotTop + plotH)
            if (i == 0) {
                bidPath.moveTo(x, yBid)
                askPath.moveTo(x, yAsk)
                midPath.moveTo(x, yMid)
            } else {
                bidPath.lineTo(x, yBid)
                askPath.lineTo(x, yAsk)
                midPath.lineTo(x, yMid)
            }
        }
        drawPath(bidPath, color = BidEmerald.copy(alpha = 0.75f), style = Stroke(width = 1.4f))
        drawPath(askPath, color = AskCrimson.copy(alpha = 0.75f), style = Stroke(width = 1.4f))
        drawPath(midPath, color = Color.White.copy(alpha = 0.92f), style = Stroke(width = 2.0f))

        // 3. Render Trade Bubbles along price line (green buy / red sell, sized by volume)
        val maxTradeQty = shownSlices
            .asSequence()
            .flatMap { it.trades.asSequence() }
            .maxOfOrNull { it.quantity }
            ?.coerceAtLeast(1e-6) ?: 1.0

        val minR = if (compactMode) 2.5f else 4f
        val maxR = if (compactMode) 9f else 22f
        for (i in shownSlices.indices) {
            val s = shownSlices[i]
            if (s.trades.isEmpty()) continue
            val x = (i + 0.5f) * sliceW
            // Aggregate per-slice buy & sell burst to stay buttery 60fps even during heavy tape
            var buyQty = 0.0
            var buyPxSum = 0.0
            var sellQty = 0.0
            var sellPxSum = 0.0
            for (t in s.trades) {
                if (t.isBuy) {
                    buyQty += t.quantity
                    buyPxSum += t.price * t.quantity
                } else {
                    sellQty += t.quantity
                    sellPxSum += t.price * t.quantity
                }
            }
            if (buyQty > 0.0) {
                val avgPx = buyPxSum / buyQty
                if (avgPx in minP..maxP) {
                    val cy = ChartDrawHelper.priceToY(avgPx, minP, maxP, plotTop, plotH)
                    val r = minR + (maxR - minR) * sqrt((buyQty / (maxTradeQty * 2.5)).coerceIn(0.02, 1.0)).toFloat()
                    drawCircle(BidEmerald.copy(alpha = 0.45f), r, Offset(x, cy))
                    drawCircle(BidEmerald, r, Offset(x, cy), style = Stroke(1.6f))
                }
            }
            if (sellQty > 0.0) {
                val avgPx = sellPxSum / sellQty
                if (avgPx in minP..maxP) {
                    val cy = ChartDrawHelper.priceToY(avgPx, minP, maxP, plotTop, plotH)
                    val r = minR + (maxR - minR) * sqrt((sellQty / (maxTradeQty * 2.5)).coerceIn(0.02, 1.0)).toFloat()
                    drawCircle(AskCrimson.copy(alpha = 0.45f), r, Offset(x, cy))
                    drawCircle(AskCrimson, r, Offset(x, cy), style = Stroke(1.6f))
                }
            }
        }

        // 4. Right-Side Live Bid/Ask Depth Bar Ladder
        drawRect(
            color = ObsidianSurface,
            topLeft = Offset(ladderLeft, 0f),
            size = Size(depthLadderW, size.height)
        )
        drawLine(
            color = SteelBorder,
            start = Offset(ladderLeft, 0f),
            end = Offset(ladderLeft, size.height),
            strokeWidth = 1.5f
        )

        val currentBookMax = max(
            latestBook.bids.maxOfOrNull { it.quantity } ?: 1.0,
            latestBook.asks.maxOfOrNull { it.quantity } ?: 1.0
        ).coerceAtLeast(1e-6)

        val ladderBarH = (plotH / 32f).coerceIn(4f, 13f)
        for (bid in latestBook.bids) {
            if (bid.price < minP || bid.price > maxP) continue
            val y = ChartDrawHelper.priceToY(bid.price, minP, maxP, plotTop, plotH)
            val barW = ((bid.quantity / currentBookMax).toFloat().coerceIn(0.05f, 1f)) * (depthLadderW - 6f)
            drawRect(
                color = BidEmerald.copy(alpha = 0.72f),
                topLeft = Offset(ladderLeft + 2f, y - ladderBarH * 0.45f),
                size = Size(barW, ladderBarH * 0.9f)
            )
            if (!compactMode && ladderBarH >= depthPx) {
                drawContext.canvas.nativeCanvas.drawText(
                    PriceFormatter.formatCompact(bid.quantity),
                    axisLeft - 4f,
                    y + depthPx * 0.32f,
                    depthPaint
                )
            }
        }
        for (ask in latestBook.asks) {
            if (ask.price < minP || ask.price > maxP) continue
            val y = ChartDrawHelper.priceToY(ask.price, minP, maxP, plotTop, plotH)
            val barW = ((ask.quantity / currentBookMax).toFloat().coerceIn(0.05f, 1f)) * (depthLadderW - 6f)
            drawRect(
                color = AskCrimson.copy(alpha = 0.72f),
                topLeft = Offset(ladderLeft + 2f, y - ladderBarH * 0.45f),
                size = Size(barW, ladderBarH * 0.9f)
            )
            if (!compactMode && ladderBarH >= depthPx) {
                drawContext.canvas.nativeCanvas.drawText(
                    PriceFormatter.formatCompact(ask.quantity),
                    axisLeft - 4f,
                    y + depthPx * 0.32f,
                    depthPaint
                )
            }
        }

        // 5. Right Price Axis
        drawLine(
            color = GridLineColor,
            start = Offset(axisLeft, 0f),
            end = Offset(axisLeft, size.height),
            strokeWidth = 1.2f
        )
        val gridSteps = if (compactMode) 4 else 7
        for (g in 0..gridSteps) {
            val frac = g.toFloat() / gridSteps
            val y = plotTop + plotH * frac
            val px = maxP - priceSpan * frac
            drawLine(
                color = GridLineColor.copy(alpha = 0.4f),
                start = Offset(0f, y),
                end = Offset(heatmapW, y),
                strokeWidth = 0.8f
            )
            drawContext.canvas.nativeCanvas.drawText(
                PriceFormatter.formatPrice(px),
                axisLeft + 4f,
                y + axisPx * 0.34f,
                axisPaint
            )
        }

        // Highlight live mid-price pill on axis
        val midY = ChartDrawHelper.priceToY(mid, minP, maxP, plotTop, plotH).coerceIn(plotTop + 10f, plotTop + plotH - 10f)
        drawRect(
            color = CyanAccent,
            topLeft = Offset(axisLeft + 2f, midY - axisPx * 0.7f),
            size = Size((priceAxisW - 4f).coerceAtLeast(32f), axisPx * 1.45f)
        )
        val savedColor = axisPaint.color
        axisPaint.color = VoidBlack.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            PriceFormatter.formatPrice(mid),
            axisLeft + 5f,
            midY + axisPx * 0.35f,
            axisPaint
        )
        axisPaint.color = savedColor
    }
}

/**
 * Perceptually calibrated Bookmap thermal color ramp:
 * Low liquidity -> Deep navy/indigo
 * Medium liquidity -> Electric cyan (bid) / magenta-violet (ask)
 * High liquidity wall -> Molten amber gold -> Incandescent yellow-white
 */
private fun thermalBookmapColor(intensity: Float, isBid: Boolean): Color {
    val t = intensity.coerceIn(0f, 1f)
    val c0 = Color(0xFF0A1428)
    val c1 = if (isBid) Color(0xFF0E4A6F) else Color(0xFF3E1848)
    val c2 = if (isBid) Color(0xFF06B6D4) else Color(0xFFD946EF)
    val c3 = Color(0xFFF59E0B)
    val c4 = Color(0xFFFEF08A)

    val col = when {
        t < 0.28f -> lerp(c0, c1, t / 0.28f)
        t < 0.58f -> lerp(c1, c2, (t - 0.28f) / 0.30f)
        t < 0.84f -> lerp(c2, c3, (t - 0.58f) / 0.26f)
        else -> lerp(c3, c4, (t - 0.84f) / 0.16f)
    }
    return col.copy(alpha = (0.35f + t * 0.65f).coerceIn(0.35f, 1f))
}
