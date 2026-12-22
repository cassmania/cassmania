@file:OptIn(ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Candle
import com.example.data.model.ChartMode
import com.example.data.model.ExchangeSource
import com.example.data.model.Timeframe
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.BollingerPoint
import com.example.util.MacdPoint
import com.example.util.StochasticPoint
import com.example.util.FormatUtils
import com.example.util.BacktestReport
import com.example.util.TechnicalIndicators
import com.example.util.IndicatorSignal
import com.example.util.PriceStructureData
import com.example.util.TechnicalIndicatorData
import com.example.util.TrendlineSegment
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InteractiveCoinChartCard(
    candles: List<Candle>,
    indicators: TechnicalIndicatorData,
    exchange: ExchangeSource,
    timeframe: Timeframe,
    chartMode: ChartMode,
    showMa: Boolean,
    showBollinger: Boolean,
    showVolume: Boolean,
    showRsi: Boolean,
    showMacd: Boolean,
    showStochastic: Boolean,
    showSupportResistance: Boolean,
    showTrendlines: Boolean,
    isLoading: Boolean,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectChartMode: (ChartMode) -> Unit,
    onToggleMa: () -> Unit,
    onToggleBollinger: () -> Unit,
    onToggleVolume: () -> Unit,
    onToggleRsi: () -> Unit,
    onToggleMacd: () -> Unit,
    onToggleStochastic: () -> Unit,
    onToggleSupportResistance: () -> Unit,
    onToggleTrendlines: () -> Unit,
    onOpenBriefingRoom: () -> Unit,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    isLoadingOlder: Boolean = false,
    onLoadOlder: () -> Unit = {},
    backtest: BacktestReport? = null
) {
    val palette = LocalMacPalette.current
    var selectedCandleIndex by remember(candles.size, timeframe, exchange) { mutableStateOf<Int?>(null) }

    var spanF by remember { mutableFloatStateOf(72f) }
    // 오른쪽 끝에서 몇 봉 과거로 밀었는지. 종목·봉이 바뀌면 최신으로 돌아온다.
    var endOffsetF by remember(timeframe, exchange, candles.isEmpty()) { mutableFloatStateOf(0f) }
    val win = chartWindow(candles.size, spanF, endOffsetF)
    val visibleCandles = remember(candles, win) { candles.subList(win.first, win.last + 1) }
    val offsetFromFull = win.first
    LaunchedEffect(win.first < 10, candles.size) { if (win.first < 10 && candles.isNotEmpty()) onLoadOlder() }
    val visibleStructure = remember(visibleCandles) { TechnicalIndicators.analyzePriceStructure(visibleCandles) }
    // 보이는 구간의 지표값: 목록을 복사하지 않고 같은 메모리를 가리키는 '창'만 만든다(예전엔 다시 그릴 때마다 5천 칸씩 복사)
    val vis = rememberVisibleIndicators(indicators, offsetFromFull, visibleCandles.size)
    val inspectedIndex = selectedCandleIndex?.coerceIn(0, (candles.size - 1).coerceAtLeast(0))
    val selectedVisibleIdx = if (inspectedIndex != null && inspectedIndex >= offsetFromFull) {
        inspectedIndex - offsetFromFull
    } else null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        // Row 1: 10 Timeframes (1분 ~ 월봉) + Fullscreen Wide View Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MacSegmentedControl(
                    items = Timeframe.entries,
                    neon = true,
                    selectedItem = timeframe,
                    labelProvider = { it.labelFor(exchange) },
                    onItemSelected = onSelectTimeframe,
                    tagPrefix = "timeframe",
                    itemPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevatedSurface)
                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenFullscreen)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("open_fullscreen_chart"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "전체화면 차트",
                    tint = palette.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "전체화면",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Row 2: Chart Mode + Technical Signal + Structure & Indicator Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevatedSurface)
                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ChartTypeChip(
                    selected = chartMode == ChartMode.CANDLE,
                    icon = Icons.Rounded.CandlestickChart,
                    label = stringResource(R.string.chart_candlestick),
                    onClick = { onSelectChartMode(ChartMode.CANDLE) },
                    modifier = Modifier.testTag("chart_mode_candle")
                )
                ChartTypeChip(
                    selected = chartMode == ChartMode.LINE,
                    icon = Icons.Rounded.ShowChart,
                    label = stringResource(R.string.chart_line),
                    onClick = { onSelectChartMode(ChartMode.LINE) },
                    modifier = Modifier.testTag("chart_mode_line")
                )
            }

            if (candles.isNotEmpty()) {
                SignalSummaryBadge(
                    signal = indicators.summarySignal,
                    onClick = onOpenBriefingRoom
                )
            }

            IndicatorChip(
                label = "지지·저항",
                active = showSupportResistance,
                dotColor = palette.bullColor,
                onClick = onToggleSupportResistance,
                modifier = Modifier.testTag("toggle_sr")
            )
            IndicatorChip(
                label = "추세선",
                active = showTrendlines,
                dotColor = palette.amber,
                onClick = onToggleTrendlines,
                modifier = Modifier.testTag("toggle_trendline")
            )
            IndicatorChip(
                label = "MA 7·25·99",
                active = showMa,
                dotColor = palette.ma7Color,
                onClick = onToggleMa,
                modifier = Modifier.testTag("toggle_ma")
            )
            IndicatorChip(
                label = "볼린저밴드",
                active = showBollinger,
                dotColor = palette.accent,
                onClick = onToggleBollinger,
                modifier = Modifier.testTag("toggle_bollinger")
            )
            IndicatorChip(
                label = stringResource(R.string.indicator_volume),
                active = showVolume,
                dotColor = palette.bullColor,
                onClick = onToggleVolume,
                modifier = Modifier.testTag("toggle_volume")
            )
            IndicatorChip(
                label = "RSI(14)",
                active = showRsi,
                dotColor = palette.ma25Color,
                onClick = onToggleRsi,
                modifier = Modifier.testTag("toggle_rsi")
            )
            IndicatorChip(
                label = "MACD",
                active = showMacd,
                dotColor = palette.accent,
                onClick = onToggleMacd,
                modifier = Modifier.testTag("toggle_macd")
            )
            IndicatorChip(
                label = "스토캐스틱",
                active = showStochastic,
                dotColor = palette.ma7Color,
                onClick = onToggleStochastic,
                modifier = Modifier.testTag("toggle_stochastic")
            )
        }

        // Price Structure (Support / Resistance / Trendline) Readout Strip
        if (candles.isNotEmpty() && (showSupportResistance || showTrendlines)) {
            Spacer(modifier = Modifier.height(8.dp))
            PriceStructureSummaryStrip(
                timeframe = timeframe,
                // 차트에 그려진 선과 같은 값(보이는 구간 기준)을 보여 준다
                structure = visibleStructure,
                candleCount = visibleCandles.size,
                exchange = exchange,
                showSupportResistance = showSupportResistance,
                showTrendlines = showTrendlines
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Crosshair HUD or Overlay Legend Row
        val inspectedCandle = if (inspectedIndex != null && candles.isNotEmpty()) {
            candles[inspectedIndex]
        } else null

        if (inspectedCandle != null) {
            CrosshairHudBar(
                candle = inspectedCandle,
                exchange = exchange,
                timeframe = timeframe
            )
        } else if (candles.isNotEmpty()) {
            OverlayLegendRow(
                indicators = indicators,
                exchange = exchange,
                showMa = showMa,
                showBollinger = showBollinger
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 추천 지표(불러온 전체 기간에 대입해 채점) — 누르면 브리핑 룸에서 전체 순위
        backtest?.let { report ->
            val rec = report.recommended
            val cand = report.candidate
            val text = when {
                rec != null -> "추천 지표 ${rec.name} · 적중 ${(rec.hitRate * 100).roundToInt()}% " +
                    "(${rec.samples}회, 무작위 ${(rec.baselineRate * 100).roundToInt()}%) ›"
                cand != null -> "확정된 추천 없음 · 후보 ${cand.name} ${(cand.hitRate * 100).roundToInt()}% " +
                    "(${cand.samples}회, 무작위 ${(cand.baselineRate * 100).roundToInt()}%) — 우연일 수 있어요 ›"
                report.best != null -> "믿을 만한 지표 없음 · 8개 모두 무작위로 들어간 것과 구분되지 않아요 ›"
                else -> "신호가 20회 넘게 나온 지표가 아직 없어요 · 과거 봉을 더 불러오면 채점돼요 ›"
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (rec != null) palette.accent else palette.textSecondary,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenBriefingRoom() }
                    .padding(vertical = 6.dp)
                    .testTag("backtest_banner")
            )
        }
        if (isLoadingOlder || endOffsetF >= 1f) {
            Text(
                text = if (isLoadingOlder) "과거 차트 불러오는 중…" else
                    "${FormatUtils.formatCandleTime(visibleCandles.first().timestampMs, Timeframe.W1)} ~ ${FormatUtils.formatCandleTime(visibleCandles.last().timestampMs, Timeframe.W1)} · 최신으로 ›",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                modifier = Modifier
                    .clickable { endOffsetF = 0f }
                    .padding(vertical = 2.dp)
            )
        }

        // Main Chart Canvas Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(268.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading && candles.isEmpty() -> {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
                candles.isEmpty() -> {
                    Text(
                        text = "차트 데이터를 불러오는 중입니다…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
                else -> {
                    CandleAndLineCanvas(
                        visibleCandles = visibleCandles,
                        visibleMa7 = vis.ma7,
                        visibleMa25 = vis.ma25,
                        visibleMa99 = vis.ma99,
                        visibleBb = vis.bb,
                        priceStructure = visibleStructure,
                        exchange = exchange,
                        timeframe = timeframe,
                        chartMode = chartMode,
                        showMa = showMa,
                        showBollinger = showBollinger,
                        showVolume = showVolume,
                        showSupportResistance = showSupportResistance,
                        showTrendlines = showTrendlines,
                        selectedVisibleIndex = selectedVisibleIdx,
                        onSelectVisibleIndex = { visIdx ->
                            selectedCandleIndex = if (visIdx == null) null else offsetFromFull + visIdx
                        },
                        onZoom = { z -> spanF = (spanF / z).coerceIn(MIN_SPAN, candles.size.toFloat().coerceAtLeast(MIN_SPAN)) },
                        onPan = { dc -> endOffsetF = (endOffsetF + dc).coerceIn(0f, (candles.size - spanF).coerceAtLeast(0f)) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Sub-Chart Oscillators (synchronized with main chart crosshair)
        if (candles.isNotEmpty()) {
            if (showRsi) {
                RsiSubChart(
                    visibleRsi = vis.rsi,
                    selectedVisibleIndex = selectedVisibleIdx
                )
            }
            if (showMacd) {
                MacdSubChart(
                    visibleMacd = vis.macd,
                    selectedVisibleIndex = selectedVisibleIdx
                )
            }
            if (showStochastic) {
                StochasticSubChart(
                    visibleStoch = vis.stoch,
                    selectedVisibleIndex = selectedVisibleIdx
                )
            }
        }
    }
}

@Composable
internal fun PriceStructureSummaryStrip(
    timeframe: Timeframe,
    structure: PriceStructureData,
    exchange: ExchangeSource,
    showSupportResistance: Boolean,
    showTrendlines: Boolean,
    candleCount: Int? = null
) {
    val palette = LocalMacPalette.current
    // 폰 폭에서 잘리지 않게 줄을 바꿔 모두 보여 준다(예전엔 옆으로 밀어야 S1 이 보였다)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(palette.elevatedSurface)
                .padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (candleCount != null) "${timeframe.shortLabel} ${candleCount}봉 기준" else "${timeframe.shortLabel} 기준",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary
            )
        }

        if (showSupportResistance) {
            structure.resistanceLevels.forEachIndexed { idx, level ->
                StructureLevelChip(
                    tag = "저항 R${idx + 1}",
                    price = FormatUtils.formatPrice(level.price, exchange),
                    color = palette.bearColor
                )
            }
            structure.supportLevels.forEachIndexed { idx, level ->
                StructureLevelChip(
                    tag = "지지 S${idx + 1}",
                    price = FormatUtils.formatPrice(level.price, exchange),
                    color = palette.bullColor
                )
            }
        }

        if (showTrendlines) {
            structure.uptrendLine?.let { up ->
                StructureLevelChip(
                    tag = "상승추세",
                    price = FormatUtils.formatPrice(up.projectedEndPrice, exchange),
                    color = palette.bullColor
                )
            }
            structure.downtrendLine?.let { down ->
                StructureLevelChip(
                    tag = "하락추세",
                    price = FormatUtils.formatPrice(down.projectedEndPrice, exchange),
                    color = palette.bearColor
                )
            }
        }
    }
}

@Composable
private fun StructureLevelChip(
    tag: String,
    price: String,
    color: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.11f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = price,
            style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = color
        )
    }
}

@Composable
internal fun SignalSummaryBadge(
    signal: IndicatorSignal,
    onClick: () -> Unit
) {
    val palette = LocalMacPalette.current
    val badgeColor = when (signal) {
        IndicatorSignal.STRONG_BUY, IndicatorSignal.OVERSOLD -> palette.bullColor
        IndicatorSignal.STRONG_SELL, IndicatorSignal.OVERBOUGHT -> palette.bearColor
        IndicatorSignal.NEUTRAL -> palette.textSecondary
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(badgeColor.copy(alpha = 0.14f))
            .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag("chart_briefing_badge"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "지표: ${signal.label} · 브리핑 ▸",
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp,
            color = badgeColor,
            maxLines = 1
        )
    }
}

@Composable
internal fun OverlayLegendRow(
    indicators: TechnicalIndicatorData,
    exchange: ExchangeSource,
    showMa: Boolean,
    showBollinger: Boolean
) {
    val palette = LocalMacPalette.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showMa) {
            indicators.ma7.lastOrNull()?.let {
                OverlayLegendItem("MA7", FormatUtils.formatPrice(it, exchange), palette.ma7Color)
            }
            indicators.ma25.lastOrNull()?.let {
                OverlayLegendItem("MA25", FormatUtils.formatPrice(it, exchange), palette.ma25Color)
            }
            indicators.ma99.lastOrNull()?.let {
                OverlayLegendItem("MA99", FormatUtils.formatPrice(it, exchange), palette.accent)
            }
        }
        if (showBollinger) {
            indicators.bollinger.lastOrNull()?.let { bb ->
                OverlayLegendItem("BB상", FormatUtils.formatPrice(bb.upper, exchange), palette.accent)
                OverlayLegendItem("BB하", FormatUtils.formatPrice(bb.lower, exchange), palette.accent)
            }
        }
        if (!showMa && !showBollinger) {
            Text(
                text = "차트를 터치·드래그하면 시세와 보조지표를 함께 확인할 수 있습니다",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = palette.textTertiary
            )
        }
    }
}

