package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuType

/**
 * Snapshot of honest Android telemetry rendered by [TelemetryStrip].
 * No fake latencies, `SYNC 99.8%`, or simulated temperatures.
 */
data class TelemetrySnapshot(
    val savedAiKeys: Int,
    val totalAiKeys: Int,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val syncLabel: String,
    val syncCaption: String,
    val syncProgress: Float,
    val voiceLabel: String,
    val voiceCaption: String,
    val voiceProgress: Float,
)

/**
 * F4 — Live Telemetry Strip with 4 equal-width circular ring gauge tiles.
 */
@Composable
fun TelemetryStrip(
    snapshot: TelemetrySnapshot,
    onMemoryContextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    val pillShape = RoundedCornerShape(999.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ShowChart,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "LIVE TELEMETRY GAUGES",
                    style = WaifuType.HudLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                )
            }

            Text(
                text = "Memory Context",
                style = WaifuType.HudLabel,
                fontSize = 10.sp,
                color = colors.primary,
                modifier = Modifier
                    .background(colors.panelBg, pillShape)
                    .border(1.dp, colors.panelBorder, pillShape)
                    .clickable(onClick = onMemoryContextClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        val keysProgress = if (snapshot.totalAiKeys > 0) {
            (snapshot.savedAiKeys.toFloat() / snapshot.totalAiKeys.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val memProgress = if (snapshot.heapMaxMb > 0L) {
            (snapshot.heapUsedMb.toFloat() / snapshot.heapMaxMb.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TelemetryGaugeTile(
                topLabel = "API KEYS",
                centerValue = "${snapshot.savedAiKeys}/${snapshot.totalAiKeys}",
                bottomCaption = if (snapshot.savedAiKeys > 0) "READY" else "NONE SET",
                progress = keysProgress,
                ringColor = if (snapshot.savedAiKeys > 0) colors.primary else colors.inkMuted,
                modifier = Modifier.weight(1f),
            )
            TelemetryGaugeTile(
                topLabel = "MEMORY",
                centerValue = "${snapshot.heapUsedMb} MB",
                bottomCaption = "/ ${snapshot.heapMaxMb} MB MAX",
                progress = memProgress,
                ringColor = colors.emphasis,
                modifier = Modifier.weight(1f),
            )
            TelemetryGaugeTile(
                topLabel = "SYNC STATE",
                centerValue = snapshot.syncLabel,
                bottomCaption = snapshot.syncCaption,
                progress = snapshot.syncProgress.coerceIn(0f, 1f),
                ringColor = if (snapshot.syncProgress >= 1f) colors.primary else colors.emphasis,
                modifier = Modifier.weight(1f),
            )
            TelemetryGaugeTile(
                topLabel = "VOICE LINK",
                centerValue = snapshot.voiceLabel,
                bottomCaption = snapshot.voiceCaption,
                progress = snapshot.voiceProgress.coerceIn(0f, 1f),
                ringColor = if (snapshot.voiceProgress > 0f) colors.primary else colors.inkMuted,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TelemetryGaugeTile(
    topLabel: String,
    centerValue: String,
    bottomCaption: String,
    progress: Float,
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .background(colors.panelBg, shape)
            .border(1.dp, colors.panelBorder, shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = topLabel,
            style = WaifuType.HudLabel,
            fontSize = 9.sp,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Box(
            modifier = Modifier.size(54.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(54.dp)) {
                val strokeWidth = 4.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = ringColor.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                if (progress > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }

            Text(
                text = centerValue,
                style = WaifuType.HudLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }

        Spacer(Modifier.height(0.dp))
        Text(
            text = bottomCaption,
            style = WaifuType.HudLabel,
            fontSize = 8.sp,
            color = ringColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
