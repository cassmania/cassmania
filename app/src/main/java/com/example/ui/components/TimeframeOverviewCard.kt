package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Timeframe
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.TimeframeOverview
import com.example.util.TimeframeStatus
import java.util.Locale

/** 1시간~주봉의 지금 상태를 한 표로. 칸을 누르면 차트가 그 시간봉으로 바뀐다. */
@Composable
fun TimeframeOverviewCard(
    statuses: Map<Timeframe, TimeframeStatus>,
    selected: Timeframe,
    onSelectTimeframe: (Timeframe) -> Unit
) {
    val palette = LocalMacPalette.current
    val loaded = TimeframeOverview.TIMEFRAMES.mapNotNull { statuses[it] }
    val up = loaded.count { it.overall > 0 }
    val down = loaded.count { it.overall < 0 }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("timeframe_overview"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "시간봉 한눈에 보기",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Text(
            text = when {
                loaded.isEmpty() -> "시간봉별 상태를 불러오는 중…"
                up == loaded.size -> "${loaded.size}개 시간봉이 모두 상승 상태입니다"
                down == loaded.size -> "${loaded.size}개 시간봉이 모두 하락 상태입니다"
                else -> "상승 $up · 하락 $down · 섞임 ${loaded.size - up - down}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.width(68.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("", "슈퍼트렌드", "이평선", "MACD", "RSI").forEach { LabelCell(it) }
            }
            TimeframeOverview.TIMEFRAMES.forEach { tf ->
                val s = statuses[tf]
                val active = tf == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable(onClickLabel = "${tf.shortLabel} 차트 보기") { onSelectTimeframe(tf) }
                        .padding(vertical = 8.dp)
                        .testTag("overview_${tf.name}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ValueCell(tf.shortLabel, if (active) palette.accent else palette.textPrimary, bold = true)
                    DirectionCell(s?.supertrend)
                    DirectionCell(s?.movingAverage)
                    DirectionCell(s?.macd)
                    val rsi = s?.rsi
                    ValueCell(
                        text = rsi?.let { String.format(Locale.US, "%.0f", it) } ?: "·",
                        color = when {
                            rsi == null -> palette.textTertiary
                            rsi >= 70.0 -> palette.bearColor
                            rsi <= 30.0 -> palette.bullColor
                            else -> palette.textPrimary
                        }
                    )
                }
            }
        }
        Text(
            text = "▲ 상승 ▼ 하락 – 섞임. 지금 상태를 모은 것이며 앞으로의 방향을 예측하지 않습니다.",
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = palette.textSecondary
        )
    }
}

@Composable
private fun LabelCell(text: String) {
    Text(text = text, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 1, color = LocalMacPalette.current.textSecondary)
}

@Composable
private fun ValueCell(text: String, color: Color, bold: Boolean = false) {
    Text(
        text = text,
        style = NumericPriceStyle.copy(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold),
        color = color,
        maxLines = 1,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun DirectionCell(value: Int?) {
    val palette = LocalMacPalette.current
    val (mark, color, spoken) = when {
        value == null -> Triple("·", palette.textTertiary, "불러오는 중")
        value > 0 -> Triple("▲", palette.bullColor, "상승")
        value < 0 -> Triple("▼", palette.bearColor, "하락")
        else -> Triple("–", palette.textSecondary, "섞임")
    }
    Text(
        text = mark,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = color,
        modifier = Modifier.semantics { contentDescription = spoken }
    )
}
