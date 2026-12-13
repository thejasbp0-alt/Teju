package com.example.ui.charts

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.example.domain.model.Candle
import com.example.domain.model.PriceFormatter
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.GridLineColor
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

@Stable
class ChartViewportState(
    initialVisibleCount: Float = 56f,
    val minVisibleCount: Float = 8f,
    val maxVisibleCount: Float = 220f
) {
    var visibleCount by mutableFloatStateOf(initialVisibleCount)
    /** Offset from the right edge (0f = pinned to newest live candle). */
    var rightOffsetCandles by mutableFloatStateOf(0f)

    fun applyTransform(panX: Float, zoom: Float, plotWidthPx: Float, totalCandles: Int) {
        if (plotWidthPx <= 1f || totalCandles <= 0) return
        val prevCount = visibleCount
        val nextCount = (prevCount / zoom.coerceIn(0.5f, 2.0f)).coerceIn(minVisibleCount, maxVisibleCount)
        visibleCount = nextCount

        val pxPerCandle = (plotWidthPx / nextCount).coerceAtLeast(2f)
        val deltaCandles = panX / pxPerCandle
        val maxOffset = (totalCandles - nextCount * 0.4f).coerceAtLeast(0f)
        rightOffsetCandles = (rightOffsetCandles + deltaCandles).coerceIn(0f, maxOffset)
    }

    fun visibleRange(totalCandles: Int): IntRange {
        if (totalCandles <= 0) return IntRange.EMPTY
        val end = (totalCandles - 1 - floor(rightOffsetCandles).toInt()).coerceIn(0, totalCandles - 1)
        val count = ceil(visibleCount).toInt().coerceAtLeast(1)
        val start = (end - count + 1).coerceAtLeast(0)
        return start..end
    }

    fun reset(defaultCount: Float = 56f) {
        visibleCount = defaultCount
        rightOffsetCandles = 0f
    }
}

@Composable
fun rememberChartViewportState(
    initialVisibleCount: Float = 56f,
    minVisibleCount: Float = 8f,
    maxVisibleCount: Float = 220f
): ChartViewportState {
    return remember(initialVisibleCount, minVisibleCount, maxVisibleCount) {
        ChartViewportState(initialVisibleCount, minVisibleCount, maxVisibleCount)
    }
}

fun Modifier.chartZoomPan(
    viewport: ChartViewportState,
    totalCandles: Int,
    plotWidthFraction: Float = 0.85f
): Modifier = this.pointerInput(viewport, totalCandles) {
    detectTransformGestures { _, pan, zoom, _ ->
        val plotW = size.width * plotWidthFraction
        viewport.applyTransform(pan.x, zoom, plotW, totalCandles)
    }
}

object ChartDrawHelper {
    private val timeFormatHm = SimpleDateFormat("HH:mm", Locale.US)
    private val timeFormatHms = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun createMonoPaint(
        color: Color,
        textSizePx: Float,
        align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false
    ): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            this.textSize = textSizePx
            this.textAlign = align
            this.typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    fun formatTime(timestampMs: Long, includeSeconds: Boolean = false): String {
        return if (includeSeconds) timeFormatHms.format(Date(timestampMs)) else timeFormatHm.format(Date(timestampMs))
    }

    fun priceToY(price: Double, minPrice: Double, maxPrice: Double, top: Float, height: Float): Float {
        val span = (maxPrice - minPrice).coerceAtLeast(1e-12)
        val normalized = ((price - minPrice) / span).toFloat()
        return top + height * (1f - normalized)
    }

    fun yToPrice(y: Float, minPrice: Double, maxPrice: Double, top: Float, height: Float): Double {
        val normalized = 1.0 - ((y - top) / height.coerceAtLeast(1f)).toDouble()
        return minPrice + normalized * (maxPrice - minPrice)
    }

