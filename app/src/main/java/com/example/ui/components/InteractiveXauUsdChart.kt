package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.Candle
import com.example.core.model.Timeframe
import com.example.engine.ChartSeries
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SapphireGlow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class XauChartMode(val label: String) {
    CANDLES("Candles"),
    LINE("Line")
}

/**
 * Interactive real-time XAUUSD Candlestick & Line Chart rendered with Jetpack Compose Canvas.
 * Supports:
 * - Candles / Line mode switching
 * - Touch crosshair inspection (tap or horizontal drag) showing live OHLC, Volume, Δ, and time
 * - Zoom in / Zoom out / Pan left & right / Reset view
 * - Toggleable EMA 9 / EMA 21 / EMA 50 overlay curves
 * - Subtle volume histogram in Candlestick mode and glowing gradient fill in Line mode
 * - Right-edge price axis with live Bid horizontal dashed marker
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveXauUsdChartCard(
    symbol: String,
    chartSeries: ChartSeries,
    latestBid: Double?,
    onSelectTimeframe: (Timeframe) -> Unit,
    modifier: Modifier = Modifier,
    feedBadgeText: String = if (latestBid != null) "Real-Time" else "Feed Idle",
    feedBadgeColor: Color = if (latestBid != null) ProfitEmerald else TextMuted
) {
    var chartMode by remember { mutableStateOf(XauChartMode.CANDLES) }
    var showEma9 by remember { mutableStateOf(true) }
    var showEma21 by remember { mutableStateOf(true) }
    var showEma50 by remember { mutableStateOf(true) }
    var visibleBarCount by remember { mutableIntStateOf(40) }
    var panOffsetBars by remember { mutableIntStateOf(0) }
    var selectedLocalIndex by remember { mutableStateOf<Int?>(null) }

    val allCandles = chartSeries.candles
    val totalCount = allCandles.size
    val effectiveWindow = visibleBarCount.coerceIn(min(12, max(1, totalCount)), max(12, totalCount))
    val maxPan = (totalCount - effectiveWindow).coerceAtLeast(0)
    val clampedPan = panOffsetBars.coerceIn(0, maxPan)
    val startIdx = (totalCount - effectiveWindow - clampedPan).coerceAtLeast(0)
    val endIdx = (startIdx + effectiveWindow).coerceAtMost(totalCount)

    val visibleCandles = remember(allCandles, startIdx, endIdx) {
        if (allCandles.isEmpty()) emptyList() else allCandles.subList(startIdx, endIdx)
    }
    val visibleEma9 = remember(chartSeries.ema9, startIdx, endIdx) {
        sliceDoubles(chartSeries.ema9, startIdx, endIdx)
    }
    val visibleEma21 = remember(chartSeries.ema21, startIdx, endIdx) {
        sliceDoubles(chartSeries.ema21, startIdx, endIdx)
    }
    val visibleEma50 = remember(chartSeries.ema50, startIdx, endIdx) {
        sliceDoubles(chartSeries.ema50, startIdx, endIdx)
    }

    val inspectedCandle: Candle? = selectedLocalIndex?.let { idx ->
        visibleCandles.getOrNull(idx.coerceIn(0, max(0, visibleCandles.lastIndex)))
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    JarvisPanelCard(
        modifier = modifier.testTag("interactive_xauusd_chart_card"),
        borderColor = CyanBorderGlow.copy(alpha = 0.58f)
    ) {
        // Header: title + feed pill + Candles/Line toggle + Timeframe selector
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Live Chart – $symbol",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(text = "• $feedBadgeText", color = feedBadgeColor)
            }

            // Candles / Line segmented control
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartModeToggleChip(
                    label = "Candles",
                    selected = chartMode == XauChartMode.CANDLES,
                    icon = Icons.Filled.CandlestickChart,
                    tag = "chart_mode_candles_button",
                    onClick = { chartMode = XauChartMode.CANDLES }
                )
                ChartModeToggleChip(
                    label = "Line",
                    selected = chartMode == XauChartMode.LINE,
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    tag = "chart_mode_line_button",
                    onClick = { chartMode = XauChartMode.LINE }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Timeframes row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val selected = chartSeries.timeframe == tf
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(
                                    listOf(
                                        JarvisCyan.copy(alpha = 0.34f),
                                        SapphireGlow.copy(alpha = 0.25f)
                                    )
                                )
                            } else {
                                Brush.horizontalGradient(listOf(ObsidianBg, ObsidianBg))
                            }
                        )
                        .border(1.dp, if (selected) JarvisCyan else PanelBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            selectedLocalIndex = null
                            panOffsetBars = 0
                            onSelectTimeframe(tf)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("tf_${tf.label.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) JarvisCyan else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // EMA overlay toggles + Zoom / Pan toolbar
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmaTogglePill("EMA 9", ProfitEmerald, showEma9, "chart_toggle_ema9") { showEma9 = !showEma9 }
                EmaTogglePill("EMA 21", GoldAmber, showEma21, "chart_toggle_ema21") { showEma21 = !showEma21 }
                EmaTogglePill("EMA 50", ElectricBlue, showEma50, "chart_toggle_ema50") { showEma50 = !showEma50 }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        panOffsetBars = (clampedPan + 6).coerceAtMost(maxPan)
                        selectedLocalIndex = null
                    },
                    enabled = clampedPan < maxPan,
                    modifier = Modifier.testTag("chart_pan_left_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Pan earlier",
                        tint = if (clampedPan < maxPan) JarvisCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        visibleBarCount = (effectiveWindow - 10).coerceAtLeast(12)
                        selectedLocalIndex = null
                    },
                    enabled = totalCount > 12 && effectiveWindow > 12,
                    modifier = Modifier.testTag("chart_zoom_in_button")
                ) {
                    Icon(
                        Icons.Filled.ZoomIn,
                        contentDescription = "Zoom in chart",
                        tint = if (totalCount > 12 && effectiveWindow > 12) JarvisCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        visibleBarCount = (effectiveWindow + 12).coerceAtMost(max(12, totalCount))
                        selectedLocalIndex = null
                    },
                    enabled = effectiveWindow < totalCount,
                    modifier = Modifier.testTag("chart_zoom_out_button")
                ) {
                    Icon(
                        Icons.Filled.ZoomOut,
                        contentDescription = "Zoom out chart",
                        tint = if (effectiveWindow < totalCount) JarvisCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        panOffsetBars = (clampedPan - 6).coerceAtLeast(0)
                        selectedLocalIndex = null
                    },
                    enabled = clampedPan > 0,
                    modifier = Modifier.testTag("chart_pan_right_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Pan newer",
                        tint = if (clampedPan > 0) JarvisCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        visibleBarCount = 40
                        panOffsetBars = 0
                        selectedLocalIndex = null
                    },
                    modifier = Modifier.testTag("chart_reset_view_button")
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Reset chart zoom",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Crosshair OHLC Inspector strip
        if (inspectedCandle != null) {
            val delta = inspectedCandle.close - inspectedCandle.open
            val deltaColor = if (delta >= 0.0) ProfitBright else LossCrimson
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBg.copy(alpha = 0.92f))
                    .border(1.dp, JarvisCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                    .testTag("chart_ohlc_inspector"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${timeFmt.format(Date(inspectedCandle.openTimeSec * 1000L))}  •  O %.2f  H %.2f  L %.2f  C %.2f"
                            .format(inspectedCandle.open, inspectedCandle.high, inspectedCandle.low, inspectedCandle.close),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Δ %+.2f  •  Vol %d  •  Drag chart to scrub"
                            .format(delta, inspectedCandle.volume),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = deltaColor,
                        maxLines = 1
                    )
                }
                IconButton(onClick = { selectedLocalIndex = null }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear crosshair",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (visibleCandles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBg)
                    .border(1.dp, PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = Icons.Filled.CandlestickChart,
                        contentDescription = "Awaiting chart candles",
                        tint = TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Waiting for live $symbol candle feed...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Text(
                        text = "Connect MT5 Bridge or tap Try Sim on the price strip",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted.copy(alpha = 0.8f)
                    )
                }
            }
        } else {
            val bounds = remember(visibleCandles, latestBid, clampedPan) {
                var minLow = visibleCandles.minOf { it.low }
                var maxHigh = visibleCandles.maxOf { it.high }
                if (clampedPan == 0 && latestBid != null) {
                    minLow = min(minLow, latestBid)
                    maxHigh = max(maxHigh, latestBid)
                }
                val range = (maxHigh - minLow).coerceAtLeast(0.5)
                val padLow = minLow - range * 0.12
                val padHigh = maxHigh + range * 0.08
                val totalSpan = (padHigh - padLow).coerceAtLeast(0.5)
                val maxVol = max(1L, visibleCandles.maxOf { it.volume })
                listOf(minLow, maxHigh, padLow, totalSpan, maxVol.toDouble())
            }
            val minLow = bounds[0]
            val maxHigh = bounds[1]
            val midPrice = (minLow + maxHigh) / 2.0
            val padLow = bounds[2]
            val totalSpan = bounds[3]
            val maxVol = bounds[4].coerceAtLeast(1.0)
            val gridEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
            val priceEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f) }
            val crosshairEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(238.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBg)
                    .border(1.dp, PanelBorder.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .pointerInput(visibleCandles.size) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * visibleCandles.size)
                                .toInt()
                                .coerceIn(0, visibleCandles.lastIndex)
                            selectedLocalIndex = if (selectedLocalIndex == idx) null else idx
                        }
                    }
                    .pointerInput(visibleCandles.size) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * visibleCandles.size)
                                .toInt()
                                .coerceIn(0, visibleCandles.lastIndex)
                            selectedLocalIndex = idx
                        }
                    }
                    .testTag("interactive_chart_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val plotW = (w - 64.dp.toPx()).coerceAtLeast(40f)
                    val plotH = (h - 18.dp.toPx()).coerceAtLeast(40f)
                    val stepX = plotW / max(1, visibleCandles.size)
                    val bodyW = (stepX * 0.62f).coerceIn(3f, 18f)

                    fun yFor(price: Double): Float {
                        val norm = ((price - padLow) / totalSpan).toFloat().coerceIn(0f, 1f)
                        return plotH - (norm * plotH)
                    }

                    // Dashed horizontal & subtle vertical grid lines
                    for (g in 1..3) {
                        val gy = plotH * (g / 4f)
                        drawLine(
                            color = PanelBorder.copy(alpha = 0.35f),
                            start = Offset(0f, gy),
                            end = Offset(plotW, gy),
                            strokeWidth = 1f,
                            pathEffect = gridEffect
                        )
                    }
                    for (v in 1..4) {
                        val vx = plotW * (v / 5f)
                        drawLine(
                            color = PanelBorder.copy(alpha = 0.22f),
                            start = Offset(vx, 0f),
                            end = Offset(vx, plotH),
                            strokeWidth = 1f
                        )
                    }

                    if (chartMode == XauChartMode.CANDLES) {
                        // Subtle bottom volume histogram (max 18% plot height)
                        visibleCandles.forEachIndexed { idx, c ->
                            val cx = idx * stepX + stepX / 2f
                            val volH = ((c.volume / maxVol).toFloat() * (plotH * 0.18f)).coerceAtLeast(2f)
                            val bullish = c.close >= c.open
                            drawRect(
                                color = (if (bullish) ProfitEmerald else ElectricBlue).copy(alpha = 0.22f),
                                topLeft = Offset(cx - bodyW / 2f, plotH - volH),
                                size = Size(bodyW, volH)
                            )
                        }

                        // OHLC Candlesticks
                        visibleCandles.forEachIndexed { idx, c ->
                            val cx = idx * stepX + stepX / 2f
                            val bullish = c.close >= c.open
                            val candleColor = if (bullish) JarvisCyan else Color(0xFF3B82F6)
                            val isSelected = selectedLocalIndex == idx
                            drawLine(
                                color = if (isSelected) TextPrimary else candleColor.copy(alpha = 0.88f),
                                start = Offset(cx, yFor(c.high)),
                                end = Offset(cx, yFor(c.low)),
                                strokeWidth = if (isSelected) 2.2f else 1.5f
                            )
                            val topY = yFor(max(c.open, c.close))
                            val botY = yFor(min(c.open, c.close))
                            drawRect(
                                color = if (isSelected) candleColor.copy(alpha = 1f) else candleColor,
                                topLeft = Offset(cx - bodyW / 2f, topY),
                                size = Size(bodyW, max(2f, botY - topY))
                            )
                        }
                    } else {
                        // Glowing Close-Price Line & Gradient Area Fill
                        val linePath = Path()
                        val areaPath = Path()
                        val upTrend = visibleCandles.last().close >= visibleCandles.first().open
                        val lineAccent = if (upTrend) JarvisCyan else LossCrimson
                        visibleCandles.forEachIndexed { idx, c ->
                            val cx = idx * stepX + stepX / 2f
                            val cy = yFor(c.close)
                            if (idx == 0) {
                                linePath.moveTo(cx, cy)
                                areaPath.moveTo(cx, plotH)
                                areaPath.lineTo(cx, cy)
                            } else {
                                linePath.lineTo(cx, cy)
                                areaPath.lineTo(cx, cy)
                            }
                        }
                        val lastX = (visibleCandles.lastIndex * stepX) + stepX / 2f
                        areaPath.lineTo(lastX, plotH)
                        areaPath.close()

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineAccent.copy(alpha = 0.34f), Color.Transparent),
                                startY = 0f,
                                endY = plotH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineAccent,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // Highlight latest close node
                        val lastY = yFor(visibleCandles.last().close)
                        drawCircle(color = lineAccent.copy(alpha = 0.28f), radius = 10f, center = Offset(lastX, lastY))
                        drawCircle(color = lineAccent, radius = 4.5f, center = Offset(lastX, lastY))
                    }

                    // Toggleable EMA Overlays
                    fun drawEma(values: List<Double>, color: Color) {
                        if (values.size < 2) return
                        val path = Path()
                        values.forEachIndexed { idx, v ->
                            val x = idx * stepX + stepX / 2f
                            val y = yFor(v)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = color, style = Stroke(width = 2.0f, cap = StrokeCap.Round))
                    }
                    if (showEma50) drawEma(visibleEma50, ElectricBlue.copy(alpha = 0.78f))
                    if (showEma21) drawEma(visibleEma21, GoldAmber)
                    if (showEma9) drawEma(visibleEma9, ProfitEmerald)

                    // Live Bid horizontal line
                    latestBid?.let { bid ->
                        if (clampedPan == 0) {
                            val py = yFor(bid)
                            drawLine(
                                color = JarvisCyan.copy(alpha = 0.9f),
                                start = Offset(0f, py),
                                end = Offset(plotW, py),
                                strokeWidth = 1.6f,
                                pathEffect = priceEffect
                            )
                        }
                    }

                    // Interactive Crosshair overlay when scrubbing/inspecting a bar
                    selectedLocalIndex?.let { idx ->
                        val c = visibleCandles.getOrNull(idx) ?: return@let
                        val cx = idx * stepX + stepX / 2f
                        val cy = yFor(c.close)
                        drawLine(
                            color = TextPrimary.copy(alpha = 0.65f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, plotH),
                            strokeWidth = 1.4f,
                            pathEffect = crosshairEffect
                        )
                        drawLine(
                            color = TextPrimary.copy(alpha = 0.65f),
                            start = Offset(0f, cy),
                            end = Offset(plotW, cy),
                            strokeWidth = 1.4f,
                            pathEffect = crosshairEffect
                        )
                        drawCircle(color = JarvisCyan, radius = 6f, center = Offset(cx, cy))
                        drawCircle(color = ObsidianBg, radius = 2.6f, center = Offset(cx, cy))
                    }
                }

                // Right-edge Price Axis (High / Mid / Live Bid / Low)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "%.2f".format(maxHigh),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = TextMuted
                    )
                }
                Text(
                    text = "%.2f".format(midPrice),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = TextMuted.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(bottom = 14.dp)
                )
                latestBid?.let { bid ->
                    StatusPill(
                        text = "%.2f".format(bid),
                        color = JarvisCyan,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 18.dp)
                    )
                }
                Text(
                    text = "%.2f".format(minLow),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = TextMuted,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 18.dp)
                )

                // Bottom Time Axis (first, mid, latest visible bar)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(end = 64.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = timeFmt.format(Date(visibleCandles.first().openTimeSec * 1000L)),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextMuted
                    )
                    Text(
                        text = "${visibleCandles.size} bars • Tap/drag to inspect",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextMuted.copy(alpha = 0.75f)
                    )
                    Text(
                        text = timeFmt.format(Date(visibleCandles.last().openTimeSec * 1000L)),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartModeToggleChip(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, if (selected) JarvisCyan else PanelBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) JarvisCyan.copy(alpha = 0.18f) else ObsidianBg
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) JarvisCyan else TextSecondary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) JarvisCyan else TextSecondary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun EmaTogglePill(
    label: String,
    color: Color,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) color.copy(alpha = 0.16f) else ObsidianBg)
            .border(1.dp, if (enabled) color.copy(alpha = 0.75f) else PanelBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (enabled) color else TextMuted.copy(alpha = 0.5f))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (enabled) TextPrimary else TextMuted,
            fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal
        )
    }
}

private fun sliceDoubles(source: List<Double>, startIdx: Int, endIdx: Int): List<Double> {
    if (source.isEmpty()) return emptyList()
    val safeStart = startIdx.coerceIn(0, source.size)
    val safeEnd = endIdx.coerceIn(safeStart, source.size)
    return source.subList(safeStart, safeEnd)
}