@Composable
private fun OverlayLegendItem(label: String, value: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(
            text = "$label $value",
            style = NumericPriceStyle.copy(fontSize = 10.sp),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
internal fun ChartTypeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) palette.windowSurface else Color.Transparent)
            .then(
                if (selected) Modifier.border(0.5.dp, palette.border, RoundedCornerShape(7.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) palette.accent else palette.textSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
internal fun IndicatorChip(
    label: String,
    active: Boolean,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) dotColor.copy(alpha = 0.14f) else palette.elevatedSurface)
            .border(
                1.dp,
                if (active) dotColor.copy(alpha = 0.45f) else palette.border,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (active) dotColor else palette.textTertiary)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp,
            color = if (active) palette.textPrimary else palette.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
internal fun CrosshairHudBar(
    candle: Candle,
    exchange: ExchangeSource,
    timeframe: Timeframe
) {
    val palette = LocalMacPalette.current
    val isUp = candle.close >= candle.open
    val changePct = if (candle.open > 0.0) ((candle.close - candle.open) / candle.open) * 100.0 else 0.0
    val deltaColor = if (isUp) palette.bullColor else palette.bearColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.elevatedSurface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = FormatUtils.formatCandleTime(candle.timestampMs, timeframe),
            style = NumericPriceStyle.copy(fontSize = 11.sp),
            color = palette.textPrimary
        )
        HudStat("시", FormatUtils.formatPrice(candle.open, exchange), palette.textSecondary)
        HudStat("고", FormatUtils.formatPrice(candle.high, exchange), palette.bullColor)
        HudStat("저", FormatUtils.formatPrice(candle.low, exchange), palette.bearColor)
        HudStat("종", FormatUtils.formatPrice(candle.close, exchange), deltaColor)
        Text(
            text = FormatUtils.formatSignedPercentValue(changePct),
            style = NumericPriceStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = deltaColor
        )
        HudStat("량", FormatUtils.formatCoinAmount(candle.volume), palette.textTertiary)
    }
}

