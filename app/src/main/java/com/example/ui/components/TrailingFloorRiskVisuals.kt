package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.ActiveBasket
import com.example.core.model.RiskConfig
import com.example.engine.CurrencyConverter
import com.example.engine.TradingCoordinator.TrailingRatchetMode
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

enum class RiskPreset(val label: String) {
    CONSERVATIVE("Conservative"),
    BALANCED("Balanced"),
    AGGRESSIVE("Aggressive")
}

/**
 * Real-time interactive Canvas ladder visualizing:
 * - Hard Initial Stop (-maxBasketLoss)
 * - Breakeven (0.00)
 * - Protected Trailing Floor (locked shield zone when trailingActivated, dashed preview when waiting)
 * - Live Floating P/L animated marker needle
 * - High-Water Profit peak marker
 * - Trailing Activation Gate
 * - Adaptive Take Profit target
 */
@Composable
fun TrailingFloorInteractiveVisualizer(
    liveFloatingPnl: Double,
    basket: ActiveBasket?,
    riskConfig: RiskConfig,
    currency: String,
    modifier: Modifier = Modifier,
    previewConfig: RiskConfig? = null,
    onRatchetFloor: ((TrailingRatchetMode) -> Unit)? = null
) {
    val activeCfg = previewConfig ?: riskConfig
    val stopLossVal = basket?.initialStopLoss?.takeIf { previewConfig == null }
        ?: CurrencyConverter.convert(activeCfg.maxBasketLoss, activeCfg.riskReferenceCurrency, currency)
    val trailActVal = basket?.trailingActivationThreshold?.takeIf { previewConfig == null }
        ?: CurrencyConverter.convert(activeCfg.trailingActivationProfit, activeCfg.riskReferenceCurrency, currency)
    val trailDistVal = basket?.trailingDistance?.takeIf { previewConfig == null }
        ?: CurrencyConverter.convert(activeCfg.trailingDistance, activeCfg.riskReferenceCurrency, currency)
    val adaptiveTpVal = basket?.adaptiveTarget?.takeIf { previewConfig == null }
        ?: CurrencyConverter.convert(activeCfg.adaptiveTpThreshold, activeCfg.riskReferenceCurrency, currency)

    val trailingActive = basket?.trailingActivated == true
    val highWater = basket?.highWaterProfit ?: 0.0
    val protectedFloor = if (trailingActive) {
        max(basket.protectedFloor, highWater - trailDistVal)
    } else {
        (trailActVal - trailDistVal).coerceAtLeast(0.0)
    }

    val minBound = -max(abs(stopLossVal) * 1.18, 25.0)
    val maxBound = max(max(adaptiveTpVal, max(highWater, liveFloatingPnl)) * 1.12, trailActVal * 1.45)
    val span = (maxBound - minBound).coerceAtLeast(1.0)

    fun toFraction(value: Double): Float = ((value - minBound) / span).toFloat().coerceIn(0f, 1f)

    val animSpec = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val stopFrac by animateFloatAsState(toFraction(-abs(stopLossVal)), animSpec, label = "tf_stop")
    val zeroFrac by animateFloatAsState(toFraction(0.0), animSpec, label = "tf_zero")
    val floorFrac by animateFloatAsState(toFraction(protectedFloor), animSpec, label = "tf_floor")
    val actFrac by animateFloatAsState(toFraction(trailActVal), animSpec, label = "tf_act")
    val tpFrac by animateFloatAsState(toFraction(adaptiveTpVal), animSpec, label = "tf_tp")
    val hwmFrac by animateFloatAsState(toFraction(highWater), animSpec, label = "tf_hwm")
    val liveFrac by animateFloatAsState(toFraction(liveFloatingPnl), animSpec, label = "tf_live")

    val stopBuffer = liveFloatingPnl + abs(stopLossVal)
    val floorCushion = if (trailingActive) liveFloatingPnl - protectedFloor else 0.0
    val toTrailAct = (trailActVal - liveFloatingPnl).coerceAtLeast(0.0)
    val toAdaptiveTp = (adaptiveTpVal - liveFloatingPnl).coerceAtLeast(0.0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianBg.copy(alpha = 0.85f))
            .border(
                1.dp,
                if (trailingActive) ProfitEmerald.copy(alpha = 0.6f) else PanelBorder,
                RoundedCornerShape(12.dp)
            )
            .padding(10.dp)
            .testTag("trailing_floor_visualizer"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Trailing Floor Corridor",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (trailingActive) ProfitBright else JarvisCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (previewConfig != null) "Live preview • unsaved changes"
                    else if (trailingActive) "Locked floor tracks peak monotonically"
                    else "Awaiting +${"%.2f".format(trailActVal)} $currency to activate trail",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (previewConfig != null) GoldAmber else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(
                text = when {
                    trailingActive -> "LOCKED +${"%.2f".format(protectedFloor)}"
                    basket != null -> "ARMED"
                    else -> "STANDBY"
                },
                color = when {
                    trailingActive -> ProfitBright
                    basket != null -> GoldAmber
                    else -> TextMuted
                }
            )
        }

        // High-precision Canvas horizontal threshold corridor
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val barTop = size.height * 0.34f
            val barH = size.height * 0.32f
            val barBottom = barTop + barH
            val trackRadius = CornerRadius(10f, 10f)

            // Base recessed track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.06f),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barH),
                cornerRadius = trackRadius
            )

            // Danger / Stop loss zone (0 -> stopFrac)
            val stopX = stopFrac * size.width
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(LossCrimson.copy(alpha = 0.65f), LossCrimson.copy(alpha = 0.18f)),
                    startX = 0f,
                    endX = stopX.coerceAtLeast(1f)
                ),
                topLeft = Offset(0f, barTop),
                size = Size(stopX.coerceAtLeast(2f), barH),
                cornerRadius = trackRadius
            )

            // Protected locked floor zone (zero -> floor when trailing active)
            val zeroX = zeroFrac * size.width
            val floorX = floorFrac * size.width
            val actX = actFrac * size.width
            val tpX = tpFrac * size.width
            val hwmX = hwmFrac * size.width
            val liveX = liveFrac * size.width

            if (trailingActive) {
                val left = zeroX.coerceAtMost(floorX)
                val right = zeroX.coerceAtLeast(floorX)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(ProfitEmerald.copy(alpha = 0.18f), ProfitBright.copy(alpha = 0.55f)),
                        startX = left,
                        endX = right.coerceAtLeast(left + 1f)
                    ),
                    topLeft = Offset(left, barTop),
                    size = Size((right - left).coerceAtLeast(2f), barH)
                )
            } else {
                // Subtle preview band showing where floor will lock upon activation
                val left = floorX.coerceAtMost(actX)
                val right = floorX.coerceAtLeast(actX)
                drawRect(
                    color = GoldAmber.copy(alpha = 0.14f),
                    topLeft = Offset(left, barTop),
                    size = Size((right - left).coerceAtLeast(2f), barH)
                )
            }

            // Target extension gradient zone (actX -> tpX)
            if (tpX > actX) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(ElectricBlue.copy(alpha = 0.10f), JarvisCyan.copy(alpha = 0.30f)),
                        startX = actX,
                        endX = tpX
                    ),
                    topLeft = Offset(actX, barTop),
                    size = Size(tpX - actX, barH)
                )
            }

            // Outer border
            drawRoundRect(
                color = PanelBorder.copy(alpha = 0.8f),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barH),
                cornerRadius = trackRadius,
                style = Stroke(width = 1.2f)
            )

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)

            // Stop line (crimson)
            drawLine(
                color = LossCrimson,
                start = Offset(stopX, barTop - 8f),
                end = Offset(stopX, barBottom + 8f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // Zero / Breakeven dashed reference
            drawLine(
                color = TextMuted.copy(alpha = 0.7f),
                start = Offset(zeroX, barTop - 5f),
                end = Offset(zeroX, barBottom + 5f),
                strokeWidth = 1.6f,
                pathEffect = dash
            )

            // Trailing activation gate marker (amber)
            drawLine(
                color = GoldAmber,
                start = Offset(actX, barTop - 8f),
                end = Offset(actX, barBottom + 8f),
                strokeWidth = 2.6f,
                pathEffect = if (trailingActive) null else dash
            )

            // Protected floor shield line (emerald)
            if (trailingActive || protectedFloor > 0.0) {
                drawLine(
                    color = if (trailingActive) ProfitBright else GoldAmber.copy(alpha = 0.65f),
                    start = Offset(floorX, barTop - 10f),
                    end = Offset(floorX, barBottom + 10f),
                    strokeWidth = if (trailingActive) 3.6f else 2f,
                    pathEffect = if (trailingActive) null else dash,
                    cap = StrokeCap.Round
                )
            }

            // Adaptive TP target line (electric blue / cyan)
            drawLine(
                color = ElectricBlue,
                start = Offset(tpX, barTop - 9f),
                end = Offset(tpX, barBottom + 9f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // High-Water Mark diamond (cyan) above track
            if (highWater > 0.0) {
                val dy = barTop - 11f
                val d = 6.5f
                val diamond = Path().apply {
                    moveTo(hwmX, dy - d)
                    lineTo(hwmX + d, dy)
                    lineTo(hwmX, dy + d)
                    lineTo(hwmX - d, dy)
                    close()
                }
                drawPath(diamond, color = JarvisCyan)
            }

            // Live Floating P/L glowing marker needle
            val liveColor = when {
                liveFloatingPnl > 0.0 -> ProfitBright
                liveFloatingPnl < 0.0 -> LossCrimson
                else -> JarvisCyan
            }
            val centerY = (barTop + barBottom) / 2f
            drawLine(
                color = liveColor,
                start = Offset(liveX, 4f),
                end = Offset(liveX, size.height - 4f),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
            drawCircle(color = liveColor.copy(alpha = 0.28f), radius = 14f, center = Offset(liveX, centerY))
            drawCircle(color = liveColor, radius = 7.5f, center = Offset(liveX, centerY))
            drawCircle(color = ObsidianBg, radius = 3f, center = Offset(liveX, centerY))
        }

        // Legend & numeric axis row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SL -${"%.0f".format(abs(stopLossVal))}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = LossCrimson,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "0",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = TextMuted
            )
            Text(
                text = if (trailingActive) "FLR +${"%.0f".format(protectedFloor)}" else "TRL +${"%.0f".format(trailActVal)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = if (trailingActive) ProfitBright else GoldAmber,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "TP +${"%.0f".format(adaptiveTpVal)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = ElectricBlue,
                fontWeight = FontWeight.Bold
            )
        }

        // Distance telemetry wells
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 420.dp
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecessedStatWell(
                        label = "Stop Buffer",
                        value = "%.1f %s".format(stopBuffer, currency),
                        valueColor = if (stopBuffer < abs(stopLossVal) * 0.3) LossCrimson else TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    RecessedStatWell(
                        label = "Floor Cushion",
                        value = if (trailingActive) "%+.1f".format(floorCushion) else "Waiting",
                        valueColor = if (trailingActive) ProfitBright else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    RecessedStatWell(
                        label = "To Trail",
                        value = if (trailingActive) "Active" else "+%.1f".format(toTrailAct),
                        valueColor = if (trailingActive) ProfitBright else GoldAmber,
                        modifier = Modifier.weight(1f)
                    )
                    RecessedStatWell(
                        label = "To TP",
                        value = "+%.1f".format(toAdaptiveTp),
                        valueColor = ElectricBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecessedStatWell(
                            label = "Stop Buffer",
                            value = "%.1f %s".format(stopBuffer, currency),
                            valueColor = if (stopBuffer < abs(stopLossVal) * 0.3) LossCrimson else TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        RecessedStatWell(
                            label = "Floor Cushion",
                            value = if (trailingActive) "%+.1f".format(floorCushion) else "Waiting",
                            valueColor = if (trailingActive) ProfitBright else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecessedStatWell(
                            label = "To Trail Gate",
                            value = if (trailingActive) "Active" else "+%.1f".format(toTrailAct),
                            valueColor = if (trailingActive) ProfitBright else GoldAmber,
                            modifier = Modifier.weight(1f)
                        )
                        RecessedStatWell(
                            label = "To Adaptive TP",
                            value = "+%.1f".format(toAdaptiveTp),
                            valueColor = ElectricBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Quick live ratchet controls (monotonic — strictly raises locked floor)
        if (onRatchetFloor != null) {
            val canRatchet = basket != null && liveFloatingPnl > 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onRatchetFloor(TrailingRatchetMode.LOCK_BREAKEVEN) },
                    enabled = canRatchet,
                    border = BorderStroke(1.dp, if (canRatchet) ProfitEmerald else PanelBorder),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ratchet_breakeven_button")
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = "Lock breakeven floor",
                        tint = if (canRatchet) ProfitEmerald else TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "BE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canRatchet) ProfitEmerald else TextMuted,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { onRatchetFloor(TrailingRatchetMode.LOCK_HALF_PROFIT) },
                    enabled = canRatchet,
                    border = BorderStroke(1.dp, if (canRatchet) JarvisCyan else PanelBorder),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ratchet_half_profit_button")
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = "Lock 50 percent profit",
                        tint = if (canRatchet) JarvisCyan else TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Lock 50%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canRatchet) JarvisCyan else TextMuted,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { onRatchetFloor(TrailingRatchetMode.TIGHTEN_CUSHION) },
                    enabled = canRatchet,
                    border = BorderStroke(1.dp, if (canRatchet) GoldAmber else PanelBorder),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ratchet_tighten_button")
                ) {
                    Icon(
                        Icons.Filled.Bolt,
                        contentDescription = "Tighten trailing floor",
                        tint = if (canRatchet) GoldAmber else TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Tighten",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canRatchet) GoldAmber else TextMuted,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 4 real-time animated radial arc gauges tracking critical risk protection thresholds:
 * Basket Loss, Daily Loss Budget, Exposure Lots, and Margin Safety.
 */
@Composable
fun RiskProtectionGaugeRow(
    liveFloatingPnl: Double,
    dailyRealizedPnl: Double,
    openLots: Double,
    marginLevelPct: Double,
    riskConfig: RiskConfig,
    currency: String,
    modifier: Modifier = Modifier
) {
    val maxLoss = CurrencyConverter.convert(riskConfig.maxBasketLoss, riskConfig.riskReferenceCurrency, currency).coerceAtLeast(1.0)
    val dailyLimit = CurrencyConverter.convert(riskConfig.dailyLossLimit, riskConfig.riskReferenceCurrency, currency).coerceAtLeast(1.0)

    val basketLossUsed = (-liveFloatingPnl).coerceAtLeast(0.0)
    val basketLossRatio = (basketLossUsed / maxLoss).toFloat().coerceIn(0f, 1f)

    val dailyLossUsed = (-(dailyRealizedPnl + liveFloatingPnl.coerceAtMost(0.0))).coerceAtLeast(0.0)
    val dailyLossRatio = (dailyLossUsed / dailyLimit).toFloat().coerceIn(0f, 1f)

    val exposureRatio = if (riskConfig.maxAggregateLots > 0.0) {
        (openLots / riskConfig.maxAggregateLots).toFloat().coerceIn(0f, 1f)
    } else 0f

    val marginTarget = (riskConfig.minMarginLevelPct * 2.5).coerceAtLeast(300.0)
    val marginRatio = if (marginLevelPct > 0.0) (marginLevelPct / marginTarget).toFloat().coerceIn(0f, 1f) else 0f

    val gauges = listOf(
        RiskGaugeData(
            title = "Basket Risk",
            centerText = "${(basketLossRatio * 100).toInt()}%",
            subtitle = "-%.0f / %.0f".format(basketLossUsed, maxLoss),
            ratio = basketLossRatio,
            accent = when {
                basketLossRatio >= 0.8f -> LossCrimson
                basketLossRatio >= 0.5f -> GoldAmber
                else -> ProfitEmerald
            }
        ),
        RiskGaugeData(
            title = "Daily Loss",
            centerText = "${(dailyLossRatio * 100).toInt()}%",
            subtitle = "-%.0f / %.0f".format(dailyLossUsed, dailyLimit),
            ratio = dailyLossRatio,
            accent = when {
                dailyLossRatio >= 0.8f -> LossCrimson
                dailyLossRatio >= 0.5f -> GoldAmber
                else -> JarvisCyan
            }
        ),
        RiskGaugeData(
            title = "Lot Exposure",
            centerText = "%.2fL".format(openLots),
            subtitle = "Max %.2fL".format(riskConfig.maxAggregateLots),
            ratio = exposureRatio,
            accent = when {
                exposureRatio >= 0.85f -> LossCrimson
                exposureRatio >= 0.6f -> GoldAmber
                else -> ElectricBlue
            }
        ),
        RiskGaugeData(
            title = "Margin Floor",
            centerText = if (marginLevelPct > 0.0) "%.0f%%".format(marginLevelPct) else "0%",
            subtitle = "Min %.0f%%".format(riskConfig.minMarginLevelPct),
            ratio = marginRatio,
            accent = when {
                marginLevelPct > 0.0 && marginLevelPct < riskConfig.minMarginLevelPct -> LossCrimson
                marginLevelPct > 0.0 && marginLevelPct < riskConfig.minMarginLevelPct * 1.4 -> GoldAmber
                marginLevelPct > 0.0 -> ProfitBright
                else -> TextMuted
            }
        )
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth().testTag("risk_protection_gauge_row")) {
        val wide = maxWidth >= 520.dp
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gauges.forEach { g ->
                    RadialRiskGaugeTile(data = g, modifier = Modifier.weight(1f))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadialRiskGaugeTile(data = gauges[0], modifier = Modifier.weight(1f))
                    RadialRiskGaugeTile(data = gauges[1], modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadialRiskGaugeTile(data = gauges[2], modifier = Modifier.weight(1f))
                    RadialRiskGaugeTile(data = gauges[3], modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private data class RiskGaugeData(
    val title: String,
    val centerText: String,
    val subtitle: String,
    val ratio: Float,
    val accent: Color
)

@Composable
private fun RadialRiskGaugeTile(
    data: RiskGaugeData,
    modifier: Modifier = Modifier
) {
    val animatedRatio by animateFloatAsState(
        targetValue = data.ratio,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "gauge_${data.title}"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg.copy(alpha = 0.82f))
            .border(1.dp, data.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = data.title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier.size(60.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(58.dp)) {
                val stroke = 7.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = data.accent,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedRatio.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = data.centerText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = data.accent,
                maxLines = 1
            )
        }
        Text(
            text = data.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Interactive Risk & Trailing Floor Controller with:
 * - Risk profile presets (Conservative / Balanced / Aggressive)
 * - Sliders + +/- stepper controls for real-time tuning
 * - Live corridor preview synchronized with every slider drag
 * - Atomic Apply & Save Live button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrailingFloorInteractiveControlsCard(
    riskConfig: RiskConfig,
    basket: ActiveBasket?,
    liveFloatingPnl: Double,
    currency: String,
    onApplyRiskConfig: (RiskConfig) -> Unit,
    onRatchetFloor: (TrailingRatchetMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var maxLoss by remember(riskConfig) { mutableDoubleStateOf(riskConfig.maxBasketLoss) }
    var trailAct by remember(riskConfig) { mutableDoubleStateOf(riskConfig.trailingActivationProfit) }
    var trailDist by remember(riskConfig) { mutableDoubleStateOf(riskConfig.trailingDistance) }
    var adaptiveTp by remember(riskConfig) { mutableDoubleStateOf(riskConfig.adaptiveTpThreshold) }
    var dailyLimit by remember(riskConfig) { mutableDoubleStateOf(riskConfig.dailyLossLimit) }
    var maxLots by remember(riskConfig) { mutableDoubleStateOf(riskConfig.maxAggregateLots) }
    var activePreset by remember { mutableStateOf<RiskPreset?>(null) }

    val draftConfig = remember(riskConfig, maxLoss, trailAct, trailDist, adaptiveTp, dailyLimit, maxLots) {
        riskConfig.copy(
            maxBasketLoss = round2(maxLoss),
            trailingActivationProfit = round2(trailAct),
            trailingDistance = round2(trailDist),
            adaptiveTpThreshold = round2(adaptiveTp),
            dailyLossLimit = round2(dailyLimit),
            maxAggregateLots = round2(maxLots)
        )
    }
    val hasUnsavedChanges = draftConfig != riskConfig

    fun applyPreset(preset: RiskPreset) {
        activePreset = preset
        when (preset) {
            RiskPreset.CONSERVATIVE -> {
                maxLoss = 45.0
                trailAct = 140.0
                trailDist = 45.0
                adaptiveTp = 400.0
                dailyLimit = 180.0
                maxLots = 0.05
            }
            RiskPreset.BALANCED -> {
                maxLoss = 85.0
                trailAct = 250.0
                trailDist = 85.0
                adaptiveTp = 700.0
                dailyLimit = 350.0
                maxLots = 0.10
            }
            RiskPreset.AGGRESSIVE -> {
                maxLoss = 150.0
                trailAct = 380.0
                trailDist = 120.0
                adaptiveTp = 1100.0
                dailyLimit = 600.0
                maxLots = 0.25
            }
        }
    }

    JarvisPanelCard(
        modifier = modifier.fillMaxWidth().testTag("interactive_trailing_controls_card"),
        borderColor = if (hasUnsavedChanges) GoldAmber.copy(alpha = 0.75f) else CyanBorderGlow.copy(alpha = 0.55f)
    ) {
        PanelHeader(
            title = "Interactive Trailing & Risk Controls",
            accent = if (hasUnsavedChanges) GoldAmber else JarvisCyan,
            trailing = {
                StatusPill(
                    text = if (hasUnsavedChanges) "PREVIEWING" else "SYNCED",
                    color = if (hasUnsavedChanges) GoldAmber else ProfitEmerald
                )
            }
        )
        Spacer(Modifier.height(8.dp))

        // Live preview corridor responds immediately as sliders move
        TrailingFloorInteractiveVisualizer(
            liveFloatingPnl = liveFloatingPnl,
            basket = basket,
            riskConfig = riskConfig,
            previewConfig = if (hasUnsavedChanges) draftConfig else null,
            currency = currency,
            onRatchetFloor = onRatchetFloor
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Quick Risk Profiles (Ref: ${riskConfig.riskReferenceCurrency})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RiskPreset.entries.forEach { preset ->
                val selected = activePreset == preset
                val accent = when (preset) {
                    RiskPreset.CONSERVATIVE -> ProfitEmerald
                    RiskPreset.BALANCED -> JarvisCyan
                    RiskPreset.AGGRESSIVE -> GoldAmber
                }
                OutlinedButton(
                    onClick = { applyPreset(preset) },
                    border = BorderStroke(1.dp, if (selected) accent else PanelBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) accent.copy(alpha = 0.16f) else ObsidianBg
                    ),
                    modifier = Modifier.testTag("risk_preset_${preset.name.lowercase()}")
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accent else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.55f))
        Spacer(Modifier.height(8.dp))

        ThresholdSliderRow(
            label = "Max Basket Loss",
            value = maxLoss,
            valueText = "-%.1f %s".format(maxLoss, riskConfig.riskReferenceCurrency),
            range = 10f..400f,
            step = 5.0,
            accent = LossCrimson,
            tagPrefix = "slider_max_loss",
            onValueChange = { maxLoss = it.coerceIn(10.0, 400.0); activePreset = null }
        )
        ThresholdSliderRow(
            label = "Trailing Activation Gate",
            value = trailAct,
            valueText = "+%.1f %s".format(trailAct, riskConfig.riskReferenceCurrency),
            range = 20f..800f,
            step = 10.0,
            accent = GoldAmber,
            tagPrefix = "slider_trail_act",
            onValueChange = {
                trailAct = it.coerceIn(20.0, 800.0)
                if (trailDist > trailAct * 0.9) trailDist = round2(trailAct * 0.9)
                activePreset = null
            }
        )
        ThresholdSliderRow(
            label = "Trailing Floor Distance",
            value = trailDist,
            valueText = "%.1f %s".format(trailDist, riskConfig.riskReferenceCurrency),
            range = 5f..300f,
            step = 5.0,
            accent = ProfitBright,
            tagPrefix = "slider_trail_dist",
            onValueChange = { trailDist = it.coerceIn(5.0, 300.0); activePreset = null }
        )
        ThresholdSliderRow(
            label = "Adaptive TP Target",
            value = adaptiveTp,
            valueText = "+%.1f %s".format(adaptiveTp, riskConfig.riskReferenceCurrency),
            range = 50f..2000f,
            step = 25.0,
            accent = ElectricBlue,
            tagPrefix = "slider_adaptive_tp",
            onValueChange = { adaptiveTp = it.coerceIn(50.0, 2000.0); activePreset = null }
        )
        ThresholdSliderRow(
            label = "Daily Loss Limit",
            value = dailyLimit,
            valueText = "-%.1f %s".format(dailyLimit, riskConfig.riskReferenceCurrency),
            range = 25f..1500f,
            step = 25.0,
            accent = LossCrimson.copy(alpha = 0.85f),
            tagPrefix = "slider_daily_limit",
            onValueChange = { dailyLimit = it.coerceIn(25.0, 1500.0); activePreset = null }
        )
        ThresholdSliderRow(
            label = "Max Exposure Lots",
            value = maxLots,
            valueText = "%.2f Lots".format(maxLots),
            range = 0.01f..1.00f,
            step = 0.01,
            accent = JarvisCyan,
            tagPrefix = "slider_max_lots",
            onValueChange = { maxLots = round2(it.coerceIn(0.01, 1.00)); activePreset = null }
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onApplyRiskConfig(draftConfig) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasUnsavedChanges) ProfitEmerald else JarvisCyan,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("apply_live_thresholds_button")
            ) {
                Icon(Icons.Filled.Tune, contentDescription = "Apply live thresholds", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (hasUnsavedChanges) "Apply Live Thresholds" else "Re-Sync Active Basket",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasUnsavedChanges) {
                OutlinedButton(
                    onClick = {
                        maxLoss = riskConfig.maxBasketLoss
                        trailAct = riskConfig.trailingActivationProfit
                        trailDist = riskConfig.trailingDistance
                        adaptiveTp = riskConfig.adaptiveTpThreshold
                        dailyLimit = riskConfig.dailyLossLimit
                        maxLots = riskConfig.maxAggregateLots
                        activePreset = null
                    },
                    border = BorderStroke(1.dp, PanelBorder),
                    modifier = Modifier.testTag("revert_thresholds_button")
                ) {
                    Text("Revert", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ThresholdSliderRow(
    label: String,
    value: Double,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    step: Double,
    accent: Color,
    tagPrefix: String,
    onValueChange: (Double) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onValueChange(round2(value - step)) },
                modifier = Modifier.testTag("${tagPrefix}_dec")
            ) {
                Icon(
                    Icons.Filled.Remove,
                    contentDescription = "Decrease $label",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Slider(
                value = value.toFloat().coerceIn(range.start, range.endInclusive),
                onValueChange = { onValueChange(round2(it.toDouble())) },
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = PanelBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag(tagPrefix)
            )
            IconButton(
                onClick = { onValueChange(round2(value + step)) },
                modifier = Modifier.testTag("${tagPrefix}_inc")
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Increase $label",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun round2(v: Double): Double = round(v * 100.0) / 100.0
