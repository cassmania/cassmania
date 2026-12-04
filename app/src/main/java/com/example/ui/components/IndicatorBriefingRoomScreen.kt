package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import com.example.util.IndicatorBacktest
import com.example.util.BacktestResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Candle
import com.example.data.model.CoinDefinition
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.Timeframe
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.BriefingSentiment
import com.example.util.FormatUtils
import com.example.util.IndicatorBriefingEngine
import com.example.util.IndicatorBriefingItem
import com.example.util.TechnicalIndicatorData

@Composable
fun IndicatorBriefingRoomScreen(
    coin: CoinDefinition,
    exchange: ExchangeSource,
    timeframe: Timeframe,
    ticker: CoinTicker?,
    candles: List<Candle>,
    indicators: TechnicalIndicatorData,
    kimchiPremiumPercent: Double?,
    onSelectTimeframe: (Timeframe) -> Unit,
    onClose: () -> Unit,
    isLoadingOlder: Boolean = false,
    historyExhausted: Boolean = false,
    onLoadOlder: () -> Unit = {}
) {
    val palette = LocalMacPalette.current
    BackHandler(onBack = onClose)
    val context = LocalContext.current

    val report = remember(
        coin.symbol, exchange, timeframe, ticker?.price, candles.size, candles.lastOrNull()?.close, kimchiPremiumPercent
    ) {
        IndicatorBriefingEngine.generateReport(
            symbol = coin.symbol,
            coinNameKo = coin.nameKo,
            exchange = exchange,
            timeframe = timeframe,
            ticker = ticker,
            candles = candles,
            indicators = indicators,
            kimchiPremiumPercent = kimchiPremiumPercent
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = palette.windowBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // macOS Briefing Room Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MacTrafficLights()
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "지표 브리핑 룸",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        val priceStr = ticker?.price?.takeIf { it > 0.0 }?.let {
                            FormatUtils.formatPrice(it, exchange)
                        } ?: "—"
                        Text(
                            text = "${coin.nameKo} (${coin.symbol}/${exchange.quoteCurrency}) · $priceStr",
                            style = NumericPriceStyle.copy(fontSize = 11.sp),
                            color = palette.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val text = buildString {
                            appendLine("[지표 브리핑 룸] ${coin.nameKo} (${coin.symbol}/${exchange.quoteCurrency}) · ${timeframe.shortLabel}")
                            appendLine(report.headlineSummary)
                            appendLine(report.executiveBriefing)
                            appendLine("상승 ${report.bullishCount} / 중립 ${report.neutralCount} / 하락 ${report.bearishCount}")
                            report.items.forEach {
                                appendLine()
                                appendLine("■ ${it.title} [${it.badgeLabel}] ${it.liveValueText}")
                                appendLine(it.interpretationText)
                            }
                        }
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("briefing", text))
                        Toast.makeText(context, "브리핑을 복사했습니다", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_briefing_room")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "브리핑 복사",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_briefing_room")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "닫기",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            // Timeframe Bar inside Briefing Room
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MacSegmentedControl(
                    items = Timeframe.entries,
                    neon = true,
                    selectedItem = timeframe,
                    labelProvider = { it.labelFor(exchange) },
                    onItemSelected = onSelectTimeframe,
                    tagPrefix = "briefing_tf",
                    itemPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            // Scrollable Briefing Content
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val twoColumns = maxWidth >= 720.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Executive Summary Card
                    ExecutiveBriefingCard(
                        timeframeLabel = timeframe.shortLabel,
                        headline = report.headlineSummary,
                        summary = report.executiveBriefing,
                        bullCount = report.bullishCount,
                        neutralCount = report.neutralCount,
                        bearCount = report.bearishCount
                    )

                    BacktestRecommendationCard(
                        candles = candles,
                        indicators = indicators,
                        timeframe = timeframe,
                        isLoadingOlder = isLoadingOlder,
                        historyExhausted = historyExhausted,
                        onLoadOlder = onLoadOlder
                    )

                    if (twoColumns) {
                        report.items.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { item ->
                                    IndicatorBriefingDetailCard(
                                        item = item,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        report.items.forEach { item ->
                            IndicatorBriefingDetailCard(item = item)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ExecutiveBriefingCard(
    timeframeLabel: String,
    headline: String,
    summary: String,
    bullCount: Int,
    neutralCount: Int,
    bearCount: Int
) {
    val palette = LocalMacPalette.current
    val total = (bullCount + neutralCount + bearCount).coerceAtLeast(1)
    val bullWeight = bullCount.toFloat() / total
    val neutWeight = neutralCount.toFloat() / total
    val bearWeight = bearCount.toFloat() / total

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "실시간 종합 브리핑 ($timeframeLabel)",
                style = MaterialTheme.typography.titleMedium,
                color = palette.accent,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoteCountPill("강세 $bullCount", palette.bullColor)
                VoteCountPill("중립 $neutralCount", palette.textSecondary)
                VoteCountPill("약세 $bearCount", palette.bearColor)
            }
        }

        Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold
        )

        // Proportional Sentiment Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.elevatedSurface),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (bullWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(bullWeight)
                        .fillMaxHeight()
                        .background(palette.bullColor)
                )
            }
            if (neutWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(neutWeight)
                        .fillMaxHeight()
                        .background(palette.textTertiary.copy(alpha = 0.5f))
                )
            }
            if (bearWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(bearWeight)
                        .fillMaxHeight()
                        .background(palette.bearColor)
                )
            }
        }

        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            lineHeight = 21.sp
        )
    }
}

