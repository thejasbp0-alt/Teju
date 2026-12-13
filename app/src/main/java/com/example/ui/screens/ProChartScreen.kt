package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Candle
import com.example.domain.model.ChartDrawing
import com.example.domain.model.ComputedIndicator
import com.example.domain.model.DrawingToolType
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorPresetItem
import com.example.domain.model.IndicatorType
import com.example.domain.model.PriceFormatter
import com.example.ui.charts.ChartDrawHelper
import com.example.ui.charts.ChartDrawHelper.drawCandlesticks
import com.example.ui.charts.ChartDrawHelper.drawHorizontalTag
import com.example.ui.charts.ChartDrawHelper.drawLivePriceBadge
import com.example.ui.charts.ChartDrawHelper.drawPriceGridAndAxis
import com.example.ui.charts.ChartDrawHelper.drawTimeAxis
import com.example.ui.charts.ChartViewportState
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
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun ProChartScreen(
    candles: List<Candle>,
    activeIndicators: List<IndicatorConfig>,
    computedIndicators: List<ComputedIndicator>,
    savedPresets: List<IndicatorPresetItem>,
    activeDrawingTool: DrawingToolType,
    drawings: List<ChartDrawing>,
    onToggleIndicatorType: (IndicatorType) -> Unit,
    onAddIndicatorInstance: (IndicatorType) -> Unit,
    onUpdateIndicator: (IndicatorConfig) -> Unit,
    onRemoveIndicator: (String) -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (IndicatorPresetItem) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onSelectDrawingTool: (DrawingToolType) -> Unit,
    onAddDrawing: (ChartDrawing) -> Unit,
    onUndoDrawing: () -> Unit,
    onClearDrawings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewport = rememberChartViewportState(initialVisibleCount = 68f, minVisibleCount = 14f, maxVisibleCount = 240f)
    var showIndicatorSheet by remember { mutableStateOf(false) }
    var pendingAnchor by remember { mutableStateOf<Pair<Float, Double>?>(null) }

    val overlayIndicators = remember(computedIndicators) {
        computedIndicators.filter { it.config.type.isOverlay }
    }
    val oscillatorIndicators = remember(computedIndicators) {
        computedIndicators.filter { !it.config.type.isOverlay }.take(3)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .testTag("pro_chart_screen")
    ) {
        // Row 1: Indicator Picker button + Active Indicator Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyanAccent.copy(alpha = 0.16f))
                    .border(1.dp, CyanAccent, RoundedCornerShape(8.dp))
                    .clickable { showIndicatorSheet = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("open_indicators_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "Indicators (${activeIndicators.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                activeIndicators.forEach { ind ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(SlatePanel)
                            .border(1.dp, Color(ind.colorArgb).copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                            .clickable { showIndicatorSheet = true }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(ind.colorArgb))
                        )
                        Text(
                            text = ind.labelWithParams(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove ${ind.type.shortName}",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(12.dp)
                                .clickable { onRemoveIndicator(ind.id) }
                        )
                    }
                }
            }
        }

        // Row 2: Drawing Tools Toolbar (Trendline, H-Line, Rectangle, Fibonacci, Undo, Clear)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlatePanel)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                DrawingToolType.entries.forEach { tool ->
                    val active = activeDrawingTool == tool
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) PocGold.copy(alpha = 0.2f) else ObsidianSurface)
                            .border(1.dp, if (active) PocGold else SteelBorder, RoundedCornerShape(6.dp))
                            .clickable {
                                pendingAnchor = null
                                onSelectDrawingTool(tool)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("draw_tool_${tool.name.lowercase()}")
                    ) {
                        Text(
                            text = tool.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) PocGold else TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            if (drawings.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianSurface)
                            .clickable(onClick = onUndoDrawing)
                            .padding(5.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo drawing", tint = TextSecondary, modifier = Modifier.size(14.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianSurface)
                            .clickable(onClick = onClearDrawings)
                            .padding(5.dp)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear drawings", tint = AskCrimson, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        if (activeDrawingTool != DrawingToolType.NONE) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PocGold.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                val hint = when {
                    activeDrawingTool == DrawingToolType.HORIZONTAL_LINE -> "Tap chart at any price to place Horizontal Line"
                    pendingAnchor == null -> "Tap chart to place Point 1 for ${activeDrawingTool.label}"
                    else -> "Tap chart to place Point 2 to complete ${activeDrawingTool.label}"
                }
                Text(hint, style = MaterialTheme.typography.labelSmall, color = PocGold)
            }
        }

        if (candles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CyanAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Loading Pro Chart...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            // Main Price + Overlays + Drawings Canvas
            val mainWeight = when (oscillatorIndicators.size) {
                0 -> 1f
                1 -> 0.72f
                2 -> 0.58f
                else -> 0.48f
            }

            ProMainChartCanvas(
                candles = candles,
                overlays = overlayIndicators,
                drawings = drawings,
                activeTool = activeDrawingTool,
                pendingAnchor = pendingAnchor,
                viewport = viewport,
                onTapChart = { idx, price ->
                    when (activeDrawingTool) {
                        DrawingToolType.NONE -> Unit
                        DrawingToolType.HORIZONTAL_LINE -> {
                            onAddDrawing(
                                ChartDrawing(
                                    id = UUID.randomUUID().toString(),
                                    type = DrawingToolType.HORIZONTAL_LINE,
                                    startIndex = idx,
                                    startPrice = price,
                                    endIndex = idx,
                                    endPrice = price,
                                    colorArgb = 0xFF38BDF8
                                )
                            )
                        }
                        else -> {
                            val first = pendingAnchor
                            if (first == null) {
                                pendingAnchor = idx to price
                            } else {
                                onAddDrawing(
                                    ChartDrawing(
                                        id = UUID.randomUUID().toString(),
                                        type = activeDrawingTool,
                                        startIndex = first.first,
                                        startPrice = first.second,
                                        endIndex = idx,
                                        endPrice = price,
                                        colorArgb = if (activeDrawingTool == DrawingToolType.FIBONACCI) 0xFFF59E0B else 0xFF38BDF8
                                    )
                                )
                                pendingAnchor = null
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(mainWeight)
            )

            // Stacked synchronized oscillator sub-panes (RSI, MACD, Stoch, ADX, CVD, etc.)
            oscillatorIndicators.forEach { osc ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SteelBorder)
                )
                OscillatorSubPaneCanvas(
                    candlesCount = candles.size,
                    computed = osc,
                    viewport = viewport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight((1f - mainWeight) / oscillatorIndicators.size)
                )
            }
        }
    }

    if (showIndicatorSheet) {
        IndicatorLibrarySheet(
            activeIndicators = activeIndicators,
            savedPresets = savedPresets,
            onToggleIndicatorType = onToggleIndicatorType,
            onAddInstance = onAddIndicatorInstance,
            onUpdateIndicator = onUpdateIndicator,
            onRemoveIndicator = onRemoveIndicator,
            onSavePreset = onSavePreset,
            onApplyPreset = onApplyPreset,
            onDeletePreset = onDeletePreset,
            onDismiss = { showIndicatorSheet = false }
        )
    }
}

