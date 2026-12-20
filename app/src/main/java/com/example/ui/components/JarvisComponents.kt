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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.Timeframe
import com.example.engine.ChartSeries
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBottomSurface
import com.example.ui.theme.GlassTopSurface
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SapphireGlow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun CyberObsidianBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Upper-center sapphire/cyan planetary glow inspired by cyber-glass reference
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CyanBorderGlow.copy(alpha = 0.13f),
                        SapphireGlow.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.52f, h * 0.16f),
                    radius = max(w, h) * 0.65f
                ),
                radius = max(w, h) * 0.65f,
                center = Offset(w * 0.52f, h * 0.16f)
            )
            // Subtle bottom-left edge luminescence
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        JarvisCyan.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.12f, h * 0.88f),
                    radius = max(w, h) * 0.45f
                ),
                radius = max(w, h) * 0.45f,
                center = Offset(w * 0.12f, h * 0.88f)
            )
        }
        content()
    }
}

@Composable
fun JarvisPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = PanelBorder,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier,
        color = Color.Transparent,
        shape = shape,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    borderColor.copy(alpha = 0.88f),
                    borderColor.copy(alpha = 0.35f),
                    CyanBorderGlow.copy(alpha = 0.45f)
                )
            )
        ),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            GlassTopSurface.copy(alpha = 0.88f),
                            GlassBottomSurface.copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassKpiMetricCard(
    title: String,
    value: String,
    subText: String,
    icon: ImageVector,
    accent: Color,
    subTextColor: Color = TextSecondary,
    modifier: Modifier = Modifier
) {
    JarvisPanelCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.48f),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.08f))
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = subTextColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun Mt5OrbitalStatusVisual(
    label: String,
    allOnline: Boolean,
    hasFault: Boolean,
    isConnectingOrPartial: Boolean,
    size: Dp = 94.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mt5_orbital")
    val sweepStart by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbital_sweep"
    )
    val ringAccent = when {
        hasFault -> LossCrimson
        allOnline -> JarvisCyan
        isConnectingOrPartial -> GoldAmber
        else -> TextMuted
    }
    val badgeColor = when {
        hasFault -> LossCrimson
        allOnline -> ProfitBright
        isConnectingOrPartial -> GoldAmber
        else -> TextMuted
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = min(this.size.width, this.size.height) / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(ringAccent.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )

            // Outer hairline ring
            drawCircle(
                color = ringAccent.copy(alpha = 0.25f),
                radius = r * 0.86f,
                center = center,
                style = Stroke(width = 1.4f)
            )

            // Rotating telemetry arc
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, ringAccent, ElectricBlue, Color.Transparent),
                    center = center
                ),
                startAngle = sweepStart,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - r * 0.72f, center.y - r * 0.72f),
                size = Size(r * 1.44f, r * 1.44f),
                style = Stroke(width = 4.2f, cap = StrokeCap.Round)
            )

            // Inner glowing disc
            drawCircle(
                color = ObsidianBg.copy(alpha = 0.92f),
                radius = r * 0.58f,
                center = center
            )
            drawCircle(
                color = ringAccent.copy(alpha = 0.6f),
                radius = r * 0.58f,
                center = center,
                style = Stroke(width = 1.6f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
        }
    }
}

@Composable
fun MiniSparklineCanvas(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (values.size < 2) {
            val midY = h * 0.65f
            drawLine(
                color = lineColor.copy(alpha = 0.45f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val mn = values.min()
        val mx = values.max()
        val span = (mx - mn).takeIf { it > 1e-6 } ?: 1.0
        val stepX = w / (values.size - 1)
        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val norm = ((v - mn) / span).toFloat().coerceIn(0f, 1f)
            val x = idx * stepX
            val y = h - (norm * h * 0.78f + h * 0.11f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == values.lastIndex) {
                fillPath.lineTo(x, h)
                fillPath.close()
            }
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.32f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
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
            .background(ObsidianBg.copy(alpha = 0.65f))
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

@Composable
fun CandlestickChartCard(
    symbol: String,
    chartSeries: ChartSeries,
    latestBid: Double?,
    onSelectTimeframe: (Timeframe) -> Unit,
    modifier: Modifier = Modifier,
    feedBadgeText: String = if (latestBid != null) "Real-Time" else "Feed Idle",
    feedBadgeColor: Color = if (latestBid != null) ProfitEmerald else TextMuted
) {
    InteractiveXauUsdChartCard(
        symbol = symbol,
        chartSeries = chartSeries,
        latestBid = latestBid,
        onSelectTimeframe = onSelectTimeframe,
        modifier = modifier,
        feedBadgeText = feedBadgeText,
        feedBadgeColor = feedBadgeColor
    )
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
            .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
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
                        listOf(strokeColor.copy(alpha = 0.30f), Color.Transparent)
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