    fun DrawScope.drawPriceGridAndAxis(
        plotLeft: Float,
        plotTop: Float,
        plotWidth: Float,
        plotHeight: Float,
        axisLeft: Float,
        minPrice: Double,
        maxPrice: Double,
        gridLines: Int = 5,
        labelPaint: Paint
    ) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
        for (i in 0..gridLines) {
            val frac = i.toFloat() / gridLines
            val y = plotTop + plotHeight * frac
            val price = maxPrice - (maxPrice - minPrice) * frac
            drawLine(
                color = GridLineColor,
                start = Offset(plotLeft, y),
                end = Offset(plotLeft + plotWidth, y),
                strokeWidth = 1f,
                pathEffect = dash
            )
            drawContext.canvas.nativeCanvas.drawText(
                PriceFormatter.formatPrice(price),
                axisLeft + 6f,
                y + labelPaint.textSize * 0.35f,
                labelPaint
            )
        }
        // Vertical separator for price axis
        drawLine(
            color = GridLineColor,
            start = Offset(axisLeft, plotTop),
            end = Offset(axisLeft, plotTop + plotHeight),
            strokeWidth = 1.5f
        )
    }

    fun DrawScope.drawCandlesticks(
        candles: List<Candle>,
        visibleRange: IntRange,
        plotLeft: Float,
        plotTop: Float,
        plotWidth: Float,
        plotHeight: Float,
        minPrice: Double,
        maxPrice: Double,
        dimCandles: Boolean = false
    ) {
        if (visibleRange.isEmpty() || candles.isEmpty()) return
        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val slotW = plotWidth / count
        val bodyW = (slotW * 0.66f).coerceIn(2f, 24f)
        val alpha = if (dimCandles) 0.55f else 0.96f

        for (idx in visibleRange) {
            val c = candles[idx]
            val localI = idx - visibleRange.first
            val centerX = plotLeft + (localI + 0.5f) * slotW
            val color = (if (c.isBullish) BidEmerald else AskCrimson).copy(alpha = alpha)

            val yHigh = priceToY(c.high, minPrice, maxPrice, plotTop, plotHeight)
            val yLow = priceToY(c.low, minPrice, maxPrice, plotTop, plotHeight)
            val yOpen = priceToY(c.open, minPrice, maxPrice, plotTop, plotHeight)
            val yClose = priceToY(c.close, minPrice, maxPrice, plotTop, plotHeight)

            // Wick
            drawLine(
                color = color,
                start = Offset(centerX, yHigh),
                end = Offset(centerX, yLow),
                strokeWidth = max(1.4f, slotW * 0.08f).coerceAtMost(2.5f)
            )

            // Body
            val topY = min(yOpen, yClose)
            val bodyH = max(1.6f, kotlin.math.abs(yClose - yOpen))
            drawRect(
                color = color,
                topLeft = Offset(centerX - bodyW * 0.5f, topY),
                size = Size(bodyW, bodyH)
            )
        }
    }

    fun DrawScope.drawLivePriceBadge(
        price: Double,
        isBullish: Boolean,
        minPrice: Double,
        maxPrice: Double,
        plotLeft: Float,
        plotTop: Float,
        plotWidth: Float,
        plotHeight: Float,
        axisLeft: Float,
        axisWidth: Float,
        badgeTextPaint: Paint
    ) {
        if (price <= 0.0) return
        val y = priceToY(price, minPrice, maxPrice, plotTop, plotHeight)
            .coerceIn(plotTop + 10f, plotTop + plotHeight - 10f)
        val lineColor = if (isBullish) BidEmerald else AskCrimson
        drawLine(
            color = lineColor.copy(alpha = 0.7f),
            start = Offset(plotLeft, y),
            end = Offset(axisLeft, y),
            strokeWidth = 1.4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
        )
        val badgeH = badgeTextPaint.textSize + 10f
        drawRect(
            color = lineColor,
            topLeft = Offset(axisLeft + 2f, y - badgeH * 0.5f),
            size = Size((axisWidth - 4f).coerceAtLeast(36f), badgeH)
        )
        badgeTextPaint.color = VoidBlack.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            PriceFormatter.formatPrice(price),
            axisLeft + 6f,
            y + badgeTextPaint.textSize * 0.35f,
            badgeTextPaint
        )
    }

    fun DrawScope.drawTimeAxis(
        candles: List<Candle>,
        visibleRange: IntRange,
        plotLeft: Float,
        plotWidth: Float,
        axisY: Float,
        labelPaint: Paint,
        includeSeconds: Boolean = false
    ) {
        if (visibleRange.isEmpty() || candles.isEmpty()) return
        val count = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(1)
        val slotW = plotWidth / count
        val labelCount = 5
        val step = max(1, count / labelCount)
        labelPaint.color = TextMuted.toArgb()
        var idx = visibleRange.first
        while (idx <= visibleRange.last) {
            val localI = idx - visibleRange.first
            val x = plotLeft + (localI + 0.5f) * slotW
            if (x > plotLeft + 24f && x < plotLeft + plotWidth - 24f) {
                drawContext.canvas.nativeCanvas.drawText(
                    formatTime(candles[idx].openTime, includeSeconds),
                    x,
                    axisY,
                    labelPaint
                )
            }
            idx += step
        }
    }

    fun DrawScope.drawHorizontalTag(
        label: String,
        price: Double,
        y: Float,
        plotLeft: Float,
        axisLeft: Float,
        color: Color,
        dashed: Boolean,
        paint: Paint
    ) {
        drawLine(
            color = color,
            start = Offset(plotLeft, y),
            end = Offset(axisLeft, y),
            strokeWidth = if (dashed) 1.5f else 2.2f,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 6f)) else null
        )
        val text = "$label ${PriceFormatter.formatPrice(price)}"
        val textW = paint.measureText(text) + 12f
        val tagH = paint.textSize + 8f
        drawRect(
            color = SlateElevated.copy(alpha = 0.92f),
            topLeft = Offset(plotLeft + 6f, y - tagH * 0.5f),
            size = Size(textW, tagH)
        )
        drawRect(
            color = color,
            topLeft = Offset(plotLeft + 6f, y - tagH * 0.5f),
            size = Size(3f, tagH)
        )
        paint.color = color.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            text,
            plotLeft + 13f,
            y + paint.textSize * 0.34f,
            paint
        )
        paint.color = TextPrimary.toArgb()
    }
}
