package com.dragonking.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.network.NetworkQuality
import com.dragonking.android.network.NetworkStateSnapshot
import com.dragonking.android.ui.theme.HudBodyFontFamily

private val PingGreen = Color(0xFF4ADE80)
private val PingYellow = Color(0xFFFACC15)
private val PingRed = Color(0xFFEF4444)
private val PingUnavailable = Color(0xFF94A3B8)
private val PingInactiveBar = Color(0x4D475569)

/**
 * Compact dark-red/black live network latency indicator placed immediately to the right of
 * the gameplay Hearts/Lives card. Uses custom pixel latency bars (never a Wi-Fi arc icon).
 */
@Composable
fun LivePingIndicator(
    networkState: NetworkStateSnapshot,
    modifier: Modifier = Modifier
) {
    val qualityColor = when (networkState.quality) {
        NetworkQuality.GOOD -> PingGreen
        NetworkQuality.MODERATE -> PingYellow
        NetworkQuality.POOR -> PingRed
        NetworkQuality.CONNECTING -> PingYellow
        NetworkQuality.UNAVAILABLE -> PingUnavailable
    }

    val activeBars = when (networkState.quality) {
        NetworkQuality.GOOD -> 3
        NetworkQuality.MODERATE -> 2
        NetworkQuality.POOR -> 1
        NetworkQuality.CONNECTING -> 1
        NetworkQuality.UNAVAILABLE -> 0
    }

    val borderColor = when (networkState.quality) {
        NetworkQuality.POOR -> Color(0xCCEF4444)
        NetworkQuality.MODERATE, NetworkQuality.CONNECTING -> Color(0x99B91C1C)
        NetworkQuality.GOOD -> Color(0x88B91C1C)
        NetworkQuality.UNAVAILABLE -> Color(0x66991B1B)
    }

    val qualityLabel = when (networkState.quality) {
        NetworkQuality.GOOD -> stringResource(R.string.hud_ping_quality_good)
        NetworkQuality.MODERATE -> stringResource(R.string.hud_ping_quality_moderate)
        NetworkQuality.POOR -> stringResource(R.string.hud_ping_quality_poor)
        NetworkQuality.CONNECTING -> stringResource(R.string.hud_ping_quality_connecting)
        NetworkQuality.UNAVAILABLE -> stringResource(R.string.hud_ping_quality_unavailable)
    }

    val pingText = networkState.displayPingText
    val desc = stringResource(R.string.hud_ping_content_desc, pingText, qualityLabel)

    Row(
        modifier = modifier
            .height(40.dp)
            .widthIn(min = 66.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xDB240B11),
                bottomColor = Color(0xE8100508),
                borderColor = borderColor,
                borderWidth = 1.dp,
                topHighlight = Color(0x2EFF6B6B)
            )
            .padding(horizontal = 9.dp)
            .testTag("live_ping_indicator")
            .semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PixelLatencyBarsIcon(
            activeBars = activeBars,
            activeColor = qualityColor,
            modifier = Modifier
                .size(width = 12.dp, height = 13.dp)
                .testTag("live_ping_quality_bars")
        )
        Text(
            text = pingText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                letterSpacing = 0.3.sp
            ),
            color = if (networkState.quality == NetworkQuality.UNAVAILABLE) PingUnavailable else qualityColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("live_ping_text")
        )
    }
}

/**
 * Sharp 3-bar vertical pixel signal block icon (strictly non-Wi-Fi geometric bars).
 */
@Composable
private fun PixelLatencyBarsIcon(
    activeBars: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gap = (w * 0.14f).coerceAtLeast(1f)
        val barWidth = ((w - gap * 2f) / 3f).coerceAtLeast(1.5f)
        val heights = floatArrayOf(h * 0.42f, h * 0.70f, h)

        for (i in 0..2) {
            val barH = heights[i]
            val x = i * (barWidth + gap)
            val y = h - barH
            val lit = i < activeBars
            drawRect(
                color = if (lit) activeColor else PingInactiveBar,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH)
            )
        }
    }
}