@Composable
private fun VoteCountPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
private fun IndicatorBriefingDetailCard(
    item: IndicatorBriefingItem,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val sentimentColor = when (item.sentiment) {
        BriefingSentiment.BULLISH -> palette.bullColor
        BriefingSentiment.BEARISH -> palette.bearColor
        BriefingSentiment.NEUTRAL -> palette.textSecondary
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Card Title & Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(sentimentColor.copy(alpha = 0.14f))
                    .border(1.dp, sentimentColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = item.badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.sp,
                    color = sentimentColor
                )
            }
        }

        // Live Generated Value Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = item.liveValueText,
                style = NumericPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        }

        // Optional Visual Gauge (RSI / Stochastic / Bollinger %B)
        if (item.gaugeRatio != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.elevatedSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(item.gaugeRatio.coerceIn(0.03f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(sentimentColor)
                    )
                }
                if (item.gaugeLabelLeft != null && item.gaugeLabelRight != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.gaugeLabelLeft,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 10.sp,
                            color = palette.textTertiary
                        )
                        Text(
                            text = item.gaugeLabelRight,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 10.sp,
                            color = palette.textTertiary
                        )
                    }
                }
            }
        }

        // Real-time Chart Interpretation
        Text(
            text = item.interpretationText,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
            lineHeight = 20.sp
        )

        // Indicator Concept & How to Read Guide
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.accent.copy(alpha = 0.08f))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "지표 의미 & 해석 가이드",
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.sp,
                    color = palette.accent
                )
                Text(
                    text = item.meaningGuideText,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/** 보조지표마다 불러온 차트 전체에 신호를 대입해 채점하고 순위를 보여 준다. */
@Composable
private fun BacktestRecommendationCard(
    candles: List<Candle>,
    indicators: TechnicalIndicatorData,
    timeframe: Timeframe,
    isLoadingOlder: Boolean,
    historyExhausted: Boolean,
    onLoadOlder: () -> Unit
) {
    val palette = LocalMacPalette.current
    var horizon by remember { mutableIntStateOf(10) }
    val report = remember(candles.size, candles.firstOrNull()?.timestampMs, timeframe, horizon) {
        if (candles.size >= 60) IndicatorBacktest.run(candles, indicators, horizon) else null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("backtest_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "지표 적중률 검증",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Text(
            text = "불러온 ${candles.size}봉에 지표별 매수·매도 신호를 대입해, 신호 뒤 ${horizon}봉 지나 방향이 맞았는지 셌습니다. " +
                "'기준'은 같은 기간 아무 때나 같은 방향으로 들어갔을 때의 적중률이고, 순위는 표본 수까지 따진 보수적 우위(95% 신뢰 하한 − 기준)로 매깁니다.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("채점 기간", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            MacSegmentedControl(
                items = listOf(5, 10, 20),
                selectedItem = horizon,
                labelProvider = { "${it}봉 뒤" },
                onItemSelected = { horizon = it },
                tagPrefix = "bt_h",
                itemPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        if (report == null) {
            Text("봉이 60개 이상 있어야 검증할 수 있습니다.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        } else {
            val best = report.best
            Text(
                text = when {
                    best == null -> "신호가 충분히 나온 지표가 없습니다. 과거 데이터를 더 불러오세요."
                    best.reliable -> "추천: ${best.name} — 기준보다 확실히 잘 맞았습니다."
                    else -> "추천할 만큼 확실한 지표가 없습니다. 가장 나은 후보는 ${best.name}이지만 우연과 구분되지 않습니다."
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (best?.reliable == true) palette.accent else palette.textPrimary
            )
            report.results.forEachIndexed { i, r ->
                val top = i == 0 && r.samples >= BacktestResult.MIN_SAMPLES
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (top) palette.accent.copy(alpha = 0.10f) else palette.elevatedSurface)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${i + 1}. ${r.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (r.samples == 0) "신호 없음" else "${(r.hitRate * 100).roundToInt()}% · ${r.samples}회",
                            style = NumericPriceStyle.copy(fontSize = 13.sp),
                            color = palette.textPrimary
                        )
                    }
                    if (r.samples > 0) {
                        val edgeP = r.edge * 100
                        val sig = when (r.lastSignal) { 1 -> "매수"; -1 -> "매도"; else -> "없음" }
                        Text(
                            text = "기준 ${(r.baselineRate * 100).roundToInt()}% 대비 ${if (edgeP >= 0) "+" else ""}${"%.1f".format(edgeP)}%p · " +
                                "평균 ${"%+.2f".format(r.avgReturnPct)}% · 마지막 신호 $sig" +
                                (if (r.lastSignalBarsAgo >= 0) " (${r.lastSignalBarsAgo}봉 전)" else "") +
                                (if (r.samples < BacktestResult.MIN_SAMPLES) " · 표본 부족" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                    Text(r.rule, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                }
            }
        }
        Text(
            text = when {
                isLoadingOlder -> "과거 데이터 불러오는 중…"
                historyExhausted -> "더 불러올 과거 데이터가 없습니다(또는 상한 5000봉)."
                else -> "과거 데이터 더 불러오기 → 표본이 늘어 판단이 정확해집니다"
            },
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(enabled = !isLoadingOlder && !historyExhausted) { onLoadOlder() }
                .padding(vertical = 8.dp)
                .testTag("bt_load_older")
        )
        Text(
            text = "과거 성적이 앞으로를 보장하지 않습니다. 수수료·슬리피지는 빼지 않았습니다.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary
        )
    }
}