@Composable
private fun ProMainChartCanvas(
    candles: List<Candle>,
    overlays: List<ComputedIndicator>,
    drawings: List<ChartDrawing>,
    activeTool: DrawingToolType,
    pendingAnchor: Pair<Float, Double>?,
    viewport: ChartViewportState,
    onTapChart: (Float, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisPx = with(density) { 10.sp.toPx() }
    val tagPx = with(density) { 9.sp.toPx() }

    val axisPaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextSecondary, axisPx) }
    val timePaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(TextMuted, axisPx, Paint.Align.CENTER) }
    val badgePaint = remember(axisPx) { ChartDrawHelper.createMonoPaint(VoidBlack, axisPx, bold = true) }
    val tagPaint = remember(tagPx) { ChartDrawHelper.createMonoPaint(TextPrimary, tagPx, bold = true) }

    // Track last computed price bounds so tap-to-draw maps exact pixel -> (candleIndex, price)
    var lastBounds by remember { mutableStateOf(Triple(0.0, 1.0, IntRange.EMPTY)) }

    Canvas(
        modifier = modifier
            .background(VoidBlack)
            .chartZoomPan(viewport, candles.size, 0.85f)
            .pointerInput(activeTool, candles.size) {
                detectTapGestures { offset ->
                    if (activeTool == DrawingToolType.NONE) return@detectTapGestures
                    val (minP, maxP, range) = lastBounds
                    if (range.isEmpty()) return@detectTapGestures
                    val axisW = 72.dp.toPx()
                    val plotW = (size.width - axisW).coerceAtLeast(36f)
                    val topPad = 14.dp.toPx()
                    val timeH = 22.dp.toPx()
                    val plotH = (size.height - topPad - timeH).coerceAtLeast(24f)
                    if (offset.x > plotW) return@detectTapGestures

                    val count = (range.last - range.first + 1).coerceAtLeast(1)
                    val slotW = plotW / count
                    val tappedIndex = range.first + (offset.x / slotW)
                    val tappedPrice = ChartDrawHelper.yToPrice(offset.y, minP, maxP, topPad, plotH)
                    onTapChart(tappedIndex, tappedPrice)
                }
            }
    ) {
        val visibleRange = viewport.visibleRange(candles.size)
        if (visibleRange.isEmpty()) return@Canvas

        val axisWidth = 72.dp.toPx()
        val timeAxisH = 22.dp.toPx()
        val topPad = 14.dp.toPx()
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
        val pad = ((maxP - minP).coerceAtLeast(maxP * 0.001)) * 0.09
        minP -= pad
        maxP += pad
        lastBounds = Triple(minP, maxP, visibleRange)

        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val slotW = plotW / count

        // 1. Price Grid & Right Axis
        drawPriceGridAndAxis(0f, topPad, plotW, plotH, axisLeft, minP, maxP, 6, axisPaint)

        // 2. Volume Profile Overlay (if enabled)
        overlays.firstOrNull { it.volumeProfileOverlay != null }?.volumeProfileOverlay?.let { vp ->
            val maxBarW = plotW * 0.22f
            for (bin in vp.bins) {
                val yTop = ChartDrawHelper.priceToY(bin.priceHigh, minP, maxP, topPad, plotH)
                val yBot = ChartDrawHelper.priceToY(bin.priceLow, minP, maxP, topPad, plotH)
                if (yBot < topPad || yTop > topPad + plotH) continue
                val cTop = yTop.coerceIn(topPad, topPad + plotH)
                val cBot = yBot.coerceIn(topPad, topPad + plotH)
                val barW = ((bin.totalVolume / vp.maxBinVolume).toFloat().coerceIn(0f, 1f)) * maxBarW
                drawRect(
                    color = (if (bin.isPoc) PocGold else CyanAccent).copy(alpha = if (bin.isPoc) 0.45f else 0.18f),
                    topLeft = Offset(axisLeft - barW, cTop),
                    size = Size(barW, (cBot - cTop - 1f).coerceAtLeast(1.5f))
                )
            }
        }

        // 3. Band Fills (Bollinger, Keltner, Donchian, Ichimoku Cloud)
        for (ov in overlays) {
            val fill = ov.bandFill ?: continue
            for (i in visibleRange) {
                if (i == visibleRange.first) continue
                val u0 = fill.upper.getOrNull(i - 1) ?: continue
                val l0 = fill.lower.getOrNull(i - 1) ?: continue
                val u1 = fill.upper.getOrNull(i) ?: continue
                val l1 = fill.lower.getOrNull(i) ?: continue
                val x0 = ((i - 1 - visibleRange.first) + 0.5f) * slotW
                val x1 = ((i - visibleRange.first) + 0.5f) * slotW
                val path = Path().apply {
                    moveTo(x0, ChartDrawHelper.priceToY(u0, minP, maxP, topPad, plotH))
                    lineTo(x1, ChartDrawHelper.priceToY(u1, minP, maxP, topPad, plotH))
                    lineTo(x1, ChartDrawHelper.priceToY(l1, minP, maxP, topPad, plotH))
                    lineTo(x0, ChartDrawHelper.priceToY(l0, minP, maxP, topPad, plotH))
                    close()
                }
                val col = Color(if (u1 >= l1) fill.bullishColorArgb else fill.bearishColorArgb)
                drawPath(path, color = col)
            }
        }

        // 4. Candlesticks
        drawCandlesticks(candles, visibleRange, 0f, topPad, plotW, plotH, minP, maxP)

        // 5. Overlay Indicator Lines, Supertrend, PSAR dots, and Horizontal Levels (Fib/Pivots/S&R)
        for (ov in overlays) {
            for (series in ov.lines) {
                if (series.isDots) {
                    val dotCol = Color(series.colorArgb)
                    for (i in visibleRange) {
                        val v = series.values.getOrNull(i) ?: continue
                        if (v < minP || v > maxP) continue
                        val x = ((i - visibleRange.first) + 0.5f) * slotW
                        val y = ChartDrawHelper.priceToY(v, minP, maxP, topPad, plotH)
                        drawCircle(dotCol, radius = 2.6f, center = Offset(x, y))
                    }
                } else if (ov.supertrendDirection.isNotEmpty()) {
                    for (i in visibleRange) {
                        if (i == visibleRange.first) continue
                        val v0 = series.values.getOrNull(i - 1) ?: continue
                        val v1 = series.values.getOrNull(i) ?: continue
                        val isUp = ov.supertrendDirection.getOrNull(i) ?: true
                        val x0 = ((i - 1 - visibleRange.first) + 0.5f) * slotW
                        val x1 = ((i - visibleRange.first) + 0.5f) * slotW
                        val y0 = ChartDrawHelper.priceToY(v0, minP, maxP, topPad, plotH)
                        val y1 = ChartDrawHelper.priceToY(v1, minP, maxP, topPad, plotH)
                        drawLine(
                            color = if (isUp) BidEmerald else AskCrimson,
                            start = Offset(x0, y0),
                            end = Offset(x1, y1),
                            strokeWidth = 2.4f
                        )
                    }
                } else {
                    val path = Path()
                    var started = false
                    for (i in visibleRange) {
                        val v = series.values.getOrNull(i)
                        if (v == null) {
                            started = false
                            continue
                        }
                        val x = ((i - visibleRange.first) + 0.5f) * slotW
                        val y = ChartDrawHelper.priceToY(v, minP, maxP, topPad, plotH).coerceIn(topPad - 40f, topPad + plotH + 40f)
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(series.colorArgb),
                        style = Stroke(
                            width = 2.0f,
                            pathEffect = if (series.isDashed) PathEffect.dashPathEffect(floatArrayOf(8f, 5f)) else null
                        )
                    )
                }
            }

            for (lv in ov.levels) {
                val y = ChartDrawHelper.priceToY(lv.price, minP, maxP, topPad, plotH)
                if (y in topPad..(topPad + plotH)) {
                    drawHorizontalTag(lv.label, lv.price, y, 0f, axisLeft, Color(lv.colorArgb), lv.isDashed, tagPaint)
                }
            }
        }

        // 6. User Interactive Drawings (Trendline, Horizontal Line, Rectangle, Fibonacci)
        for (d in drawings) {
            val col = Color(d.colorArgb)
            val x1 = (d.startIndex - visibleRange.first) * slotW
            val y1 = ChartDrawHelper.priceToY(d.startPrice, minP, maxP, topPad, plotH)
            val x2 = (d.endIndex - visibleRange.first) * slotW
            val y2 = ChartDrawHelper.priceToY(d.endPrice, minP, maxP, topPad, plotH)

            when (d.type) {
                DrawingToolType.HORIZONTAL_LINE -> {
                    if (y1 in topPad..(topPad + plotH)) {
                        drawHorizontalTag("LINE", d.startPrice, y1, 0f, axisLeft, col, dashed = false, paint = tagPaint)
                    }
                }
                DrawingToolType.TRENDLINE -> {
                    drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.4f)
                    drawCircle(col, 4.5f, Offset(x1, y1))
                    drawCircle(col, 4.5f, Offset(x2, y2))
                }
                DrawingToolType.RECTANGLE -> {
                    val left = min(x1, x2)
                    val top = min(y1, y2)
                    val w = abs(x2 - x1).coerceAtLeast(4f)
                    val h = abs(y2 - y1).coerceAtLeast(4f)
                    drawRect(col.copy(alpha = 0.16f), Offset(left, top), Size(w, h))
                    drawRect(col, Offset(left, top), Size(w, h), style = Stroke(2f))
                }
                DrawingToolType.FIBONACCI -> {
                    val left = min(x1, x2)
                    val right = max(x1, x2).coerceAtLeast(left + 60f)
                    val diff = d.endPrice - d.startPrice
                    listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0).forEach { r ->
                        val px = d.startPrice + diff * r
                        val fy = ChartDrawHelper.priceToY(px, minP, maxP, topPad, plotH)
                        drawLine(col.copy(alpha = 0.85f), Offset(left, fy), Offset(right, fy), strokeWidth = 1.6f)
                        tagPaint.color = col.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(
                            "${String.format("%.1f", r * 100)}% (${PriceFormatter.formatPrice(px)})",
                            left + 4f,
                            fy - 3f,
                            tagPaint
                        )
                    }
                }
                DrawingToolType.NONE -> Unit
            }
        }

        // Pending first anchor dot while drawing 2-point tools
        pendingAnchor?.let { (aIdx, aPrice) ->
            val ax = (aIdx - visibleRange.first) * slotW
            val ay = ChartDrawHelper.priceToY(aPrice, minP, maxP, topPad, plotH)
            drawCircle(PocGold, 6f, Offset(ax, ay))
        }

        // 7. Live Price Badge & Time Axis
        val last = candles.last()
        drawLivePriceBadge(last.close, last.isBullish, minP, maxP, 0f, topPad, plotW, plotH, axisLeft, axisWidth, badgePaint)
        drawTimeAxis(candles, visibleRange, 0f, plotW, size.height - 5.dp.toPx(), timePaint)
    }
}