@Composable
private fun HudStat(label: String, value: String, valueColor: Color) {
    val palette = LocalMacPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = palette.textTertiary
        )
        Text(
            text = value,
            style = NumericPriceStyle.copy(fontSize = 11.sp),
            color = valueColor
        )
    }
}

@Composable
internal fun CandleAndLineCanvas(
    visibleCandles: List<Candle>,
    visibleMa7: List<Double?>,
    visibleMa25: List<Double?>,
    visibleMa99: List<Double?>,
    visibleBb: List<BollingerPoint?>,
    priceStructure: PriceStructureData,
    exchange: ExchangeSource,
    timeframe: Timeframe,
    chartMode: ChartMode,
    showMa: Boolean,
    showBollinger: Boolean,
    showVolume: Boolean,
    showSupportResistance: Boolean,
    showTrendlines: Boolean,
    selectedVisibleIndex: Int?,
    onSelectVisibleIndex: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    onZoom: ((Float) -> Unit)? = null,
    onPan: ((Float) -> Unit)? = null
) {
    val panCb by rememberUpdatedState(onPan)
    val selectCb by rememberUpdatedState(onSelectVisibleIndex)
    val visibleCountState by rememberUpdatedState(visibleCandles.size)
    val selectedIdxState by rememberUpdatedState(selectedVisibleIndex)
    val palette = LocalMacPalette.current
    val textMeasurer = rememberTextMeasurer()
    val zoomCb by rememberUpdatedState(onZoom)

    val minLow = remember(
        visibleCandles, visibleMa7, visibleMa25, visibleMa99, visibleBb,
        priceStructure, showMa, showBollinger, showSupportResistance, showTrendlines
    ) {
        var low = visibleCandles.minOf { it.low }
        if (showMa) {
            visibleMa7.filterNotNull().minOrNull()?.let { low = minOf(low, it) }
            visibleMa25.filterNotNull().minOrNull()?.let { low = minOf(low, it) }
            visibleMa99.filterNotNull().minOrNull()?.let { low = minOf(low, it) }
        }
        if (showBollinger) {
            visibleBb.filterNotNull().minOfOrNull { it.lower }?.let { low = minOf(low, it) }
        }
        if (showSupportResistance) {
            priceStructure.supportLevels.minOfOrNull { it.price }?.let { low = minOf(low, it) }
        }
        if (showTrendlines) {
            priceStructure.uptrendLine?.let {
                if (it.projectedEndPrice > low * 0.85) low = minOf(low, it.projectedEndPrice)
            }
        }
        low
    }
    val maxHigh = remember(
        visibleCandles, visibleMa7, visibleMa25, visibleMa99, visibleBb,
        priceStructure, showMa, showBollinger, showSupportResistance, showTrendlines
    ) {
        var high = visibleCandles.maxOf { it.high }
        if (showMa) {
            visibleMa7.filterNotNull().maxOrNull()?.let { high = maxOf(high, it) }
            visibleMa25.filterNotNull().maxOrNull()?.let { high = maxOf(high, it) }
            visibleMa99.filterNotNull().maxOrNull()?.let { high = maxOf(high, it) }
        }
        if (showBollinger) {
            visibleBb.filterNotNull().maxOfOrNull { it.upper }?.let { high = maxOf(high, it) }
        }
        if (showSupportResistance) {
            priceStructure.resistanceLevels.maxOfOrNull { it.price }?.let { high = maxOf(high, it) }
        }
        if (showTrendlines) {
            priceStructure.downtrendLine?.let {
                if (it.projectedEndPrice < high * 1.15) high = maxOf(high, it.projectedEndPrice)
            }
        }
        high
    }
    val maxVol = remember(visibleCandles) {
        visibleCandles.maxOfOrNull { it.volume }?.coerceAtLeast(1e-9) ?: 1.0
    }

    val priceSpan = (maxHigh - minLow).takeIf { it > 0.0 } ?: (maxHigh * 0.01).coerceAtLeast(1e-6)
    val paddedMin = minLow - priceSpan * 0.07
    val paddedMax = maxHigh + priceSpan * 0.07
    val paddedRange = (paddedMax - paddedMin).coerceAtLeast(1e-9)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    // 두 손가락 벌리기 = 확대(봉 수 줄임), 오므리기 = 축소(봉 수 늘림)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2) {
                                    val z = event.calculateZoom()
                                    if (z != 1f) zoomCb?.invoke(z)
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    // 제스처 감지기는 한 번만 만든다. 예전엔 체결이 들어와 봉이 바뀔 때마다(초당 수십 번)
                    // 감지기가 새로 시작돼 길게 눌러 보던 십자선·밀기가 중간에 끊겼다.
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { tap ->
                                val count = visibleCountState
                                val idx = ((tap.x / size.width.toFloat()) * count)
                                    .toInt()
                                    .coerceIn(0, (count - 1).coerceAtLeast(0))
                                selectCb(if (selectedIdxState == idx) null else idx)
                            }
                        )
                    }
                    // 한 손가락 옆으로 밀기 = 과거/최신으로 이동 (오른쪽으로 밀면 과거)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dx ->
                            val cb = panCb ?: return@detectHorizontalDragGestures
                            change.consume()
                            cb(dx * visibleCountState / size.width.toFloat())
                        }
                    }
                    // 길게 누른 채 움직이기 = 십자선으로 봉 값 보기
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start ->
                                val count = visibleCountState
                                val idx = ((start.x / size.width.toFloat()) * count)
                                    .toInt()
                                    .coerceIn(0, (count - 1).coerceAtLeast(0))
                                selectCb(idx)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val count = visibleCountState
                                val idx = ((change.position.x / size.width.toFloat()) * count)
                                    .toInt()
                                    .coerceIn(0, (count - 1).coerceAtLeast(0))
                                selectCb(idx)
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val priceZoneH = if (showVolume) h * 0.77f else h * 0.96f
                    val volTop = h * 0.81f
                    val volHeight = (h - volTop).coerceAtLeast(1f)

                    fun priceToY(p: Double): Float {
                        val norm = ((p - paddedMin) / paddedRange).toFloat().coerceIn(0f, 1f)
                        return priceZoneH - (norm * (priceZoneH - 8.dp.toPx()))
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    for (step in 0..3) {
                        val ratio = step / 3f
                        val y = 8.dp.toPx() + ratio * (priceZoneH - 8.dp.toPx())
                        drawLine(
                            color = palette.divider,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    val count = visibleCandles.size
                    val slotW = w / count.coerceAtLeast(1)

                    // Bollinger Bands Envelope
                    if (showBollinger) {
                        val upperPath = Path()
                        val middlePath = Path()
                        val lowerPath = Path()
                        val bandFill = Path()
                        val lowerPoints = mutableListOf<Offset>()
                        var started = false

                        visibleBb.forEachIndexed { idx, bb ->
                            if (bb != null) {
                                val x = idx * slotW + slotW / 2f
                                val yU = priceToY(bb.upper)
                                val yM = priceToY(bb.middle)
                                val yL = priceToY(bb.lower)
                                if (!started) {
                                    upperPath.moveTo(x, yU)
                                    middlePath.moveTo(x, yM)
                                    lowerPath.moveTo(x, yL)
                                    bandFill.moveTo(x, yU)
                                    started = true
                                } else {
                                    upperPath.lineTo(x, yU)
                                    middlePath.lineTo(x, yM)
                                    lowerPath.lineTo(x, yL)
                                    bandFill.lineTo(x, yU)
                                }
                                lowerPoints.add(Offset(x, yL))
                            }
                        }

                        if (started && lowerPoints.isNotEmpty()) {
                            for (p in lowerPoints.asReversed()) {
                                bandFill.lineTo(p.x, p.y)
                            }
                            bandFill.close()
                            drawPath(bandFill, color = palette.accent.copy(alpha = 0.08f))
                            drawPath(upperPath, color = palette.accent.copy(alpha = 0.65f), style = Stroke(1.1.dp.toPx()))
                            drawPath(
                                middlePath,
                                color = palette.accent.copy(alpha = 0.5f),
                                style = Stroke(1.dp.toPx(), pathEffect = dashEffect)
                            )
                            drawPath(lowerPath, color = palette.accent.copy(alpha = 0.65f), style = Stroke(1.1.dp.toPx()))
                        }
                    }

                    // Support & Resistance Lines
                    if (showSupportResistance) {
                        val srDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        priceStructure.resistanceLevels.forEachIndexed { idx, level ->
                            val y = priceToY(level.price)
                            val lineColor = palette.bearColor.copy(alpha = if (idx == 0) 0.85f else 0.50f)
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = if (idx == 0) 1.4.dp.toPx() else 1.1.dp.toPx(),
                                pathEffect = if (idx == 0) null else srDash
                            )
                            level.anchorIndices.forEach { anchorIdx ->
                                if (anchorIdx in visibleCandles.indices) {
                                    val ax = anchorIdx * slotW + slotW / 2f
                                    drawCircle(
                                        color = palette.bearColor,
                                        radius = 2.6.dp.toPx(),
                                        center = Offset(ax, y)
                                    )
                                }
                            }
                            val labelResult = textMeasurer.measure(
                                text = "R${idx + 1} ${FormatUtils.formatAxisPrice(level.price, exchange)}",
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            val padX = 4.dp.toPx()
                            val padY = 2.dp.toPx()
                            val boxW = labelResult.size.width + padX * 2
                            val boxH = labelResult.size.height + padY * 2
                            val tagY = (y - boxH / 2f).coerceIn(2.dp.toPx(), priceZoneH - boxH - 2.dp.toPx())
                            drawRoundRect(
                                color = palette.bearColor.copy(alpha = 0.88f),
                                topLeft = Offset(4.dp.toPx(), tagY),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawText(
                                textLayoutResult = labelResult,
                                topLeft = Offset(4.dp.toPx() + padX, tagY + padY)
                            )
                        }

                        priceStructure.supportLevels.forEachIndexed { idx, level ->
                            val y = priceToY(level.price)
                            val lineColor = palette.bullColor.copy(alpha = if (idx == 0) 0.85f else 0.50f)
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = if (idx == 0) 1.4.dp.toPx() else 1.1.dp.toPx(),
                                pathEffect = if (idx == 0) null else srDash
                            )
                            level.anchorIndices.forEach { anchorIdx ->
                                if (anchorIdx in visibleCandles.indices) {
                                    val ax = anchorIdx * slotW + slotW / 2f
                                    drawCircle(
                                        color = palette.bullColor,
                                        radius = 2.6.dp.toPx(),
                                        center = Offset(ax, y)
                                    )
                                }
                            }
                            val labelResult = textMeasurer.measure(
                                text = "S${idx + 1} ${FormatUtils.formatAxisPrice(level.price, exchange)}",
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            val padX = 4.dp.toPx()
                            val padY = 2.dp.toPx()
                            val boxW = labelResult.size.width + padX * 2
                            val boxH = labelResult.size.height + padY * 2
                            val tagY = (y - boxH / 2f).coerceIn(2.dp.toPx(), priceZoneH - boxH - 2.dp.toPx())
                            drawRoundRect(
                                color = palette.bullColor.copy(alpha = 0.88f),
                                topLeft = Offset(4.dp.toPx(), tagY),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawText(
                                textLayoutResult = labelResult,
                                topLeft = Offset(4.dp.toPx() + padX, tagY + padY)
                            )
                        }
                    }

                    // Volume bars
                    if (showVolume) {
                        val barW = (slotW * 0.62f).coerceAtLeast(1.5.dp.toPx())
                        visibleCandles.forEachIndexed { idx, c ->
                            val barH = ((c.volume / maxVol).toFloat().coerceIn(0f, 1f)) * volHeight
                            val x = idx * slotW + (slotW - barW) / 2f
                            val isBull = c.close >= c.open
                            val volColor = (if (isBull) palette.bullColor else palette.bearColor).copy(alpha = 0.28f)
                            drawRect(
                                color = volColor,
                                topLeft = Offset(x, h - barH),
                                size = Size(barW, barH)
                            )
                        }
                    }

                    // Candlesticks or Area Line
                    if (chartMode == ChartMode.CANDLE) {
                        val bodyW = (slotW * 0.62f).coerceIn(2.dp.toPx(), 12.dp.toPx())
                        val wickW = 1.3.dp.toPx()
                        visibleCandles.forEachIndexed { idx, c ->
                            val centerX = idx * slotW + slotW / 2f
                            val isBull = c.close >= c.open
                            val color = if (isBull) palette.bullColor else palette.bearColor
                            val yHigh = priceToY(c.high)
                            val yLow = priceToY(c.low)
                            val yOpen = priceToY(c.open)
                            val yClose = priceToY(c.close)

                            drawLine(color, Offset(centerX, yHigh), Offset(centerX, yLow), wickW)
                            val top = minOf(yOpen, yClose)
                            val bodyH = abs(yClose - yOpen).coerceAtLeast(1.5.dp.toPx())
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(centerX - bodyW / 2f, top),
                                size = Size(bodyW, bodyH),
                                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                            )
                        }
                    } else {
                        val linePath = Path()
                        val areaPath = Path()
                        visibleCandles.forEachIndexed { idx, c ->
                            val x = idx * slotW + slotW / 2f
                            val y = priceToY(c.close)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, priceZoneH)
                                areaPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                areaPath.lineTo(x, y)
                            }
                        }
                        val lastX = (count - 1) * slotW + slotW / 2f
                        areaPath.lineTo(lastX, priceZoneH)
                        areaPath.close()

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(palette.accent.copy(alpha = 0.28f), Color.Transparent),
                                startY = 0f,
                                endY = priceZoneH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = palette.accent,
                            style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Moving Averages (MA7 / MA25 / MA99)
                    if (showMa) {
                        drawMaPath(visibleMa7, slotW, ::priceToY, palette.ma7Color, 1.3.dp.toPx())
                        drawMaPath(visibleMa25, slotW, ::priceToY, palette.ma25Color, 1.3.dp.toPx())
                        drawMaPath(visibleMa99, slotW, ::priceToY, palette.accent.copy(alpha = 0.85f), 1.3.dp.toPx())
                    }

                    // Trendlines (Uptrend Support & Downtrend Resistance)
                    if (showTrendlines) {
                        priceStructure.uptrendLine?.let { trend ->
                            drawTrendlineSegment(
                                trend = trend,
                                slotW = slotW,
                                priceToY = ::priceToY,
                                color = palette.bullColor,
                                projDash = PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f)
                            )
                        }
                        priceStructure.downtrendLine?.let { trend ->
                            drawTrendlineSegment(
                                trend = trend,
                                slotW = slotW,
                                priceToY = ::priceToY,
                                color = palette.bearColor,
                                projDash = PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f)
                            )
                        }
                    }

                    // Live Current Price Line
                    visibleCandles.lastOrNull()?.close?.let { lastClose ->
                        val lastY = priceToY(lastClose)
                        drawLine(
                            color = palette.accent.copy(alpha = 0.7f),
                            start = Offset(0f, lastY),
                            end = Offset(w, lastY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        )
                    }

                    // Crosshair Selection
                    if (selectedVisibleIndex != null && selectedVisibleIndex in visibleCandles.indices) {
                        val c = visibleCandles[selectedVisibleIndex]
                        val cx = selectedVisibleIndex * slotW + slotW / 2f
                        val cy = priceToY(c.close)
                        drawLine(palette.textSecondary.copy(alpha = 0.65f), Offset(cx, 0f), Offset(cx, h), 1.dp.toPx())
                        drawLine(palette.textSecondary.copy(alpha = 0.65f), Offset(0f, cy), Offset(w, cy), 1.dp.toPx())
                        drawCircle(palette.accent, 5.dp.toPx(), Offset(cx, cy))
                        drawCircle(palette.windowSurface, 2.5.dp.toPx(), Offset(cx, cy))
                    }
                }
            }

            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxSize()
                    .padding(start = 6.dp, top = 2.dp, bottom = if (showVolume) 52.dp else 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                for (step in 0..3) {
                    val priceLevel = paddedMax - (paddedRange * (step / 3f))
                    Text(
                        text = FormatUtils.formatAxisPrice(priceLevel, exchange),
                        style = NumericPriceStyle.copy(fontSize = 10.sp),
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        if (visibleCandles.size >= 4) {
            val indices = listOf(
                0,
                (visibleCandles.size * 0.33).roundToInt(),
                (visibleCandles.size * 0.66).roundToInt(),
                visibleCandles.lastIndex
            ).distinct()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 68.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                indices.forEach { idx ->
                    Text(
                        text = FormatUtils.formatCandleTime(visibleCandles[idx].timestampMs, timeframe),
                        style = NumericPriceStyle.copy(fontSize = 10.sp),
                        color = palette.textTertiary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTrendlineSegment(
    trend: TrendlineSegment,
    slotW: Float,
    priceToY: (Double) -> Float,
    color: Color,
    projDash: PathEffect
) {
    val x1 = trend.anchor1Index * slotW + slotW / 2f
    val y1 = priceToY(trend.anchor1Price)
    val x2 = trend.anchor2Index * slotW + slotW / 2f
    val y2 = priceToY(trend.anchor2Price)
    val xEnd = trend.projectedEndIndex * slotW + slotW / 2f
    val yEnd = priceToY(trend.projectedEndPrice)

    // Solid line between pivot anchors
    drawLine(
        color = color,
        start = Offset(x1, y1),
        end = Offset(x2, y2),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Projected dashed extension to current bar
    if (trend.projectedEndIndex > trend.anchor2Index) {
        drawLine(
            color = color.copy(alpha = 0.78f),
            start = Offset(x2, y2),
            end = Offset(xEnd, yEnd),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = projDash
        )
    }
    // Pivot anchor markers
    drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(x1, y1))
    drawCircle(color = Color.White, radius = 1.5.dp.toPx(), center = Offset(x1, y1))
    drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(x2, y2))
    drawCircle(color = Color.White, radius = 1.5.dp.toPx(), center = Offset(x2, y2))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMaPath(
    values: List<Double?>,
    slotW: Float,
    priceToY: (Double) -> Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    var started = false
    values.forEachIndexed { idx, v ->
        if (v != null) {
            val x = idx * slotW + slotW / 2f
            val y = priceToY(v)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
    }
    if (started) {
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

internal const val MIN_SPAN = 20f

/** 전체 봉 수, 보이는 봉 수, 오른쪽에서 밀어낸 봉 수 → 보이는 구간 [first, last]. */
internal fun chartWindow(total: Int, span: Float, endOffset: Float): IntRange {
    if (total <= 0) return 0..-1
    val s = span.roundToInt().coerceIn(1, total)
    val off = endOffset.roundToInt().coerceIn(0, total - s)
    val start = total - s - off
    return start until start + s
}

/** 화면에 보이는 구간의 지표값(복사 없이 원본 목록의 일부를 가리킨다). */
internal class VisibleIndicators(
    val ma7: List<Double?>,
    val ma25: List<Double?>,
    val ma99: List<Double?>,
    val bb: List<BollingerPoint?>,
    val rsi: List<Double?>,
    val macd: List<MacdPoint?>,
    val stoch: List<StochasticPoint?>
)

private fun <T> List<T>.window(from: Int, count: Int): List<T> {
    if (isEmpty() || count <= 0) return emptyList()
    val start = from.coerceIn(0, size)
    val end = (start + count).coerceAtMost(size)
    return subList(start, end)
}

@Composable
internal fun rememberVisibleIndicators(
    indicators: TechnicalIndicatorData,
    from: Int,
    count: Int
): VisibleIndicators = remember(indicators, from, count) {
    VisibleIndicators(
        ma7 = indicators.ma7.window(from, count),
        ma25 = indicators.ma25.window(from, count),
        ma99 = indicators.ma99.window(from, count),
        bb = indicators.bollinger.window(from, count),
        rsi = indicators.rsi14.window(from, count),
        macd = indicators.macd.window(from, count),
        stoch = indicators.stochastic.window(from, count)
    )
}
