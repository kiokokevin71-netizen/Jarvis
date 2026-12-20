package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DailyActivityTube(
    val dayLabel: String,
    val scoreValue: Double,
    val displayLabel: String,
    val isHighlighted: Boolean,
    val isNegative: Boolean = false
)

/**
 * Renders the signature 7 cylindrical translucent glass tube bars seen in the reference dashboard,
 * driven strictly by real connected closed-basket & intraday P/L data.
 */
@Composable
fun CylindricalActivityBarsRow(
    tubes: List<DailyActivityTube>,
    modifier: Modifier = Modifier
) {
    val maxVal = tubes.maxOfOrNull { abs(it.scoreValue) }?.coerceAtLeast(1.0) ?: 1.0
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        tubes.forEach { tube ->
            val fillFraction = if (tube.scoreValue == 0.0) {
                0.03f
            } else {
                (abs(tube.scoreValue) / maxVal).toFloat().coerceIn(0.16f, 0.96f)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = tube.displayLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = when {
                        tube.isHighlighted -> JarvisCyan
                        tube.isNegative -> LossCrimson
                        else -> TextMuted
                    },
                    fontWeight = if (tube.isHighlighted) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(34.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val tubeW = min(w, 40.dp.toPx())
                        val left = (w - tubeW) / 2f
                        val capH = (tubeW * 0.24f).coerceIn(5f, 12f)

                        // Outer dark translucent glass cylinder
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color(0xFF142033).copy(alpha = 0.55f),
                                    Color(0xFF060B14).copy(alpha = 0.92f)
                                )
                            ),
                            topLeft = Offset(left, 0f),
                            size = Size(tubeW, h),
                            cornerRadius = CornerRadius(tubeW * 0.42f, tubeW * 0.42f)
                        )
                        drawRoundRect(
                            color = if (tube.isHighlighted) {
                                JarvisCyan.copy(alpha = 0.55f)
                            } else {
                                PanelBorder.copy(alpha = 0.6f)
                            },
                            topLeft = Offset(left, 0f),
                            size = Size(tubeW, h),
                            cornerRadius = CornerRadius(tubeW * 0.42f, tubeW * 0.42f),
                            style = Stroke(width = 1.1f)
                        )

                        // Top glass ellipse rim
                        drawOval(
                            color = PanelBorder.copy(alpha = 0.5f),
                            topLeft = Offset(left + 1.5f, 1.5f),
                            size = Size(tubeW - 3f, capH),
                            style = Stroke(width = 1f)
                        )

                        // Inner plasma / slate fill column
                        val fillH = (h * fillFraction).coerceAtLeast(capH * 1.4f)
                        val fillTop = (h - fillH).coerceAtLeast(2f)
                        val glowColor = when {
                            tube.isNegative -> LossCrimson
                            tube.isHighlighted -> JarvisCyan
                            else -> Color(0xFF1A2536)
                        }
                        if (tube.isHighlighted || tube.isNegative) {
                            // Ambient bioluminescent halo behind glowing tube
                            drawOval(
                                brush = Brush.radialGradient(
                                    listOf(glowColor.copy(alpha = 0.42f), Color.Transparent),
                                    center = Offset(w / 2f, fillTop + fillH * 0.5f),
                                    radius = tubeW * 1.15f
                                ),
                                topLeft = Offset(left - tubeW * 0.4f, fillTop - 8f),
                                size = Size(tubeW * 1.8f, fillH + 16f)
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color(0xFFE0FFFF),
                                        glowColor,
                                        SapphireGlow.copy(alpha = 0.85f)
                                    )
                                ),
                                topLeft = Offset(left + 2f, fillTop),
                                size = Size((tubeW - 4f).coerceAtLeast(4f), fillH - 2f),
                                cornerRadius = CornerRadius(tubeW * 0.36f, tubeW * 0.36f)
                            )
                        } else {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF212E42),
                                        Color(0xFF0A101A)
                                    )
                                ),
                                topLeft = Offset(left + 2f, fillTop),
                                size = Size((tubeW - 4f).coerceAtLeast(4f), fillH - 2f),
                                cornerRadius = CornerRadius(tubeW * 0.36f, tubeW * 0.36f)
                            )
                        }
                        // Inner liquid/fill top meniscus ellipse
                        drawOval(
                            color = when {
                                tube.isNegative -> LossCrimson.copy(alpha = 0.9f)
                                tube.isHighlighted -> Color.White.copy(alpha = 0.78f)
                                else -> TextMuted.copy(alpha = 0.35f)
                            },
                            topLeft = Offset(left + 2.5f, fillTop),
                            size = Size((tubeW - 5f).coerceAtLeast(4f), capH),
                            style = Stroke(width = 1.2f)
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = tube.dayLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = if (tube.isHighlighted) TextPrimary else TextMuted,
                    fontWeight = if (tube.isHighlighted) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

/**
 * Custom frosted cyan hourglass inside radial chamber matching the "Global Risk Exposure" card.
 */
@Composable
fun HourglassExposureVisual(
    fillRatio: Float,
    isFaulted: Boolean,
    isArmed: Boolean,
    size: Dp = 84.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "hourglass_pulse")
    val shimmer by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hg_shimmer"
    )
    val accent = when {
        isFaulted -> LossCrimson
        isArmed -> JarvisCyan
        else -> ElectricBlue
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = min(w, h) * 0.48f

        // Frosted orbital background chamber
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    accent.copy(alpha = 0.16f * shimmer),
                    Color(0xFF0A1424).copy(alpha = 0.85f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = r
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = accent.copy(alpha = 0.35f),
            radius = r * 0.92f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f)
        )

        // Hourglass glass contour
        val topY = cy - r * 0.52f
        val botY = cy + r * 0.52f
        val neckW = r * 0.1f
        val bulbW = r * 0.36f
        val glassPath = Path().apply {
            moveTo(cx - bulbW, topY)
            lineTo(cx + bulbW, topY)
            cubicTo(cx + bulbW, cy - r * 0.12f, cx + neckW, cy - r * 0.08f, cx + neckW, cy)
            cubicTo(cx + neckW, cy + r * 0.08f, cx + bulbW, cy + r * 0.12f, cx + bulbW, botY)
            lineTo(cx - bulbW, botY)
            cubicTo(cx - bulbW, cy + r * 0.12f, cx - neckW, cy + r * 0.08f, cx - neckW, cy)
            cubicTo(cx - neckW, cy - r * 0.08f, cx - bulbW, cy - r * 0.12f, cx - bulbW, topY)
            close()
        }
        drawPath(
            path = glassPath,
            brush = Brush.verticalGradient(
                listOf(
                    accent.copy(alpha = 0.12f),
                    accent.copy(alpha = 0.32f * shimmer),
                    accent.copy(alpha = 0.72f)
                )
            )
        )
        drawPath(
            path = glassPath,
            color = accent.copy(alpha = 0.8f),
            style = Stroke(width = 1.8f, cap = StrokeCap.Round)
        )

        // Glowing sand pile in lower bulb proportional to exposure/margin usage
        val sandH = (r * 0.34f) * fillRatio.coerceIn(0.25f, 0.9f)
        val sandPath = Path().apply {
            moveTo(cx - bulbW * 0.82f, botY - 2f)
            lineTo(cx + bulbW * 0.82f, botY - 2f)
            lineTo(cx, botY - sandH)
            close()
        }
        drawPath(
            path = sandPath,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.9f), accent)
            )
        )
    }
}

