package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CoinDefinition
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.InspectorTab
import com.example.data.model.SortOption
import com.example.data.model.SupportedCoins
import com.example.ui.components.CoinBadge
import com.example.ui.components.FullscreenChartScreen
import com.example.ui.components.FullscreenCoinSearchScreen
import com.example.ui.components.IndicatorBriefingRoomScreen
import com.example.ui.components.InteractiveCoinChartCard
import com.example.ui.components.MacPreferencesDialog
import com.example.ui.components.MacSegmentedControl
import com.example.ui.components.MacWindowToolbar
import com.example.ui.components.OrderBookCard
import com.example.ui.components.RecentTradesCard
import com.example.ui.components.WatchlistCoinRow
import com.example.ui.components.WatchlistSearchAndFilterBar
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils
import kotlinx.coroutines.delay

@Composable
fun CoinChartDashboardScreen(
    state: DashboardUiState,
    viewModel: CoinChartViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFullscreenSearch by remember { mutableStateOf(false) }
    var showBriefingRoom by remember { mutableStateOf(false) }
    var showFullscreenChart by remember { mutableStateOf(false) }

    val cycleSort = {
        val all = SortOption.entries
        val next = all[(all.indexOf(state.sortOption) + 1) % all.size]
        viewModel.setSortOption(next)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.windowBackground,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 840.dp
            val isMedium = maxWidth >= 600.dp && maxWidth < 840.dp
            val isCompact = maxWidth < 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                MacWindowToolbar(
                    exchange = state.exchange,
                    connectionStatus = state.connectionStatus,
                    compactMode = isCompact,
                    onSelectExchange = viewModel::selectExchange,
                    onOpenSearch = { showFullscreenSearch = true },
                    onOpenBriefingRoom = { showBriefingRoom = true },
                    onOpenFullscreenChart = { showFullscreenChart = true },
                    onRefresh = viewModel::refreshNow,
                    onOpenSettings = { showSettingsDialog = true }
                )

                if (state.errorMessage != null && state.tickers.isEmpty()) {
                    ErrorBanner(
                        message = state.errorMessage,
                        onRetry = viewModel::refreshNow
                    )
                }

                if (isWide || isMedium) {
                    // macOS Multi-Pane Split View (Sidebar + Main Workspace)
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Left Translucent Watchlist Sidebar
                        Column(
                            modifier = Modifier
                                .width(if (isWide) 290.dp else 246.dp)
                                .fillMaxHeight()
                                .background(palette.sidebarSurface)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.watchlist_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            WatchlistSearchAndFilterBar(
                                searchQuery = state.searchQuery,
                                favoritesOnly = state.favoritesOnly,
                                sortOption = state.sortOption,
                                onSearchChange = viewModel::updateSearchQuery,
                                onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                                onCycleSort = cycleSort
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            val list = state.filteredTickers
                            if (list.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_watchlist),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textTertiary
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(list, key = { it.symbol }) { ticker ->
                                        WatchlistCoinRow(
                                            ticker = ticker,
                                            exchange = state.exchange,
                                            selected = ticker.symbol == state.selectedSymbol,
                                            isFavorite = state.favoriteSymbols.contains(ticker.symbol),
                                            onSelect = { viewModel.selectSymbol(ticker.symbol) },
                                            onToggleFavorite = { viewModel.toggleFavorite(ticker.symbol) }
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(palette.divider)
                        )

                        // Main Workspace
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            HeroCoinHeaderCard(
                                coin = state.selectedCoin,
                                ticker = state.selectedTicker,
                                exchange = state.exchange,
                                isFavorite = state.favoriteSymbols.contains(state.selectedSymbol),
                                spreadPercent = state.orderBook.spreadPercent,
                                usdKrwRate = state.usdKrwRate,
                                kimchiPremiumPercent = state.kimchiPremiumPercent,
                                onToggleFavorite = { viewModel.toggleFavorite(state.selectedSymbol) }
                            )

                            InteractiveCoinChartCard(
                                candles = state.candles,
                                indicators = state.indicators,
                                exchange = state.exchange,
                                timeframe = state.timeframe,
                                chartMode = state.chartMode,
                                showMa = state.showMa,
                                showBollinger = state.showBollinger,
                                showVolume = state.showVolume,
                                showRsi = state.showRsi,
                                showMacd = state.showMacd,
                                showStochastic = state.showStochastic,
                                showSupportResistance = state.showSupportResistance,
                                showTrendlines = state.showTrendlines,
                                isLoading = state.isLoadingChart,
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onSelectChartMode = viewModel::setChartMode,
                                onToggleMa = viewModel::toggleMa,
                                onToggleBollinger = viewModel::toggleBollinger,
                                onToggleVolume = viewModel::toggleVolume,
                                onToggleRsi = viewModel::toggleRsi,
                                onToggleMacd = viewModel::toggleMacd,
                                onToggleStochastic = viewModel::toggleStochastic,
                                onToggleSupportResistance = viewModel::toggleSupportResistance,
                                onToggleTrendlines = viewModel::toggleTrendlines,
                                onOpenBriefingRoom = { showBriefingRoom = true },
                                isLoadingOlder = state.isLoadingOlder,
                                onLoadOlder = viewModel::loadOlderCandles,
                                onOpenFullscreen = { showFullscreenChart = true },
                                backtest = state.backtest
                            )

                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    OrderBookCard(
                                        orderBook = state.orderBook,
                                        exchange = state.exchange,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    RecentTradesCard(
                                        trades = state.recentTrades,
                                        exchange = state.exchange,
                                        symbol = state.selectedSymbol,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                InspectorSection(
                                    state = state,
                                    onSelectTab = viewModel::setInspectorTab,
                                    onSelectCoin = viewModel::selectSymbol,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                                    onCycleSort = cycleSort,
                                    includeMarketsTab = false
                                )
                            }
                        }
                    }
                } else {
                    // Compact Phone Layout
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickCoinDock(
                            coins = SupportedCoins.all,
                            tickers = state.tickers,
                            selectedSymbol = state.selectedSymbol,
                            exchange = state.exchange,
                            onSelectSymbol = viewModel::selectSymbol,
                            onOpenAllMarkets = { showFullscreenSearch = true }
                        )

                        HeroCoinHeaderCard(
                            coin = state.selectedCoin,
                            ticker = state.selectedTicker,
                            exchange = state.exchange,
                            isFavorite = state.favoriteSymbols.contains(state.selectedSymbol),
                            spreadPercent = state.orderBook.spreadPercent,
                            usdKrwRate = state.usdKrwRate,
                            kimchiPremiumPercent = state.kimchiPremiumPercent,
                            onToggleFavorite = { viewModel.toggleFavorite(state.selectedSymbol) }
                        )

                        InteractiveCoinChartCard(
                            candles = state.candles,
                            indicators = state.indicators,
                            exchange = state.exchange,
                            timeframe = state.timeframe,
                            chartMode = state.chartMode,
                            showMa = state.showMa,
                            showBollinger = state.showBollinger,
                            showVolume = state.showVolume,
                            showRsi = state.showRsi,
                            showMacd = state.showMacd,
                            showStochastic = state.showStochastic,
                            showSupportResistance = state.showSupportResistance,
                            showTrendlines = state.showTrendlines,
                            isLoading = state.isLoadingChart,
                            onSelectTimeframe = viewModel::selectTimeframe,
                            onSelectChartMode = viewModel::setChartMode,
                            onToggleMa = viewModel::toggleMa,
                            onToggleBollinger = viewModel::toggleBollinger,
                            onToggleVolume = viewModel::toggleVolume,
                            onToggleRsi = viewModel::toggleRsi,
                            onToggleMacd = viewModel::toggleMacd,
                            onToggleStochastic = viewModel::toggleStochastic,
                            onToggleSupportResistance = viewModel::toggleSupportResistance,
                            onToggleTrendlines = viewModel::toggleTrendlines,
                            onOpenBriefingRoom = { showBriefingRoom = true },
                            isLoadingOlder = state.isLoadingOlder,
                            onLoadOlder = viewModel::loadOlderCandles,
                            onOpenFullscreen = { showFullscreenChart = true },
                            backtest = state.backtest
                        )

                        InspectorSection(
                            state = state,
                            onSelectTab = viewModel::setInspectorTab,
                            onSelectCoin = viewModel::selectSymbol,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onSearchChange = viewModel::updateSearchQuery,
                            onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                            onCycleSort = cycleSort,
                            includeMarketsTab = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        MacPreferencesDialog(
            themeMode = state.themeMode,
            koreaColorStyle = state.koreaColorStyle,
            showMa = state.showMa,
            showBollinger = state.showBollinger,
            showVolume = state.showVolume,
            showRsi = state.showRsi,
            showMacd = state.showMacd,
            showStochastic = state.showStochastic,
            showSupportResistance = state.showSupportResistance,
            showTrendlines = state.showTrendlines,
            exchange = state.exchange,
            onSelectTheme = viewModel::setThemeMode,
            onSetKoreaColor = viewModel::setKoreaColorStyle,
            onToggleMa = viewModel::toggleMa,
            onToggleBollinger = viewModel::toggleBollinger,
            onToggleVolume = viewModel::toggleVolume,
            onToggleRsi = viewModel::toggleRsi,
            onToggleMacd = viewModel::toggleMacd,
            onToggleStochastic = viewModel::toggleStochastic,
            onToggleSupportResistance = viewModel::toggleSupportResistance,
            onToggleTrendlines = viewModel::toggleTrendlines,
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showFullscreenChart) {
        FullscreenChartScreen(
            coin = state.selectedCoin,
            ticker = state.selectedTicker,
            exchange = state.exchange,
            timeframe = state.timeframe,
            chartMode = state.chartMode,
            candles = state.candles,
            indicators = state.indicators,
            showMa = state.showMa,
            showBollinger = state.showBollinger,
            showVolume = state.showVolume,
            showRsi = state.showRsi,
            showMacd = state.showMacd,
            showStochastic = state.showStochastic,
            showSupportResistance = state.showSupportResistance,
            showTrendlines = state.showTrendlines,
            isLoading = state.isLoadingChart,
            onSelectTimeframe = viewModel::selectTimeframe,
            onSelectChartMode = viewModel::setChartMode,
            onToggleMa = viewModel::toggleMa,
            onToggleBollinger = viewModel::toggleBollinger,
            onToggleVolume = viewModel::toggleVolume,
            onToggleRsi = viewModel::toggleRsi,
            onToggleMacd = viewModel::toggleMacd,
            onToggleStochastic = viewModel::toggleStochastic,
            onToggleSupportResistance = viewModel::toggleSupportResistance,
            onToggleTrendlines = viewModel::toggleTrendlines,
            onOpenSearch = { showFullscreenSearch = true },
            onOpenBriefingRoom = { showBriefingRoom = true },
            isLoadingOlder = state.isLoadingOlder,
            onLoadOlder = viewModel::loadOlderCandles,
            onClose = { showFullscreenChart = false }
        )
    }

    if (showFullscreenSearch) {
        FullscreenCoinSearchScreen(
            exchange = state.exchange,
            selectedSymbol = state.selectedSymbol,
            tickers = state.tickers,
            marketCatalog = state.marketCatalog,
            isLoadingCatalog = state.isLoadingCatalog,
            favoriteSymbols = state.favoriteSymbols,
            onLoadCatalog = viewModel::loadMarketCatalog,
            onSelectCoin = viewModel::selectSymbolFromSearch,
            onToggleFavorite = viewModel::toggleFavorite,
            onClose = { showFullscreenSearch = false }
        )
    }

    if (showBriefingRoom) {
        IndicatorBriefingRoomScreen(
            coin = state.selectedCoin,
            exchange = state.exchange,
            timeframe = state.timeframe,
            ticker = state.selectedTicker,
            candles = state.candles,
            indicators = state.indicators,
            kimchiPremiumPercent = state.kimchiPremiumPercent,
            onSelectTimeframe = viewModel::selectTimeframe,
            onClose = { showBriefingRoom = false },
            isLoadingOlder = state.isLoadingOlder,
            historyExhausted = state.historyExhausted,
            onLoadOlder = viewModel::loadOlderCandles
        )
    }
}

@Composable
private fun QuickCoinDock(
    coins: List<CoinDefinition>,
    tickers: Map<String, CoinTicker>,
    selectedSymbol: String,
    exchange: ExchangeSource,
    onSelectSymbol: (String) -> Unit,
    onOpenAllMarkets: () -> Unit
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Spotlight / All Markets button
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(palette.windowSurface)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenAllMarkets)
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .testTag("open_watchlist_sheet"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = stringResource(R.string.all_markets_title),
                tint = palette.accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "마켓",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary
            )
        }

        coins.forEach { coin ->
            val selected = coin.symbol == selectedSymbol
            val ticker = tickers[coin.symbol]
            val rate = ticker?.change24hRate ?: 0.0
            val rateColor = if (rate >= 0.0) palette.bullColor else palette.bearColor

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.windowSurface)
                    .border(
                        1.dp,
                        if (selected) palette.accent else palette.border,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectSymbol(coin.symbol) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("quick_coin_${coin.symbol}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoinBadge(coin = coin, sizeDp = 24)
                Text(
                    text = coin.symbol,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                if (ticker != null && ticker.price > 0.0) {
                    Text(
                        text = FormatUtils.formatPercent(rate),
                        style = NumericPriceStyle.copy(fontSize = 11.sp),
                        color = rateColor
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCoinHeaderCard(
    coin: CoinDefinition,
    ticker: CoinTicker?,
    exchange: ExchangeSource,
    isFavorite: Boolean,
    spreadPercent: Double,
    usdKrwRate: Double,
    kimchiPremiumPercent: Double?,
    onToggleFavorite: () -> Unit
) {
    val palette = LocalMacPalette.current
    val price = ticker?.price ?: 0.0
    val changeRate = ticker?.change24hRate ?: 0.0
    val changePrice = ticker?.change24hPrice ?: 0.0
    val isUp = changeRate >= 0.0
    val deltaColor = if (isUp) palette.bullColor else palette.bearColor

    // Real-time flash animation on live tick
    // 예전엔 0.25초보다 자주 가격이 바뀌면 지우는 타이머가 계속 취소돼 배경색이 켜진 채 남았다.
    // 이제 가격이 바뀌면 켜고(1초에 한 번까지), 끄는 타이머는 따로 돌린다.
    var flashDir by remember { mutableStateOf(0) }
    var lastFlashAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(ticker?.price) {
        val dir = ticker?.priceDirection ?: 0
        val now = android.os.SystemClock.uptimeMillis()
        if (dir != 0 && now - lastFlashAt >= 1_000L) {
            lastFlashAt = now
            flashDir = dir
        }
    }
    LaunchedEffect(flashDir) {
        if (flashDir != 0) {
            delay(320)
            flashDir = 0
        }
    }
    val flashBg by animateColorAsState(
        targetValue = when (flashDir) {
            1 -> palette.bullColor.copy(alpha = 0.16f)
            -1 -> palette.bearColor.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "heroPriceFlash"
    )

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                CoinBadge(coin = coin, sizeDp = 42)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${coin.nameKo} (${coin.symbol})",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.elevatedSurface)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = exchange.quoteCurrency,
                                style = NumericPriceStyle.copy(fontSize = 10.sp),
                                color = palette.textSecondary
                            )
                        }
                    }
                    Text(
                        text = "${coin.nameEn} · ${exchange.displayName} 실시간 시세",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("hero_favorite_button")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) palette.amber else palette.textTertiary
                )
            }
        }

        // Price & Change Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (price > 0.0) FormatUtils.formatPrice(price, exchange) else "시세 수신 중…",
                style = NumericPriceStyle.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp
                ),
                color = palette.textPrimary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(flashBg)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag("hero_live_price")
            )

            if (price > 0.0) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(deltaColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isUp) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                        contentDescription = null,
                        tint = deltaColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${FormatUtils.formatPercent(changeRate)} (${
                            FormatUtils.formatChangeAmount(changePrice, exchange)
                        })",
                        style = NumericPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = deltaColor,
                        maxLines = 1
                    )
                }
            }
        }

        // 24시간 핵심 수치: 폰 폭에서 잘리지 않게 두 칸씩 줄을 나눠 모두 보여 준다(예전엔 옆으로 밀어야 김치 프리미엄이 보였다)
        val tiles = buildList {
            add(Triple(stringResource(R.string.stat_high_24h),
                if ((ticker?.high24h ?: 0.0) > 0.0) FormatUtils.formatPrice(ticker!!.high24h, exchange) else "—",
                palette.bullColor))
            add(Triple(stringResource(R.string.stat_low_24h),
                if ((ticker?.low24h ?: 0.0) > 0.0) FormatUtils.formatPrice(ticker!!.low24h, exchange) else "—",
                palette.bearColor))
            add(Triple(stringResource(R.string.stat_volume_24h),
                FormatUtils.formatQuoteVolume(ticker?.quoteVolume24h ?: 0.0, exchange),
                palette.textPrimary))
            if (kimchiPremiumPercent != null) {
                add(Triple(stringResource(R.string.stat_kimchi_premium),
                    FormatUtils.formatSignedPercentValue(kimchiPremiumPercent),
                    if (kimchiPremiumPercent >= 0) palette.amber else palette.accent))
            } else if (spreadPercent > 0.0) {
                add(Triple(stringResource(R.string.stat_spread), String.format("%.3f%%", spreadPercent), palette.textPrimary))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { (label, value, color) ->
                        MetricTile(label = label, value = value, valueColor = color, modifier = Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
            if (usdKrwRate > 0.0) {
                Text(
                    text = "${stringResource(R.string.stat_usd_krw)} ₩${String.format("%,.0f", usdKrwRate)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = palette.textTertiary
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.elevatedSurface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = palette.textTertiary,
            maxLines = 1
        )
        Text(
            text = value,
            style = NumericPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun InspectorSection(
    state: DashboardUiState,
    onSelectTab: (InspectorTab) -> Unit,
    onSelectCoin: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onCycleSort: () -> Unit,
    includeMarketsTab: Boolean
) {
    val palette = LocalMacPalette.current
    val tabs = if (includeMarketsTab) {
        InspectorTab.entries
    } else {
        listOf(InspectorTab.ORDER_BOOK, InspectorTab.TRADES)
    }
    val activeTab = if (!includeMarketsTab && state.inspectorTab == InspectorTab.MARKETS) {
        InspectorTab.ORDER_BOOK
    } else {
        state.inspectorTab
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MacSegmentedControl(
            items = tabs,
            selectedItem = activeTab,
            labelProvider = { tab ->
                when (tab) {
                    InspectorTab.ORDER_BOOK -> "실시간 호가"
                    InspectorTab.TRADES -> "실시간 체결"
                    InspectorTab.MARKETS -> "마켓 현황"
                }
            },
            onItemSelected = onSelectTab,
            tagPrefix = "inspector_tab",
            modifier = Modifier.fillMaxWidth(),
            itemPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            equalWidth = true
        )

        when (activeTab) {
            InspectorTab.ORDER_BOOK -> {
                OrderBookCard(
                    orderBook = state.orderBook,
                    exchange = state.exchange
                )
            }
            InspectorTab.TRADES -> {
                RecentTradesCard(
                    trades = state.recentTrades,
                    exchange = state.exchange,
                    symbol = state.selectedSymbol
                )
            }
            InspectorTab.MARKETS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.windowSurface)
                        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WatchlistSearchAndFilterBar(
                        searchQuery = state.searchQuery,
                        favoritesOnly = state.favoritesOnly,
                        sortOption = state.sortOption,
                        onSearchChange = onSearchChange,
                        onToggleFavoritesOnly = onToggleFavoritesOnly,
                        onCycleSort = onCycleSort
                    )
                    state.filteredTickers.forEach { ticker ->
                        WatchlistCoinRow(
                            ticker = ticker,
                            exchange = state.exchange,
                            selected = ticker.symbol == state.selectedSymbol,
                            isFavorite = state.favoriteSymbols.contains(ticker.symbol),
                            onSelect = { onSelectCoin(ticker.symbol) },
                            onToggleFavorite = { onToggleFavorite(ticker.symbol) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: () -> Unit
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bearColor.copy(alpha = 0.12f))
            .border(1.dp, palette.bearColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.retry_action),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
