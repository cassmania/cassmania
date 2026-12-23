package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Candle
import com.example.data.model.ChartLayer
import com.example.data.model.ChartMode
import com.example.data.model.CoinTicker
import com.example.data.model.ConnectionStatus
import com.example.data.model.ExchangeSource
import com.example.data.model.InspectorTab
import com.example.data.model.MarketSearchItem
import com.example.data.model.OrderBookState
import com.example.data.model.PriceAlert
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
import com.example.util.BacktestReport
import com.example.util.IndicatorBacktest
import com.example.util.TimeframeOverview
import com.example.util.TimeframeStatus
import com.example.alerts.PriceAlerts
import com.example.widget.PriceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DashboardUiState(
    val exchange: ExchangeSource = ExchangeSource.BINANCE,
    val selectedSymbol: String = "BTC",
    val timeframe: Timeframe = Timeframe.D1,
    val chartMode: ChartMode = ChartMode.CANDLE,
    val layers: Set<ChartLayer> = ChartLayer.DEFAULTS,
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
    /** 차트에 보이는 '추천 지표' 한 줄. 새 봉이 생기거나 과거를 더 불러올 때만 다시 채점한다. */
    val backtest: BacktestReport? = null,
    /** 여러 시간봉의 지금 상태(지금 보는 시간봉은 화면에서 실시간 값으로 바꿔 보여 준다) */
    val overview: Map<Timeframe, TimeframeStatus> = emptyMap(),
    val alerts: List<PriceAlert> = emptyList(),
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
    private var flushJob: Job? = null
    private var backtestJob: Job? = null
    private var overviewJob: Job? = null
    private var overviewLoadedAt = 0L
    @Volatile private var backtestKey: Triple<Int, Long, Timeframe>? = null

    @Volatile private var latestUpbitBtcKrw: Double = 0.0
    @Volatile private var latestBinanceBtcUsdt: Double = 0.0

    /**
     * 실시간 이벤트(체결·시세·호가)를 바로 화면에 반영하지 않고 모아 두었다가
     * FLUSH_MS 마다 한 번에 반영한다. 예전에는 체결 한 건마다 지표 전체를 다시 계산하고
     * 화면 전체를 다시 그려서(BTC 는 초당 수십 번) 메인 스레드가 막혔다.
     */
    private val pendingLock = Any()
    private val pendingTickers = LinkedHashMap<String, CoinTicker>()
    private val pendingTrades = ArrayList<TradeTick>()
    private var pendingTradeSymbol: String? = null
    private var pendingOrderBook: Pair<String, OrderBookState>? = null

    /** 화면이 보이는 동안만 실시간 연결을 유지한다(백그라운드 배터리·데이터 절약). */
    private var pipelineActive = false

    /** 저장된 설정을 다 읽었는지. 알림·위젯에서 종목을 열 때 이것을 기다려야 저장값이 덮어쓰지 않는다. */
    private val ready: Job

    init {
        ready = viewModelScope.launch {
            val initial = prefs.settingsFlow.first()
            _uiState.update {
                it.copy(
                    exchange = initial.exchange,
                    selectedSymbol = initial.selectedSymbol,
                    themeMode = initial.themeMode,
                    koreaColorStyle = initial.koreaColorStyle,
                    chartMode = initial.chartMode,
                    layers = initial.layers,
                    favoriteSymbols = initial.favoriteSymbols
                )
            }
            startMarketPipeline()
            observeSettingsUpdates()
            observeVisibility()
        }
    }

    /**
     * 화면이 uiState 를 구독하는 동안(앱이 보이는 동안)만 웹소켓·폴링을 돌린다.
     * collectAsStateWithLifecycle 은 앱이 뒤로 가면 구독을 끊으므로 구독자 수로 알 수 있다.
     * 화면 회전처럼 잠깐 끊기는 경우는 5초 기다려 무시한다.
     */
    @OptIn(FlowPreview::class)
    private fun observeVisibility() {
        viewModelScope.launch {
            _uiState.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .debounce { visible -> if (visible) 0L else 5_000L }
                .collect { visible ->
                    if (visible && !pipelineActive) {
                        refreshNow()
                        startAuxiliaryPolling()
                        startFlushLoop()
                        pipelineActive = true
                    } else if (!visible && pipelineActive) {
                        streamJob?.cancel()
                        pollingJob?.cancel()
                        flushJob?.cancel()
                        pipelineActive = false
                        // 앱을 닫으면 위젯도 방금 본 거래소·즐겨찾기로 맞춘다
                        launch(Dispatchers.IO) { runCatching { PriceWidget.refresh(getApplication()) } }
                    }
                }
        }
    }

    private fun observeSettingsUpdates() {
        viewModelScope.launch {
            prefs.settingsFlow.collect { settings ->
                PriceAlerts.syncSchedule(getApplication(), settings.alerts.isNotEmpty())
                _uiState.update {
                    it.copy(
                        themeMode = settings.themeMode,
                        koreaColorStyle = settings.koreaColorStyle,
                        chartMode = settings.chartMode,
                        layers = settings.layers,
                        favoriteSymbols = settings.favoriteSymbols,
                        alerts = settings.alerts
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
        startFlushLoop()
        pipelineActive = true
    }

    fun selectExchange(exchange: ExchangeSource) {
        if (_uiState.value.exchange == exchange) return
        clearPending()
        _uiState.update {
            it.copy(
                exchange = exchange,
                tickers = emptyMap(),
                marketCatalog = emptyList(),
                candles = emptyList(),
                indicators = TechnicalIndicatorData(),
                backtest = null,
                overview = emptyMap(),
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
        clearPending()
        _uiState.update {
            it.copy(
                selectedSymbol = symbol,
                candles = emptyList(),
                indicators = TechnicalIndicatorData(),
                backtest = null,
                overview = emptyMap(),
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

    /** 알림·위젯에서 눌러 들어온 종목을 연다. */
    fun openCoin(exchange: ExchangeSource, symbol: String) {
        viewModelScope.launch {
            ready.join()
            selectExchange(exchange)
            selectSymbol(symbol)
        }
    }

    /** 넣었으면 null, 못 넣었으면 이유 */
    suspend fun addPriceAlert(target: Double): String? {
        val s = _uiState.value
        val price = s.selectedTicker?.price?.takeIf { it > 0.0 } ?: return "아직 시세를 받지 못했어요"
        if (target == price) return "지금 가격과 같아요"
        val added = prefs.addAlert(
            PriceAlert(s.exchange, s.selectedSymbol, target, above = target > price, checkedUntilMs = System.currentTimeMillis())
        )
        return if (added) null else "이미 있는 알림이거나 ${PriceAlert.MAX_ALERTS}개를 넘었어요"
    }

    fun removePriceAlert(alert: PriceAlert) {
        viewModelScope.launch { prefs.removeAlert(alert) }
    }

    /**
     * 여러 시간봉 상태를 받아 온다. 종목을 빠르게 넘길 때 요청이 쌓이지 않게 잠깐 기다렸다가 시작하고,
     * 업비트는 초당 요청 제한이 있어 하나씩 차례로 받는다.
     */
    private fun loadOverview(exchange: ExchangeSource, symbol: String) {
        overviewJob?.cancel()
        overviewLoadedAt = System.currentTimeMillis()
        overviewJob = viewModelScope.launch {
            delay(600L)
            val count = if (exchange == ExchangeSource.BINANCE) 300 else 200
            for (tf in TimeframeOverview.TIMEFRAMES) {
                val candles = runCatching { repository.fetchCandles(exchange, symbol, tf, count) }.getOrNull()
                if (candles.isNullOrEmpty()) continue
                val status = TimeframeOverview.statusOf(tf, indicatorsFor(candles))
                _uiState.update {
                    if (it.exchange == exchange && it.selectedSymbol == symbol) it.copy(overview = it.overview + (tf to status)) else it
                }
            }
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (_uiState.value.timeframe == timeframe) return
        _uiState.update { it.copy(timeframe = timeframe, isLoadingChart = true, backtest = null) }
        val s = _uiState.value
        loadCandlesOnly(s.exchange, s.selectedSymbol, timeframe)
    }

    fun setChartMode(mode: ChartMode) {
        _uiState.update { it.copy(chartMode = mode) }
        viewModelScope.launch { prefs.setChartMode(mode) }
    }

    fun toggleLayer(layer: ChartLayer) {
        val show = layer !in _uiState.value.layers
        _uiState.update { it.copy(layers = if (show) it.layers + layer else it.layers - layer) }
        viewModelScope.launch { prefs.setLayer(layer, show) }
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

    /** 무거운 지표 계산은 메인 스레드 밖에서 한다. */
    private suspend fun indicatorsFor(candles: List<Candle>): TechnicalIndicatorData =
        withContext(Dispatchers.Default) { TechnicalIndicators.calculateAll(candles) }

    /**
     * 첫 화면: 응답이 오는 대로 하나씩 화면에 반영한다.
     * 예전에는 시세·봉·호가·체결·환율 다섯 가지가 모두 올 때까지 기다려서 가장 느린 응답(환율 등)만큼 늦게 떴다.
     */
    private fun loadInitialSnapshot(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe
    ) {
        loadOverview(exchange, symbol)
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            fun stillCurrent(st: DashboardUiState) =
                st.exchange == exchange && st.selectedSymbol == symbol && st.timeframe == timeframe

            val tickersJob = launch {
                val result = runCatching { repository.fetchAllTickers(exchange) }
                _uiState.update { state ->
                    if (state.exchange != exchange) return@update state
                    val fetched = result.getOrNull()
                    val newTickers: Map<String, CoinTicker> = fetched?.associate { ticker ->
                        val existing = state.tickers[ticker.symbol]
                        val spark = existing?.sparkline?.takeIf { it.isNotEmpty() } ?: listOf(ticker.price)
                        ticker.symbol to ticker.copy(sparkline = spark)
                    } ?: state.tickers
                    val withSpark = if (state.candles.isNotEmpty() && newTickers.containsKey(symbol)) {
                        newTickers.toMutableMap().apply {
                            this[symbol] = this[symbol]!!.copy(sparkline = state.candles.takeLast(24).map { it.close })
                        }
                    } else newTickers
                    state.copy(
                        tickers = withSpark,
                        isLoadingMarkets = false,
                        errorMessage = if (fetched == null && state.candles.isEmpty()) NETWORK_ERROR else state.errorMessage,
                        lastSyncTimeMs = System.currentTimeMillis()
                    )
                }
            }
            val candlesJob = launch {
                val candles = runCatching { repository.fetchCandles(exchange, symbol, timeframe) }.getOrNull()
                if (candles == null) {
                    _uiState.update { st ->
                        if (!stillCurrent(st)) st
                        else st.copy(
                            isLoadingChart = false,
                            errorMessage = if (st.tickers.isEmpty()) NETWORK_ERROR else st.errorMessage
                        )
                    }
                    return@launch
                }
                val ind = indicatorsFor(candles)
                _uiState.update { state ->
                    if (!stillCurrent(state)) return@update state
                    val tickers = state.tickers[symbol]?.let { t ->
                        state.tickers + (symbol to t.copy(sparkline = candles.takeLast(24).map { it.close }))
                    } ?: state.tickers
                    state.copy(
                        tickers = tickers,
                        candles = candles,
                        indicators = ind,
                        historyExhausted = false,
                        isLoadingChart = false,
                        errorMessage = null,
                        lastSyncTimeMs = System.currentTimeMillis()
                    )
                }
                scheduleBacktest()
            }
            launch {
                val book = runCatching { repository.fetchOrderBook(exchange, symbol) }.getOrNull() ?: return@launch
                _uiState.update { if (it.exchange == exchange && it.selectedSymbol == symbol) it.copy(orderBook = book) else it }
            }
            launch {
                val trades = runCatching { repository.fetchRecentTrades(exchange, symbol) }.getOrNull() ?: return@launch
                _uiState.update { if (it.exchange == exchange && it.selectedSymbol == symbol) it.copy(recentTrades = trades) else it }
            }
            launch {
                runCatching { repository.fetchUsdKrwRateAndBtcCross() }.getOrNull()?.let { (fx, cross) ->
                    if (cross != null) {
                        latestUpbitBtcKrw = cross.first
                        latestBinanceBtcUsdt = cross.second
                    }
                    updateFxAndKimchi(fx)
                }
            }
            tickersJob.join()
            candlesJob.join()
        }
    }

    private fun loadChartAndDepth(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe
    ) {
        loadOverview(exchange, symbol)
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            val tickerDeferred = async { repository.fetchSingleTicker(exchange, symbol) }
            val candlesDeferred = async { runCatching { repository.fetchCandles(exchange, symbol, timeframe) } }
            val bookDeferred = async { runCatching { repository.fetchOrderBook(exchange, symbol) } }
            val tradesDeferred = async { runCatching { repository.fetchRecentTrades(exchange, symbol) } }

            val candles = candlesDeferred.await().getOrNull()
            val ind = candles?.let { indicatorsFor(it) }
            val singleTicker = tickerDeferred.await()
            val book = bookDeferred.await().getOrNull()
            val trades = tradesDeferred.await().getOrNull()

            _uiState.update { state ->
                if (state.selectedSymbol != symbol || state.exchange != exchange || state.timeframe != timeframe) {
                    return@update state
                }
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
                    candles = candles ?: state.candles,
                    indicators = ind ?: state.indicators,
                    historyExhausted = false,
                    orderBook = book ?: state.orderBook,
                    recentTrades = trades ?: state.recentTrades,
                    isLoadingChart = false,
                    lastSyncTimeMs = System.currentTimeMillis()
                )
            }
            scheduleBacktest()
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
            val ind = candles?.let { indicatorsFor(it) }
            _uiState.update { state ->
                if (state.selectedSymbol != symbol || state.exchange != exchange || state.timeframe != timeframe) {
                    return@update state
                }
                state.copy(
                    candles = candles ?: state.candles,
                    indicators = ind ?: state.indicators,
                    historyExhausted = false,
                    isLoadingChart = false
                )
            }
            scheduleBacktest()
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
            val current = _uiState.value
            val same = current.exchange == s.exchange && current.selectedSymbol == s.selectedSymbol &&
                current.timeframe == s.timeframe && current.candles.firstOrNull()?.timestampMs == oldest
            if (!same || older == null) { // 실패면 다음에 다시
                _uiState.update { it.copy(isLoadingOlder = false) }
                return@launch
            }
            val fresh = older.filter { it.timestampMs < oldest }
            if (fresh.isEmpty()) {
                _uiState.update { it.copy(isLoadingOlder = false, historyExhausted = true) }
                return@launch
            }
            val merged = (fresh + current.candles).takeLast(MAX_CANDLES)
            val ind = indicatorsFor(merged)
            _uiState.update { st ->
                // 그 사이 종목·봉·거래소가 바뀌었으면 버린다
                if (st.candles.firstOrNull()?.timestampMs != oldest || st.timeframe != s.timeframe ||
                    st.selectedSymbol != s.selectedSymbol || st.exchange != s.exchange
                ) {
                    return@update st.copy(isLoadingOlder = false)
                }
                // 기다리는 사이 들어온 실시간 봉(맨 뒤)은 지금 값을 살린다
                val live = st.candles.lastOrNull()
                val finalCandles = if (live != null && merged.lastOrNull()?.timestampMs == live.timestampMs) {
                    merged.dropLast(1) + live
                } else merged
                st.copy(
                    candles = finalCandles,
                    indicators = if (finalCandles.last() === merged.last()) ind else TechnicalIndicators.calculateAll(finalCandles),
                    isLoadingOlder = false
                )
            }
            scheduleBacktest()
        }
    }

    /** 추천 지표 채점은 새 봉이 생기거나 과거를 더 불러왔을 때만 백그라운드에서 다시 한다. */
    private fun scheduleBacktest() {
        viewModelScope.launch(Dispatchers.Main.immediate) { scheduleBacktestOnMain() }
    }

    private fun scheduleBacktestOnMain() {
        val s = _uiState.value
        if (s.candles.size < 60) return
        val key = Triple(s.candles.size, s.candles.first().timestampMs, s.timeframe)
        if (key == backtestKey && s.backtest != null) return
        backtestKey = key
        backtestJob?.cancel()
        backtestJob = viewModelScope.launch {
            val candles = s.candles
            val ind = s.indicators
            val report = withContext(Dispatchers.Default) {
                IndicatorBacktest.run(candles, ind, horizon = 10, feePct = s.exchange.roundTripFeePct)
            }
            _uiState.update { st ->
                if (st.timeframe == s.timeframe && st.selectedSymbol == s.selectedSymbol && st.exchange == s.exchange) {
                    st.copy(backtest = report)
                } else st
            }
        }
    }

    private fun connectWebSocket(exchange: ExchangeSource, symbol: String) {
        streamJob?.cancel()
        streamJob = viewModelScope.launch(Dispatchers.Default) {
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
                        is StreamEvent.TickerUpdate -> synchronized(pendingLock) {
                            pendingTickers[event.ticker.symbol] = event.ticker
                        }
                        is StreamEvent.TradeUpdate -> synchronized(pendingLock) {
                            if (pendingTradeSymbol != event.symbol) {
                                pendingTrades.clear()
                                pendingTradeSymbol = event.symbol
                            }
                            pendingTrades += event.trade
                        }
                        is StreamEvent.OrderBookUpdate -> synchronized(pendingLock) {
                            pendingOrderBook = event.symbol to event.orderBook
                        }
                    }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
            }
        }
    }

    private fun clearPending() = synchronized(pendingLock) {
        pendingTickers.clear()
        pendingTrades.clear()
        pendingTradeSymbol = null
        pendingOrderBook = null
    }

    private fun startFlushLoop() {
        flushJob?.cancel()
        flushJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(FLUSH_MS)
                flushPending()
            }
        }
    }

    /** 모아 둔 실시간 이벤트를 한 번에 반영하고, 봉이 바뀌었으면 지표를 한 번만 다시 계산한다. */
    private fun flushPending() {
        val tickers: List<CoinTicker>
        val trades: List<TradeTick>
        val tradeSymbol: String?
        val book: Pair<String, OrderBookState>?
        synchronized(pendingLock) {
            if (pendingTickers.isEmpty() && pendingTrades.isEmpty() && pendingOrderBook == null) return
            tickers = pendingTickers.values.toList()
            trades = pendingTrades.toList()
            tradeSymbol = pendingTradeSymbol
            book = pendingOrderBook
            pendingTickers.clear()
            pendingTrades.clear()
            pendingOrderBook = null
        }
        val exchange = _uiState.value.exchange
        tickers.firstOrNull { it.symbol == "BTC" }?.let {
            if (exchange == ExchangeSource.UPBIT) latestUpbitBtcKrw = it.price else latestBinanceBtcUsdt = it.price
        }

        checkLiveAlerts(exchange, tickers, trades, tradeSymbol)

        var candlesChanged: List<Candle>? = null
        _uiState.update { state ->
            candlesChanged = null
            var updatedMap = state.tickers
            if (tickers.isNotEmpty()) {
                val m = state.tickers.toMutableMap()
                for (incoming in tickers) {
                    val prev = m[incoming.symbol]
                    val direction = when {
                        prev == null || prev.price <= 0.0 -> 0
                        incoming.price > prev.price -> 1
                        incoming.price < prev.price -> -1
                        else -> prev.priceDirection
                    }
                    val spark = buildList {
                        if (prev != null && prev.sparkline.isNotEmpty()) addAll(prev.sparkline.takeLast(23))
                        if (lastOrNull() != incoming.price) add(incoming.price)
                    }
                    m[incoming.symbol] = incoming.copy(sparkline = spark, priceDirection = direction)
                }
                updatedMap = m
            }

            // 고른 종목의 체결과 시세를 시간 순으로 현재 봉에 반영(복사는 한 번만)
            var candles = state.candles
            val selectedTrades = if (tradeSymbol == state.selectedSymbol) trades else emptyList()
            val selectedTicker = tickers.firstOrNull { it.symbol == state.selectedSymbol }
            if (candles.isNotEmpty() && (selectedTrades.isNotEmpty() || selectedTicker != null)) {
                val work = ArrayList(candles)
                for (t in selectedTrades) {
                    mergeLivePrice(work, t.price, t.timestampMs, state.timeframe, t.size)
                }
                if (selectedTicker != null && selectedTicker.lastUpdatedMs >= (selectedTrades.lastOrNull()?.timestampMs ?: 0L)) {
                    mergeLivePrice(work, selectedTicker.price, selectedTicker.lastUpdatedMs, state.timeframe, 0.0)
                }
                if (work.size > MAX_CANDLES) work.subList(0, work.size - MAX_CANDLES).clear()
                if (work != candles) {
                    candles = work
                    candlesChanged = work
                }
            }

            val updatedTrades = if (selectedTrades.isNotEmpty()) {
                (selectedTrades.asReversed() + state.recentTrades).distinctBy { it.id }.take(30)
            } else state.recentTrades

            val newBook = if (book != null && book.first == state.selectedSymbol) book.second else state.orderBook

            state.copy(
                tickers = updatedMap,
                candles = candles,
                recentTrades = updatedTrades,
                orderBook = newBook,
                kimchiPremiumPercent = computeKimchiPremium(state.usdKrwRate) ?: state.kimchiPremiumPercent,
                lastSyncTimeMs = System.currentTimeMillis()
            )
        }

        val changed = candlesChanged ?: return
        val ind = TechnicalIndicators.calculateAll(changed)
        _uiState.update { if (it.candles === changed) it.copy(indicators = ind) else it }
        if (backtestKey?.first != changed.size) scheduleBacktest()
    }

    /** 앱이 켜져 있는 동안은 실시간 체결로 바로 알린다. */
    private fun checkLiveAlerts(
        exchange: ExchangeSource,
        tickers: List<CoinTicker>,
        trades: List<TradeTick>,
        tradeSymbol: String?
    ) {
        val alerts = _uiState.value.alerts
        if (alerts.isEmpty()) return
        for (alert in alerts) {
            if (alert.exchange != exchange) continue
            val prices = tickers.filter { it.symbol == alert.symbol }.map { it.price } +
                if (tradeSymbol == alert.symbol) trades.filter { it.timestampMs >= alert.checkedUntilMs }.map { it.price } else emptyList()
            if (prices.isEmpty() || !alert.isHit(prices.min(), prices.max())) continue
            // 저장소에서 지워지기 전에 같은 알림이 또 걸리지 않게 화면 상태에서 먼저 뺀다
            _uiState.update { st -> st.copy(alerts = st.alerts.filter { it.key != alert.key }) }
            viewModelScope.launch {
                if (prefs.removeAlert(alert)) PriceAlerts.notifyHit(getApplication(), alert, prices.last())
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
                if (System.currentTimeMillis() - overviewLoadedAt >= OVERVIEW_REFRESH_MS) {
                    loadOverview(state.exchange, state.selectedSymbol)
                }
                if (state.connectionStatus != ConnectionStatus.CONNECTED) {
                    val tickers = runCatching { repository.fetchAllTickers(state.exchange) }.getOrNull()
                    if (!tickers.isNullOrEmpty()) {
                        _uiState.update { curr ->
                            if (curr.exchange != state.exchange) return@update curr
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

    private fun updateFxAndKimchi(fx: Double) {
        _uiState.update {
            val validFx = if (fx > 0.0) fx else it.usdKrwRate
            it.copy(
                usdKrwRate = validFx,
                kimchiPremiumPercent = computeKimchiPremium(validFx) ?: it.kimchiPremiumPercent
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
        flushJob?.cancel()
        backtestJob?.cancel()
        overviewJob?.cancel()
    }
}

/**
 * 체결 한 건을 봉 목록(맨 뒤가 진행 중인 봉)에 반영한다. 목록을 그 자리에서 고친다.
 * 봉 경계는 거래소와 같게 계산한다(주봉=월요일, 월봉=1일 UTC).
 */
internal fun mergeLivePrice(
    candles: MutableList<Candle>,
    livePrice: Double,
    timestampMs: Long,
    timeframe: Timeframe,
    deltaVolume: Double
) {
    if (candles.isEmpty() || livePrice <= 0.0) return
    val last = candles.last()
    val currentBucket = timeframe.bucketStart(timestampMs)
    val lastBucket = timeframe.bucketStart(last.timestampMs)
    when {
        currentBucket > lastBucket -> candles += Candle(
            timestampMs = currentBucket,
            open = last.close,
            high = maxOf(last.close, livePrice),
            low = minOf(last.close, livePrice),
            close = livePrice,
            volume = deltaVolume
        )
        currentBucket == lastBucket -> candles[candles.lastIndex] = last.copy(
            high = maxOf(last.high, livePrice),
            low = minOf(last.low, livePrice),
            close = livePrice,
            volume = last.volume + deltaVolume
        )
        // 이미 지난 봉 시각의 늦게 온 체결은 버린다(현재 봉 값을 망치지 않게)
        else -> Unit
    }
}

/** 메모리·계산량 상한: 일봉 약 13년, 1시간봉 약 7개월 */
private const val MAX_CANDLES = 5000
/** 실시간 이벤트를 모아 화면에 반영하는 주기. 초당 4번이면 눈으로는 즉시 반영과 구분되지 않는다. */
private const val FLUSH_MS = 250L
/** 여러 시간봉 상태를 다시 받는 주기 */
private const val OVERVIEW_REFRESH_MS = 5 * 60_000L
private const val NETWORK_ERROR = "네트워크 연결을 확인하고 다시 시도해주세요."
