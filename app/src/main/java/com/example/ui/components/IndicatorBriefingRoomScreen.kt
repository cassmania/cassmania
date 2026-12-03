package com.example.ui.components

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
    onClose: () -> Unit
) {
    val palette = LocalMacPalette.current
    BackHandler(onBack = onClose)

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
