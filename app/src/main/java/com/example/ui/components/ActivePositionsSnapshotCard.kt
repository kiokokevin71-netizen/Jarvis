package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.OpenPosition
import com.example.core.model.TradeDirection
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.ElectricBlue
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

/**
 * Real-time Active Trade Positions Card rendered on the JARVIS Overview dashboard.
 * Shows live open MT5 positions with proportional P/L bars, or a clean 0-open empty state.
 */
@Composable
fun ActivePositionsSnapshotCard(
    positions: List<OpenPosition>,
    currency: String,
    liveFloatingPnl: Double,
    onOpenBasketManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val maxAbsPnl = (positions.maxOfOrNull { abs(it.netPnl) } ?: 0.0).coerceAtLeast(1.0)
    val totalLots = positions.sumOf { it.lotSize }

    JarvisPanelCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("overview_active_positions_card"),
        borderColor = if (positions.isNotEmpty()) ElectricBlue.copy(alpha = 0.65f) else CyanBorderGlow.copy(alpha = 0.4f)
    ) {
        PanelHeader(
            title = "Active Trade Positions",
            accent = if (positions.isNotEmpty()) ElectricBlue else TextMuted,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = "${positions.size} Open • ${"%.2f".format(totalLots)}L",
                        color = if (positions.isNotEmpty()) JarvisCyan else TextMuted
                    )
                    OutlinedButton(
                        onClick = onOpenBasketManager,
                        border = BorderStroke(1.dp, CyanBorderGlow.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = ObsidianBg),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("open_basket_manager_button")
                    ) {
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        if (positions.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBg.copy(alpha = 0.72f))
                    .border(1.dp, PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = "No active positions",
                    tint = TextMuted,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "0 Open Positions • Float 0.00 $currency",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Positions synchronize live from MT5 Bridge. Use Try Sim on the price strip to test live tickets.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            val netColor = when {
                liveFloatingPnl > 0.0 -> ProfitBright
                liveFloatingPnl < 0.0 -> LossCrimson
                else -> TextSecondary
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aggregate Net Floating P/L",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = "%+.2f %s".format(liveFloatingPnl, currency),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = netColor
                )
            }
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                positions.take(6).forEach { pos ->
                    PositionTicketRow(pos = pos, currency = currency, maxAbsPnl = maxAbsPnl)
                }
                if (positions.size > 6) {
                    Text(
                        text = "+${positions.size - 6} more open ticket(s) — tap Manage to inspect full basket.",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun PositionTicketRow(
    pos: OpenPosition,
    currency: String,
    maxAbsPnl: Double
) {
    val isBuy = pos.direction == TradeDirection.BUY
    val dirColor = if (isBuy) ProfitEmerald else LossCrimson
    val pnlColor = when {
        pos.netPnl > 0.0 -> ProfitBright
        pos.netPnl < 0.0 -> LossCrimson
        else -> TextSecondary
    }
    val barFraction = (abs(pos.netPnl) / maxAbsPnl).toFloat().coerceIn(0.04f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg.copy(alpha = 0.82f))
            .border(1.dp, PanelBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                StatusPill(text = pos.direction.name, color = dirColor)
                Text(
                    text = "${pos.symbol} #${pos.ticket}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "%+.2f %s".format(pos.netPnl, currency),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = pnlColor
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "%.2fL  •  %.2f → %.2f".format(pos.lotSize, pos.openPrice, pos.currentPrice),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextSecondary
            )
            Text(
                text = "Comm %.2f | Swap %.2f".format(pos.commission, pos.swap),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = TextMuted
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PanelBorder.copy(alpha = 0.45f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barFraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(pnlColor)
            )
        }
    }
}
