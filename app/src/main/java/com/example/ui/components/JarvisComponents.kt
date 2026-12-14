package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.Timeframe
import com.example.engine.ChartSeries
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun JarvisPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = PanelBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        color = SlateCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.75f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(SlateCard, CharcoalSurface.copy(alpha = 0.95f))
                    )
                )
                .padding(14.dp),
            content = content
        )
    }
}

@Composable
fun PanelHeader(
    title: String,
    accent: Color = JarvisCyan,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(accent, RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun GateBadgeRow(
    name: String,
    passed: Boolean,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = if (passed) "$name passed" else "$name failed",
            tint = if (passed) ProfitEmerald else LossCrimson,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (passed) TextSecondary else LossCrimson,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AnimatedEngineWaveform(
    isArmed: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = if (isArmed) {
        val transition = rememberInfiniteTransition(label = "engine_waveform")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 6.28318f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        animatedPhase
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ObsidianBg.copy(alpha = 0.6f))
    ) {
        val barCount = 34
        val step = size.width / barCount
        val centerY = size.height / 2f
        val barColor = if (isArmed) ProfitBright else TextMuted
        for (i in 0 until barCount) {
            val amp = if (isArmed) {
                (0.25f + 0.75f * abs(sin(phase + i * 0.45f)))
            } else {
                0.15f
            }
            val barH = max(3f, size.height * 0.78f * amp)
            drawLine(
                color = barColor.copy(alpha = if (isArmed) 0.85f else 0.4f),
                start = Offset(i * step + step / 2f, centerY - barH / 2f),
                end = Offset(i * step + step / 2f, centerY + barH / 2f),
                strokeWidth = (step * 0.48f).coerceAtLeast(2f),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun BasketProgressionChain(
    nodes: List<Int>,
    nextBasketSize: Int,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxNodes = when {
            maxWidth < 310.dp -> 5
            maxWidth < 380.dp -> 7
            else -> 9
        }
        val displayNodes = if (nodes.isEmpty()) listOf(7) else nodes.takeLast(maxNodes)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            displayNodes.forEachIndexed { idx, sizeVal ->
                val isLatest = idx == displayNodes.lastIndex
                val nodeColor = when {
                    isLatest -> JarvisCyan
                    sizeVal <= 4 -> GoldAmber
                    sizeVal >= 7 -> ProfitEmerald
                    else -> ElectricBlue
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isLatest) nodeColor.copy(alpha = 0.28f) else DeepBlueTint)
                        .border(
                            width = if (isLatest) 2.dp else 1.dp,
                            color = nodeColor,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sizeVal.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLatest) TextPrimary else nodeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (idx < displayNodes.lastIndex) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(PanelBorder)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            StatusPill(text = "NEXT: $nextBasketSize", color = JarvisCyan)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CandlestickChartCard(
    symbol: String,
    chartSeries: ChartSeries,
    latestBid: Double?,
    onSelectTimeframe: (Timeframe) -> Unit,
    modifier: Modifier = Modifier
) {
    JarvisPanelCard(modifier = modifier, borderColor = PanelBorder) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text(
                    text = "$symbol — ${chartSeries.timeframe.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot("EMA 9", JarvisCyan)
                    LegendDot("EMA 21", GoldAmber)
                    LegendDot("EMA 50", ElectricBlue)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Timeframe.entries.forEach { tf ->
                    val selected = chartSeries.timeframe == tf
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) JarvisCyan.copy(alpha = 0.2f) else ObsidianBg)
                            .border(
                                1.dp,
                                if (selected) JarvisCyan else PanelBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectTimeframe(tf) }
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
        }

        Spacer(Modifier.height(10.dp))

        if (chartSeries.candles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Waiting for candle feed...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        } else {
            val bounds = remember(chartSeries.candles) {
                val minLow = chartSeries.candles.minOf { it.low }
                val maxHigh = chartSeries.candles.maxOf { it.high }
                val range = (maxHigh - minLow).coerceAtLeast(0.5)
                val padLow = minLow - range * 0.08
                val padHigh = maxHigh + range * 0.08
                val totalSpan = (padHigh - padLow).coerceAtLeast(0.5)
                Triple(minLow, maxHigh, padLow to totalSpan)
            }
            val minLow = bounds.first
            val maxHigh = bounds.second
            val padLow = bounds.third.first
            val totalSpan = bounds.third.second
            val gridEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
            val priceEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBg)
                    .border(1.dp, PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val candles = chartSeries.candles
                    val stepX = w / max(1, candles.size)
                    val bodyW = (stepX * 0.62f).coerceIn(3f, 16f)

                    fun yFor(price: Double): Float {
                        val norm = ((price - padLow) / totalSpan).toFloat().coerceIn(0f, 1f)
                        return h - (norm * h)
                    }

                    // Horizontal dashed grid
                    for (g in 1..3) {
                        val gy = h * (g / 4f)
                        drawLine(
                            color = PanelBorder.copy(alpha = 0.45f),
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1f,
                            pathEffect = gridEffect
                        )
                    }

                    // Candlesticks
                    candles.forEachIndexed { idx, c ->
                        val cx = idx * stepX + stepX / 2f
                        val bullish = c.close >= c.open
                        val color = if (bullish) ProfitEmerald else LossCrimson
                        drawLine(
                            color = color,
                            start = Offset(cx, yFor(c.high)),
                            end = Offset(cx, yFor(c.low)),
                            strokeWidth = 1.6f
                        )
                        val topY = yFor(max(c.open, c.close))
                        val botY = yFor(min(c.open, c.close))
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - bodyW / 2f, topY),
                            size = Size(bodyW, max(2f, botY - topY))
                        )
                    }

                    // EMA overlays
                    fun drawEma(values: List<Double>, color: Color) {
                        if (values.size < 2) return
                        val path = Path()
                        values.forEachIndexed { idx, v ->
                            val x = idx * stepX + stepX / 2f
                            val y = yFor(v)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = color, style = Stroke(width = 2.2f))
                    }

                    drawEma(chartSeries.ema50, ElectricBlue)
                    drawEma(chartSeries.ema21, GoldAmber)
                    drawEma(chartSeries.ema9, JarvisCyan)

                    // Current price horizontal line
                    latestBid?.let { bid ->
                        val py = yFor(bid)
                        drawLine(
                            color = JarvisCyan.copy(alpha = 0.8f),
                            start = Offset(0f, py),
                            end = Offset(w, py),
                            strokeWidth = 1.4f,
                            pathEffect = priceEffect
                        )
                    }
                }

                // Price labels overlay (high, current, low)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "%.2f".format(maxHigh),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    latestBid?.let {
                        Spacer(Modifier.height(4.dp))
                        StatusPill(text = "%.2f".format(it), color = JarvisCyan)
                    }
                }
                Text(
                    text = "%.2f".format(minLow),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
fun EquityCurveCanvas(
    points: List<Double>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg)
            .border(1.dp, PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        if (points.size < 2) {
            Text(
                text = "Complete at least 1 basket to plot cumulative equity curve",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            val (minV, maxV, span) = remember(points) {
                val mn = points.min()
                val mx = points.max()
                Triple(mn, mx, (mx - mn).coerceAtLeast(10.0))
            }
            val zeroEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stepX = w / (points.size - 1)
                fun yFor(v: Double): Float {
                    val norm = ((v - minV) / span).toFloat().coerceIn(0f, 1f)
                    return h - (norm * h * 0.88f + h * 0.06f)
                }

                // Zero line
                if (minV <= 0.0 && maxV >= 0.0) {
                    val zy = yFor(0.0)
                    drawLine(
                        color = TextMuted.copy(alpha = 0.45f),
                        start = Offset(0f, zy),
                        end = Offset(w, zy),
                        strokeWidth = 1f,
                        pathEffect = zeroEffect
                    )
                }

                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val y = yFor(v)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == points.lastIndex) {
                        fillPath.lineTo(x, h)
                        fillPath.close()
                    }
                }
                val isPositive = points.last() >= 0.0
                val strokeColor = if (isPositive) ProfitEmerald else LossCrimson
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = strokeColor,
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
