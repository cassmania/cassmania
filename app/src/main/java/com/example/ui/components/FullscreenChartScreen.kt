package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Candle
import com.example.data.model.ChartMode
import com.example.data.model.CoinDefinition
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.Timeframe
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils
import com.example.util.TechnicalIndicatorData
import com.example.util.TechnicalIndicators
import kotlin.math.roundToInt

@Composable
fun FullscreenChartScreen(
    coin: CoinDefinition,
    ticker: CoinTicker?,
    exchange: ExchangeSource,
    timeframe: Timeframe,
    chartMode: ChartMode,
    candles: List<Candle>,
    indicators: TechnicalIndicatorData,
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
    onOpenSearch: () -> Unit,
    onOpenBriefingRoom: () -> Unit,
    onClose: () -> Unit,
    isLoadingOlder: Boolean = false,
    onLoadOlder: () -> Unit = {}
) {
    val palette = LocalMacPalette.current
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var candleSpanF by remember { mutableFloatStateOf(110f) }
    val candleSpan = candleSpanF.roundToInt()
    var selectedCandleIndex by remember(candles.size, timeframe, exchange, candleSpan) {
        mutableStateOf<Int?>(null)
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val handleClose = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onClose()
    }

    BackHandler(onBack = handleClose)

    var endOffsetF by remember(timeframe, exchange, candles.isEmpty()) { mutableFloatStateOf(0f) }
    val win = chartWindow(candles.size, candleSpanF, endOffsetF)
    val visibleCandles = remember(candles, win) { candles.subList(win.first, win.last + 1) }
    val offsetFromFull = win.first
    LaunchedEffect(win.first < 10, candles.size) { if (win.first < 10 && candles.isNotEmpty()) onLoadOlder() }
    val inspectedIndex = selectedCandleIndex?.coerceIn(0, (candles.size - 1).coerceAtLeast(0))
    val selectedVisibleIdx = if (inspectedIndex != null && inspectedIndex >= offsetFromFull) {
        inspectedIndex - offsetFromFull
    } else null

    val dynamicStructure = remember(visibleCandles) {
        TechnicalIndicators.analyzePriceStructure(visibleCandles)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = palette.windowBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // macOS Wide Fullscreen Chart Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MacTrafficLights()
                    CoinBadge(coin = coin, sizeDp = 28)
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${coin.symbol}/${exchange.quoteCurrency}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val price = ticker?.price ?: candles.lastOrNull()?.close ?: 0.0
                            if (price > 0.0) {
                                Text(
                                    text = FormatUtils.formatPrice(price, exchange),
                                    style = NumericPriceStyle.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                            }
                            if (ticker != null && ticker.price > 0.0) {
                                val isUp = ticker.change24hRate >= 0.0
                                val rateColor = if (isUp) palette.bullColor else palette.bearColor
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(rateColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = FormatUtils.formatPercent(ticker.change24hRate),
                                        style = NumericPriceStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = rateColor
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fullscreen_chart_search")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "전체 코인 검색",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenBriefingRoom,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fullscreen_chart_briefing")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoGraph,
                            contentDescription = "지표 브리핑 룸",
                            tint = palette.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = !isLandscapeLocked
                            isLandscapeLocked = next
                            activity?.requestedOrientation = if (next) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fullscreen_chart_rotate")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = if (isLandscapeLocked) "기본 화면으로" else "가로 넓게 보기",
                            tint = if (isLandscapeLocked) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = handleClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_fullscreen_chart")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloseFullscreen,
                            contentDescription = "전체화면 닫기",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            // Controls Strip: Timeframes + Candle Span (60 / 110 / 150) + Indicator Chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MacSegmentedControl(
                        items = Timeframe.entries,
                    neon = true,
                        selectedItem = timeframe,
                        labelProvider = { it.labelFor(exchange) },
                        onItemSelected = onSelectTimeframe,
                        tagPrefix = "fs_tf",
                        itemPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                    )

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.elevatedSurface)
                            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(60, 110, 150).forEach { span ->
                            val active = candleSpan == span
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) palette.windowSurface else palette.elevatedSurface)
                                    .clickable { candleSpanF = span.toFloat() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("fs_span_$span")
                            ) {
                                Text(
                                    text = "${span}봉",
                                    style = NumericPriceStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) palette.accent else palette.textSecondary
                                )
                            }
                        }
                    }
                }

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
                            modifier = Modifier.testTag("fs_mode_candle")
                        )
                        ChartTypeChip(
                            selected = chartMode == ChartMode.LINE,
                            icon = Icons.Rounded.ShowChart,
                            label = stringResource(R.string.chart_line),
                            onClick = { onSelectChartMode(ChartMode.LINE) },
                            modifier = Modifier.testTag("fs_mode_line")
                        )
                    }

                    if (candles.isNotEmpty()) {
                        SignalSummaryBadge(
                            signal = indicators.summarySignal,
                            onClick = onOpenBriefingRoom
                        )
                    }

                    IndicatorChip("지지·저항", showSupportResistance, palette.bullColor, onToggleSupportResistance)
                    IndicatorChip("추세선", showTrendlines, palette.amber, onToggleTrendlines)
                    IndicatorChip("MA 7·25·99", showMa, palette.ma7Color, onToggleMa)
                    IndicatorChip("볼린저밴드", showBollinger, palette.accent, onToggleBollinger)
                    IndicatorChip(stringResource(R.string.indicator_volume), showVolume, palette.bullColor, onToggleVolume)
                    IndicatorChip("RSI(14)", showRsi, palette.ma25Color, onToggleRsi)
                    IndicatorChip("MACD", showMacd, palette.accent, onToggleMacd)
                    IndicatorChip("스토캐스틱", showStochastic, palette.ma7Color, onToggleStochastic)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            // Fullscreen Main Workspace (expands to fill full width & height)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val availableHeight = maxHeight
                val activeOscCount = (if (showRsi) 1 else 0) +
                    (if (showMacd) 1 else 0) +
                    (if (showStochastic) 1 else 0)
                val needsScroll = availableHeight < 560.dp && activeOscCount >= 1

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val mainChartModifier = if (needsScroll) {
                        Modifier
                            .fillMaxWidth()
                            .height(maxOf(230.dp, availableHeight * 0.72f))
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }
                    if (candles.isNotEmpty() && (showSupportResistance || showTrendlines)) {
                        PriceStructureSummaryStrip(
                            timeframe = timeframe,
                            structure = dynamicStructure,
                            exchange = exchange,
                            showSupportResistance = showSupportResistance,
                            showTrendlines = showTrendlines
                        )
                    }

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

                    Box(
                        modifier = mainChartModifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.windowSurface)
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoading && candles.isEmpty() -> {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(32.dp)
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
                                    visibleMa7 = indicators.ma7.drop(offsetFromFull).take(visibleCandles.size),
                                    visibleMa25 = indicators.ma25.drop(offsetFromFull).take(visibleCandles.size),
                                    visibleMa99 = indicators.ma99.drop(offsetFromFull).take(visibleCandles.size),
                                    visibleBb = indicators.bollinger.drop(offsetFromFull).take(visibleCandles.size),
                                    priceStructure = dynamicStructure,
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
                                    onZoom = { z -> candleSpanF = (candleSpanF / z).coerceIn(MIN_SPAN, candles.size.toFloat().coerceAtLeast(MIN_SPAN)) },
                                    onPan = { dc -> endOffsetF = (endOffsetF + dc).coerceIn(0f, (candles.size - candleSpanF).coerceAtLeast(0f)) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    if (candles.isNotEmpty() && (showRsi || showMacd || showStochastic)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.windowSurface)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            if (showRsi) {
                                RsiSubChart(
                                    visibleRsi = indicators.rsi14.drop(offsetFromFull).take(visibleCandles.size),
                                    selectedVisibleIndex = selectedVisibleIdx
                                )
                            }
                            if (showMacd) {
                                MacdSubChart(
                                    visibleMacd = indicators.macd.drop(offsetFromFull).take(visibleCandles.size),
                                    selectedVisibleIndex = selectedVisibleIdx
                                )
                            }
                            if (showStochastic) {
                                StochasticSubChart(
                                    visibleStoch = indicators.stochastic.drop(offsetFromFull).take(visibleCandles.size),
                                    selectedVisibleIndex = selectedVisibleIdx
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}