@Composable
private fun OscillatorSubPaneCanvas(
    candlesCount: Int,
    computed: ComputedIndicator,
    viewport: ChartViewportState,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val labelPx = with(density) { 8.5.sp.toPx() }
    val labelPaint = remember(labelPx) { ChartDrawHelper.createMonoPaint(TextSecondary, labelPx) }
    val titlePaint = remember(labelPx) { ChartDrawHelper.createMonoPaint(Color(computed.config.colorArgb), labelPx, bold = true) }

    Canvas(
        modifier = modifier
            .background(ObsidianSurface)
            .chartZoomPan(viewport, candlesCount, 0.85f)
    ) {
        val visibleRange = viewport.visibleRange(candlesCount)
        if (visibleRange.isEmpty()) return@Canvas

        val axisWidth = 72.dp.toPx()
        val plotW = (size.width - axisWidth).coerceAtLeast(36f)
        val topPad = 14.dp.toPx()
        val botPad = 6.dp.toPx()
        val plotH = (size.height - topPad - botPad).coerceAtLeast(16f)
        val axisLeft = size.width - axisWidth

        var minV = Double.POSITIVE_INFINITY
        var maxV = Double.NEGATIVE_INFINITY
        computed.guideLines.forEach { g ->
            if (g < minV) minV = g
            if (g > maxV) maxV = g
        }
        computed.lines.forEach { s ->
            for (i in visibleRange) {
                val v = s.values.getOrNull(i) ?: continue
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
        }
        computed.histograms.forEach { h ->
            for (i in visibleRange) {
                val v = h.values.getOrNull(i) ?: continue
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
        }
        if (!minV.isFinite() || !maxV.isFinite()) {
            minV = 0.0
            maxV = 100.0
        }
        val span = (maxV - minV).coerceAtLeast(1e-6)
        minV -= span * 0.08
        maxV += span * 0.08

        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val slotW = plotW / count

        // Guide lines (e.g., 70/30 RSI, 0 MACD)
        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
        computed.guideLines.forEach { g ->
            val y = ChartDrawHelper.priceToY(g, minV, maxV, topPad, plotH)
            drawLine(GridLineColor, Offset(0f, y), Offset(axisLeft, y), strokeWidth = 1f, pathEffect = dash)
            drawContext.canvas.nativeCanvas.drawText(
                PriceFormatter.formatCompact(g),
                axisLeft + 6f,
                y + labelPx * 0.32f,
                labelPaint
            )
        }

        // Histograms (MACD / CVD Delta)
        val zeroY = ChartDrawHelper.priceToY(0.0, minV, maxV, topPad, plotH).coerceIn(topPad, topPad + plotH)
        computed.histograms.forEach { hist ->
            val barW = (slotW * 0.6f).coerceIn(1.5f, 16f)
            for (i in visibleRange) {
                val v = hist.values.getOrNull(i) ?: continue
                val cx = ((i - visibleRange.first) + 0.5f) * slotW
                val vy = ChartDrawHelper.priceToY(v, minV, maxV, topPad, plotH)
                val col = Color(if (v >= 0.0) hist.positiveColorArgb else hist.negativeColorArgb).copy(alpha = 0.55f)
                drawRect(
                    color = col,
                    topLeft = Offset(cx - barW * 0.5f, min(zeroY, vy)),
                    size = Size(barW, max(1.5f, abs(vy - zeroY)))
                )
            }
        }

        // Oscillator Lines
        computed.lines.forEach { series ->
            val path = Path()
            var started = false
            for (i in visibleRange) {
                val v = series.values.getOrNull(i)
                if (v == null) {
                    started = false
                    continue
                }
                val x = ((i - visibleRange.first) + 0.5f) * slotW
                val y = ChartDrawHelper.priceToY(v, minV, maxV, topPad, plotH)
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
            }
            drawPath(path, Color(series.colorArgb), style = Stroke(width = 1.9f))
        }

        // Axis separator
        drawLine(GridLineColor, Offset(axisLeft, 0f), Offset(axisLeft, size.height), strokeWidth = 1.2f)

        // Pane title + latest value readout
        val latestVal = computed.lines.firstOrNull()?.values?.lastOrNull { it != null }
        val latestText = latestVal?.let { " ${PriceFormatter.formatCompact(it)}" } ?: ""
        drawContext.canvas.nativeCanvas.drawText(
            "${computed.config.labelWithParams()}$latestText",
            8f,
            11.dp.toPx(),
            titlePaint
        )
    }
}
