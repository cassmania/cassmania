package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Candle
import com.example.data.model.ChartMode
import com.example.data.model.CoinTicker
import com.example.data.model.ConnectionStatus
import com.example.data.model.ExchangeSource
import com.example.data.model.InspectorTab
import com.example.data.model.MarketSearchItem
import com.example.data.model.OrderBookState
import com.example.data.model.SortOption
import com.example.data.model.SupportedCoins
import com.example.data.model.ThemeMode
import com.example.data.model.Timeframe
import com.example.data.model.TradeTick
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CryptoRepository
import com.example.data.repository.StreamEvent
import com.example.util.TechnicalIndicatorData
import com.example.util.TechnicalIndicators
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DashboardUiState(
    val exchange: ExchangeSource = ExchangeSource.BINANCE,
    val selectedSymbol: String = "BTC",
    val timeframe: Timeframe = Timeframe.D1,
    val chartMode: ChartMode = ChartMode.CANDLE,
    val showMa: Boolean = true,
    val showBollinger: Boolean = false,
    val showVolume: Boolean = true,
    val showRsi: Boolean = true,
    val showMacd: Boolean = true,
    val showStochastic: Boolean = false,
    val showSupportResistance: Boolean = true,
    val showTrendlines: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val koreaColorStyle: Boolean = true,
    val favoriteSymbols: Set<String> = setOf("BTC", "ETH", "SOL", "XRP"),
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.DEFAULT,
    val favoritesOnly: Boolean = false,
    val inspectorTab: InspectorTab = InspectorTab.ORDER_BOOK,
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val tickers: Map<String, CoinTicker> = emptyMap(),
    val marketCatalog: List<MarketSearchItem> = emptyList(),
    val isLoadingCatalog: Boolean = false,
    val candles: List<Candle> = emptyList(),
    val indicators: TechnicalIndicatorData = TechnicalIndicatorData(),
    val orderBook: OrderBookState = OrderBookState(),
    val recentTrades: List<TradeTick> = emptyList(),
    val usdKrwRate: Double = 0.0,
    val kimchiPremiumPercent: Double? = null,
    val isLoadingMarkets: Boolean = true,
    val isLoadingChart: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val historyExhausted: Boolean = false,
    val errorMessage: String? = null,
    val lastSyncTimeMs: Long = 0L
) {
    val selectedCoin get() = SupportedCoins.bySymbol(selectedSymbol)
    val selectedTicker: CoinTicker? get() = tickers[selectedSymbol]

    val filteredTickers: List<CoinTicker>
        get() {
            val baseList = SupportedCoins.all.mapNotNull { def ->
                tickers[def.symbol] ?: CoinTicker(
                    symbol = def.symbol,
                    price = 0.0,
                    change24hRate = 0.0,
                    change24hPrice = 0.0,
                    high24h = 0.0,
                    low24h = 0.0,
                    volume24h = 0.0,
                    quoteVolume24h = 0.0,
                    lastUpdatedMs = 0L
                )
            }
            val query = searchQuery.trim().lowercase()
            val filtered = baseList.filter { ticker ->
                val def = SupportedCoins.bySymbol(ticker.symbol)
                val matchesSearch = query.isEmpty() ||
                    def.symbol.lowercase().contains(query) ||
                    def.nameKo.lowercase().contains(query) ||
                    def.nameEn.lowercase().contains(query)
                val matchesFav = !favoritesOnly || favoriteSymbols.contains(ticker.symbol)
                matchesSearch && matchesFav
            }
            return when (sortOption) {
                SortOption.DEFAULT -> filtered
                SortOption.CHANGE_DESC -> filtered.sortedByDescending { it.change24hRate }
                SortOption.CHANGE_ASC -> filtered.sortedBy { it.change24hRate }
                SortOption.VOLUME_DESC -> filtered.sortedByDescending { it.quoteVolume24h }
                SortOption.PRICE_DESC -> filtered.sortedByDescending { it.price }
            }
        }
}

class CoinChartViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CryptoRepository()
    private val prefs = UserPreferencesRepository(application)

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var pollingJob: Job? = null
    private var chartJob: Job? = null

    private var latestUpbitBtcKrw: Double = 0.0
    private var latestBinanceBtcUsdt: Double = 0.0

    init {
        viewModelScope.launch {
            val initial = prefs.settingsFlow.first()
            _uiState.update {
                it.copy(
                    exchange = initial.exchange,
                    selectedSymbol = initial.selectedSymbol,
                    themeMode = initial.themeMode,
                    koreaColorStyle = initial.koreaColorStyle,
                    chartMode = initial.chartMode,
                    showMa = initial.showMa,
                    showBollinger = initial.showBollinger,
                    showVolume = initial.showVolume,
                    showRsi = initial.showRsi,
                    showMacd = initial.showMacd,
                    showStochastic = initial.showStochastic,
                    showSupportResistance = initial.showSupportResistance,
                    showTrendlines = initial.showTrendlines,
                    favoriteSymbols = initial.favoriteSymbols
                )
            }
            startMarketPipeline()
            observeSettingsUpdates()
        }
    }

    private fun observeSettingsUpdates() {
        viewModelScope.launch {
            prefs.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        themeMode = settings.themeMode,
                        koreaColorStyle = settings.koreaColorStyle,
                        chartMode = settings.chartMode,
                        showMa = settings.showMa,
                        showBollinger = settings.showBollinger,
                        showVolume = settings.showVolume,
                        showRsi = settings.showRsi,
                        showMacd = settings.showMacd,
                        showStochastic = settings.showStochastic,
                        showSupportResistance = settings.showSupportResistance,
                        showTrendlines = settings.showTrendlines,
                        favoriteSymbols = settings.favoriteSymbols
                    )
                }
            }
        }
    }

    private fun startMarketPipeline() {
        val state = _uiState.value
        loadInitialSnapshot(state.exchange, state.selectedSymbol, state.timeframe)
        connectWebSocket(state.exchange, state.selectedSymbol)
        startAuxiliaryPolling()
    }

    fun selectExchange(exchange: ExchangeSource) {
        if (_uiState.value.exchange == exchange) return
        _uiState.update {
            it.copy(
                exchange = exchange,
                tickers = emptyMap(),
                marketCatalog = emptyList(),
                candles = emptyList(),
                indicators = TechnicalIndicatorData(),
                orderBook = OrderBookState(),
                recentTrades = emptyList(),
                isLoadingMarkets = true,
                isLoadingChart = true,
                connectionStatus = ConnectionStatus.CONNECTING,
                errorMessage = null
            )
        }
        viewModelScope.launch { prefs.setExchange(exchange) }
        val s = _uiState.value
        loadInitialSnapshot(exchange, s.selectedSymbol, s.timeframe)
        connectWebSocket(exchange, s.selectedSymbol)
    }

    fun loadMarketCatalog(force: Boolean = false) {
        val current = _uiState.value
        if (!force && (current.marketCatalog.isNotEmpty() || current.isLoadingCatalog)) return
        _uiState.update { it.copy(isLoadingCatalog = true) }
        viewModelScope.launch {
            val catalog = runCatching { repository.fetchFullMarketCatalog(current.exchange) }
                .getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    marketCatalog = catalog,
                    isLoadingCatalog = false
                )
            }
        }
    }

    fun selectSymbolFromSearch(item: MarketSearchItem) {
        _uiState.update { state ->
            val updatedTickers = state.tickers.toMutableMap()
            if (!updatedTickers.containsKey(item.symbol)) {
                updatedTickers[item.symbol] = CoinTicker(
                    symbol = item.symbol,
                    price = item.price,
                    change24hRate = item.change24hRate,
                    change24hPrice = 0.0,
                    high24h = item.price,
                    low24h = item.price,
                    volume24h = 0.0,
                    quoteVolume24h = item.quoteVolume24h,
                    lastUpdatedMs = System.currentTimeMillis()
                )
            }
            state.copy(tickers = updatedTickers)
        }
        selectSymbol(item.symbol)
    }

    fun selectSymbol(symbol: String) {
        if (_uiState.value.selectedSymbol == symbol) return
        _uiState.update {
            it.copy(
                selectedSymbol = symbol,
                candles = emptyList(),
                indicators = TechnicalIndicatorData(),
                orderBook = OrderBookState(),
                recentTrades = emptyList(),
                isLoadingChart = true,
                errorMessage = null
            )
        }
        viewModelScope.launch { prefs.setSelectedSymbol(symbol) }
        val s = _uiState.value
        loadChartAndDepth(s.exchange, symbol, s.timeframe)
        connectWebSocket(s.exchange, symbol)
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (_uiState.value.timeframe == timeframe) return
        _uiState.update { it.copy(timeframe = timeframe, isLoadingChart = true) }
        val s = _uiState.value
        loadCandlesOnly(s.exchange, s.selectedSymbol, timeframe)
    }

    fun setChartMode(mode: ChartMode) {
        _uiState.update { it.copy(chartMode = mode) }
        viewModelScope.launch { prefs.setChartMode(mode) }
    }

    fun toggleMa() {
        val next = !_uiState.value.showMa
        _uiState.update { it.copy(showMa = next) }
        viewModelScope.launch { prefs.setShowMa(next) }
    }

    fun toggleBollinger() {
        val next = !_uiState.value.showBollinger
        _uiState.update { it.copy(showBollinger = next) }
        viewModelScope.launch { prefs.setShowBollinger(next) }
    }

    fun toggleVolume() {
        val next = !_uiState.value.showVolume
        _uiState.update { it.copy(showVolume = next) }
        viewModelScope.launch { prefs.setShowVolume(next) }
    }

    fun toggleRsi() {
        val next = !_uiState.value.showRsi
        _uiState.update { it.copy(showRsi = next) }
        viewModelScope.launch { prefs.setShowRsi(next) }
    }

    fun toggleMacd() {
        val next = !_uiState.value.showMacd
        _uiState.update { it.copy(showMacd = next) }
        viewModelScope.launch { prefs.setShowMacd(next) }
    }

    fun toggleStochastic() {
        val next = !_uiState.value.showStochastic
        _uiState.update { it.copy(showStochastic = next) }
        viewModelScope.launch { prefs.setShowStochastic(next) }
    }

    fun toggleSupportResistance() {
        val next = !_uiState.value.showSupportResistance
        _uiState.update { it.copy(showSupportResistance = next) }
        viewModelScope.launch { prefs.setShowSupportResistance(next) }
    }

    fun toggleTrendlines() {
        val next = !_uiState.value.showTrendlines
        _uiState.update { it.copy(showTrendlines = next) }
        viewModelScope.launch { prefs.setShowTrendlines(next) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setKoreaColorStyle(enabled: Boolean) {
        _uiState.update { it.copy(koreaColorStyle = enabled) }
        viewModelScope.launch { prefs.setKoreaColorStyle(enabled) }
    }

    fun toggleFavorite(symbol: String) {
        viewModelScope.launch { prefs.toggleFavorite(symbol) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSortOption(option: SortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun toggleFavoritesOnly() {
        _uiState.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun setInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(inspectorTab = tab) }
    }

    fun refreshNow() {
        val s = _uiState.value
        loadInitialSnapshot(s.exchange, s.selectedSymbol, s.timeframe)
        connectWebSocket(s.exchange, s.selectedSymbol)
    }

    private fun loadInitialSnapshot(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe
    ) {
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            val tickersDeferred = async { runCatching { repository.fetchAllTickers(exchange) } }
            val candlesDeferred = async { runCatching { repository.fetchCandles(exchange, symbol, timeframe) } }
            val bookDeferred = async { runCatching { repository.fetchOrderBook(exchange, symbol) } }
            val tradesDeferred = async { runCatching { repository.fetchRecentTrades(exchange, symbol) } }
            val crossDeferred = async { runCatching { repository.fetchUsdKrwRateAndBtcCross() } }

            val tickersResult = tickersDeferred.await()
            val candlesResult = candlesDeferred.await()
            val bookResult = bookDeferred.await()
            val tradesResult = tradesDeferred.await()
            val crossResult = crossDeferred.await()

            crossResult.getOrNull()?.let { (fx, cross) ->
                if (cross != null) {
                    latestUpbitBtcKrw = cross.first
                    latestBinanceBtcUsdt = cross.second
                }
                updateFxAndKimchi(fx)
            }

            _uiState.update { state ->
                val newTickers: Map<String, CoinTicker> = tickersResult.getOrNull()?.associate { ticker ->
                    val existing = state.tickers[ticker.symbol]
                    val spark = existing?.sparkline?.takeIf { it.isNotEmpty() } ?: listOf(ticker.price)
                    ticker.symbol to ticker.copy(sparkline = spark)
                } ?: state.tickers

                val candles = candlesResult.getOrNull() ?: state.candles
                val updatedWithSpark = if (candles.isNotEmpty() && newTickers.containsKey(symbol)) {
                    val sparkPoints = candles.takeLast(24).map { it.close }
                    newTickers.toMutableMap().apply {
                        this[symbol] = this[symbol]!!.copy(sparkline = sparkPoints)
                    }
                } else {
                    newTickers
                }

                val anyFailed = tickersResult.isFailure && candlesResult.isFailure
                state.copy(
                    tickers = updatedWithSpark,
                    candles = candles,
                    indicators = TechnicalIndicators.calculateAll(candles),
                    historyExhausted = false,
                    orderBook = bookResult.getOrNull() ?: state.orderBook,
                    recentTrades = tradesResult.getOrNull() ?: state.recentTrades,
                    isLoadingMarkets = false,
                    isLoadingChart = false,
                    errorMessage = if (anyFailed) "네트워크 연결을 확인하고 다시 시도해주세요." else null,
                    lastSyncTimeMs = System.currentTimeMillis()
                )
            }
        }
    }

    private fun loadChartAndDepth(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe
    ) {
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            val tickerDeferred = async { repository.fetchSingleTicker(exchange, symbol) }
            val candlesDeferred = async { runCatching { repository.fetchCandles(exchange, symbol, timeframe) } }
            val bookDeferred = async { runCatching { repository.fetchOrderBook(exchange, symbol) } }
            val tradesDeferred = async { runCatching { repository.fetchRecentTrades(exchange, symbol) } }

            val singleTicker = tickerDeferred.await()
            val candles = candlesDeferred.await().getOrNull()
            val book = bookDeferred.await().getOrNull()
            val trades = tradesDeferred.await().getOrNull()

            _uiState.update { state ->
                val finalCandles = candles ?: state.candles
                val updatedTickers = state.tickers.toMutableMap()
                if (singleTicker != null) {
                    val spark = if (!candles.isNullOrEmpty()) candles.takeLast(24).map { it.close }
                    else state.tickers[symbol]?.sparkline.orEmpty()
                    updatedTickers[symbol] = singleTicker.copy(sparkline = spark)
                } else if (!candles.isNullOrEmpty() && updatedTickers.containsKey(symbol)) {
                    updatedTickers[symbol] = updatedTickers[symbol]!!.copy(
                        sparkline = candles.takeLast(24).map { it.close }
                    )
                }
                state.copy(
                    tickers = updatedTickers,
                    candles = finalCandles,
                    indicators = TechnicalIndicators.calculateAll(finalCandles),
                    historyExhausted = false,
                    orderBook = book ?: state.orderBook,
                    recentTrades = trades ?: state.recentTrades,
                    isLoadingChart = false,
                    lastSyncTimeMs = System.currentTimeMillis()
                )
            }
        }
    }

    private fun loadCandlesOnly(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe
    ) {
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            val candles = runCatching { repository.fetchCandles(exchange, symbol, timeframe) }.getOrNull()
            _uiState.update { state ->
                val finalCandles = candles ?: state.candles
                state.copy(
                    candles = finalCandles,
                    indicators = TechnicalIndicators.calculateAll(finalCandles),
                    historyExhausted = false,
                    isLoadingChart = false
                )
            }
        }
    }

    /** 차트 왼쪽 끝까지 밀면 부른다. 지금 가진 가장 오래된 봉 이전을 한 묶음 더 가져와 앞에 붙인다. */
    fun loadOlderCandles() {
        val s = _uiState.value
        if (s.isLoadingOlder || s.historyExhausted || s.isLoadingChart || s.candles.isEmpty()) return
        if (s.candles.size >= MAX_CANDLES) {
            _uiState.update { it.copy(historyExhausted = true) }
            return
        }
        val oldest = s.candles.first().timestampMs
        _uiState.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            val batch = if (s.exchange == ExchangeSource.BINANCE) 1000 else 200
            val older = runCatching {
                repository.fetchCandles(s.exchange, s.selectedSymbol, s.timeframe, batch, before = oldest)
            }.getOrNull()
            _uiState.update { st ->
                // 그 사이 종목·봉·거래소가 바뀌었으면 버린다
                val same = st.exchange == s.exchange && st.selectedSymbol == s.selectedSymbol &&
                    st.timeframe == s.timeframe && st.candles.firstOrNull()?.timestampMs == oldest
                if (!same || older == null) return@update st.copy(isLoadingOlder = false) // 실패면 다음에 다시
                val fresh = older.filter { it.timestampMs < oldest }
                if (fresh.isEmpty()) return@update st.copy(isLoadingOlder = false, historyExhausted = true)
                val merged = (fresh + st.candles).takeLast(MAX_CANDLES)
                st.copy(
                    candles = merged,
                    indicators = TechnicalIndicators.calculateAll(merged),
                    isLoadingOlder = false
                )
            }
        }
    }

    private fun connectWebSocket(exchange: ExchangeSource, symbol: String) {
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                _uiState.update {
                    if (it.connectionStatus == ConnectionStatus.CONNECTED) it
                    else it.copy(connectionStatus = ConnectionStatus.CONNECTING)
                }
                repository.observeRealTimeStream(exchange, symbol).collect { event ->
                    when (event) {
                        is StreamEvent.Connected -> {
                            backoffMs = 2_000L
                            _uiState.update {
                                it.copy(
                                    connectionStatus = ConnectionStatus.CONNECTED,
                                    errorMessage = null
                                )
                            }
                        }
                        is StreamEvent.Disconnected -> {
                            _uiState.update {
                                it.copy(connectionStatus = ConnectionStatus.RECONNECTING)
                            }
                        }
                        is StreamEvent.TickerUpdate -> {
                            applyTickerUpdate(exchange, event.ticker)
                        }
                        is StreamEvent.TradeUpdate -> {
                            if (event.symbol == _uiState.value.selectedSymbol) {
                                applyTradeUpdate(event.trade)
                            }
                        }
                        is StreamEvent.OrderBookUpdate -> {
                            if (event.symbol == _uiState.value.selectedSymbol) {
                                _uiState.update { it.copy(orderBook = event.orderBook) }
                            }
                        }
                    }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
            }
        }
    }

    private fun startAuxiliaryPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                delay(4_000L)
                tickCount++
                val state = _uiState.value
                if (state.connectionStatus != ConnectionStatus.CONNECTED) {
                    val tickers = runCatching { repository.fetchAllTickers(state.exchange) }.getOrNull()
                    if (!tickers.isNullOrEmpty()) {
                        _uiState.update { curr ->
                            val merged = curr.tickers.toMutableMap()
                            tickers.forEach { t ->
                                val prev = merged[t.symbol]
                                val dir = when {
                                    prev == null -> 0
                                    t.price > prev.price -> 1
                                    t.price < prev.price -> -1
                                    else -> 0
                                }
                                merged[t.symbol] = t.copy(
                                    sparkline = prev?.sparkline?.ifEmpty { listOf(t.price) } ?: listOf(t.price),
                                    priceDirection = dir
                                )
                            }
                            curr.copy(
                                tickers = merged,
                                connectionStatus = ConnectionStatus.POLLING,
                                lastSyncTimeMs = System.currentTimeMillis()
                            )
                        }
                    }
                }
                if (tickCount % 8 == 0) {
                    runCatching { repository.fetchUsdKrwRateAndBtcCross() }
                        .getOrNull()?.let { (fx, cross) ->
                            if (cross != null) {
                                latestUpbitBtcKrw = cross.first
                                latestBinanceBtcUsdt = cross.second
                            }
                            updateFxAndKimchi(fx)
                        }
                }
            }
        }
    }

    private fun applyTickerUpdate(exchange: ExchangeSource, incoming: CoinTicker) {
        if (incoming.symbol == "BTC") {
            if (exchange == ExchangeSource.UPBIT) latestUpbitBtcKrw = incoming.price
            else latestBinanceBtcUsdt = incoming.price
        }

        _uiState.update { state ->
            val prev = state.tickers[incoming.symbol]
            val direction = when {
                prev == null || prev.price <= 0.0 -> 0
                incoming.price > prev.price -> 1
                incoming.price < prev.price -> -1
                else -> prev.priceDirection
            }
            val nextSparkline = buildList {
                if (prev != null && prev.sparkline.isNotEmpty()) {
                    addAll(prev.sparkline.takeLast(23))
                }
                if (lastOrNull() != incoming.price) {
                    add(incoming.price)
                }
            }
            val updatedMap = state.tickers.toMutableMap()
            updatedMap[incoming.symbol] = incoming.copy(
                sparkline = nextSparkline,
                priceDirection = direction
            )

            val updatedCandles = if (incoming.symbol == state.selectedSymbol && state.candles.isNotEmpty()) {
                mergeLivePriceIntoCandles(
                    candles = state.candles,
                    livePrice = incoming.price,
                    timestampMs = incoming.lastUpdatedMs,
                    bucketMs = state.timeframe.effectiveMillis(exchange),
                    deltaVolume = 0.0
                )
            } else {
                state.candles
            }

            val updatedIndicators = if (updatedCandles !== state.candles) {
                TechnicalIndicators.calculateAll(updatedCandles)
            } else {
                state.indicators
            }

            val kimchi = computeKimchiPremium(state.usdKrwRate)

            state.copy(
                tickers = updatedMap,
                candles = updatedCandles,
                indicators = updatedIndicators,
                kimchiPremiumPercent = kimchi ?: state.kimchiPremiumPercent,
                lastSyncTimeMs = System.currentTimeMillis()
            )
        }
    }

    private fun applyTradeUpdate(trade: TradeTick) {
        _uiState.update { state ->
            val updatedTrades = (listOf(trade) + state.recentTrades)
                .distinctBy { it.id }
                .take(30)

            val updatedCandles = if (state.candles.isNotEmpty()) {
                mergeLivePriceIntoCandles(
                    candles = state.candles,
                    livePrice = trade.price,
                    timestampMs = trade.timestampMs,
                    bucketMs = state.timeframe.effectiveMillis(state.exchange),
                    deltaVolume = trade.size
                )
            } else {
                state.candles
            }

            val updatedIndicators = if (updatedCandles !== state.candles) {
                TechnicalIndicators.calculateAll(updatedCandles)
            } else {
                state.indicators
            }

            state.copy(
                recentTrades = updatedTrades,
                candles = updatedCandles,
                indicators = updatedIndicators,
                lastSyncTimeMs = System.currentTimeMillis()
            )
        }
    }

    private fun mergeLivePriceIntoCandles(
        candles: List<Candle>,
        livePrice: Double,
        timestampMs: Long,
        bucketMs: Long,
        deltaVolume: Double
    ): List<Candle> {
        if (candles.isEmpty() || livePrice <= 0.0) return candles
        val last = candles.last()
        val currentBucket = (timestampMs / bucketMs) * bucketMs
        val lastBucket = (last.timestampMs / bucketMs) * bucketMs
        return if (currentBucket > lastBucket) {
            val newCandle = Candle(
                timestampMs = currentBucket,
                open = last.close,
                high = maxOf(last.close, livePrice),
                low = minOf(last.close, livePrice),
                close = livePrice,
                volume = deltaVolume
            )
            (candles.drop(1) + newCandle)
        } else {
            val updatedLast = last.copy(
                high = maxOf(last.high, livePrice),
                low = minOf(last.low, livePrice),
                close = livePrice,
                volume = last.volume + deltaVolume
            )
            candles.dropLast(1) + updatedLast
        }
    }

    private fun updateFxAndKimchi(fx: Double) {
        val validFx = if (fx > 0.0) fx else _uiState.value.usdKrwRate
        val kimchi = computeKimchiPremium(validFx)
        _uiState.update {
            it.copy(
                usdKrwRate = validFx,
                kimchiPremiumPercent = kimchi ?: it.kimchiPremiumPercent
            )
        }
    }

    private fun computeKimchiPremium(fxRate: Double): Double? {
        if (fxRate <= 0.0 || latestUpbitBtcKrw <= 0.0 || latestBinanceBtcUsdt <= 0.0) return null
        val globalKrw = latestBinanceBtcUsdt * fxRate
        if (globalKrw <= 0.0) return null
        return ((latestUpbitBtcKrw / globalKrw) - 1.0) * 100.0
    }

    override fun onCleared() {
        super.onCleared()
        streamJob?.cancel()
        pollingJob?.cancel()
        chartJob?.cancel()
    }
}

/** 메모리·계산량 상한: 일봉 약 13년, 5분봉 약 17일 */
private const val MAX_CANDLES = 5000