/**
 * Custom Canvas 4-point luminous sparkle cluster matching the bottom-right strategy card.
 */
@Composable
fun LuminousSparklesVisual(
    accent: Color = JarvisCyan,
    size: Dp = 66.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        fun drawFourPointStar(center: Offset, starR: Float, alpha: Float) {
            // Soft radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.45f * alpha), Color.Transparent),
                    center = center,
                    radius = starR * 1.4f
                ),
                radius = starR * 1.4f,
                center = center
            )
            val inner = starR * 0.28f
            val path = Path().apply {
                moveTo(center.x, center.y - starR)
                quadraticTo(center.x + inner * 0.4f, center.y - inner * 0.4f, center.x + starR, center.y)
                quadraticTo(center.x + inner * 0.4f, center.y + inner * 0.4f, center.x, center.y + starR)
                quadraticTo(center.x - inner * 0.4f, center.y + inner * 0.4f, center.x - starR, center.y)
                quadraticTo(center.x - inner * 0.4f, center.y - inner * 0.4f, center.x, center.y - starR)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.radialGradient(
                    listOf(Color.White, accent.copy(alpha = alpha)),
                    center = center,
                    radius = starR
                )
            )
        }

        drawFourPointStar(Offset(w * 0.52f, h * 0.42f), min(w, h) * 0.36f, 1.0f)
        drawFourPointStar(Offset(w * 0.20f, h * 0.72f), min(w, h) * 0.16f, 0.85f)
        drawFourPointStar(Offset(w * 0.78f, h * 0.76f), min(w, h) * 0.13f, 0.75f)
    }
}

/**
 * Recessed dark stat well inside the 4 Multi-Agent Decision Layer cards, matching reference UI.
 */
@Composable
fun RecessedStatWell(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF060A12))
            .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Glowing bar-column mini visualization for the Active Exposure top-right card.
 */
@Composable
fun MiniColumnBarsCanvas(
    values: List<Double>,
    accent: Color = ElectricBlue,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bars = values.takeLast(6)
        if (bars.isEmpty() || bars.all { abs(it) < 1e-9 }) {
            val baseY = size.height - 3f
            drawLine(
                color = accent.copy(alpha = 0.45f),
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val mx = bars.maxOfOrNull { abs(it) }?.coerceAtLeast(1.0) ?: 1.0
        val step = size.width / max(1, bars.size)
        val barW = (step * 0.56f).coerceIn(4f, 14f)
        bars.forEachIndexed { idx, v ->
            val ratio = (abs(v) / mx).toFloat().coerceIn(0.12f, 1f)
            val bh = size.height * ratio
            val x = idx * step + (step - barW) / 2f
            val y = size.height - bh
            val isPeak = idx == bars.lastIndex
            drawRoundRect(
                brush = Brush.verticalGradient(
                    if (isPeak) listOf(JarvisCyan, accent) else listOf(accent.copy(alpha = 0.65f), SapphireGlow.copy(alpha = 0.25f))
                ),
                topLeft = Offset(x, y),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}
