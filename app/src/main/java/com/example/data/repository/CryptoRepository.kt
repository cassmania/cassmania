package com.example.data.repository

import com.example.data.model.Candle
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.MarketSearchItem
import com.example.data.model.OrderBookEntry
import com.example.data.model.OrderBookState
import com.example.data.model.SupportedCoins
import com.example.data.model.Timeframe
import com.example.data.model.TradeTick
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

sealed class StreamEvent {
    data object Connected : StreamEvent()
    data class Disconnected(val reason: String) : StreamEvent()
    data class TickerUpdate(val ticker: CoinTicker) : StreamEvent()
    data class TradeUpdate(val symbol: String, val trade: TradeTick) : StreamEvent()
    data class OrderBookUpdate(val symbol: String, val orderBook: OrderBookState) : StreamEvent()
}

private const val BINANCE_DEFAULT_CANDLES = 1000
private const val UPBIT_PAGE = 200

class CryptoRepository {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private suspend fun executeGet(url: String): String = suspendCancellableCoroutine { cont ->
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "CoinChartAndroid/1.0")
            .build()
        val call = okHttpClient.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val bodyStr = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        if (cont.isActive) {
                            cont.resumeWithException(IOException("HTTP ${res.code}: $bodyStr"))
                        }
                    } else {
                        if (cont.isActive) cont.resume(bodyStr)
                    }
                }
            }
        })
    }

    private suspend fun executeBinanceGet(pathAndQuery: String): String {
        return try {
            executeGet("https://data-api.binance.vision$pathAndQuery")
        } catch (_: Exception) {
            executeGet("https://api.binance.com$pathAndQuery")
        }
    }

    suspend fun fetchAllTickers(exchange: ExchangeSource): List<CoinTicker> = withContext(Dispatchers.IO) {
        when (exchange) {
            ExchangeSource.BINANCE -> fetchBinanceTickers()
            ExchangeSource.UPBIT -> fetchUpbitTickers()
        }
    }

    private suspend fun fetchBinanceTickers(): List<CoinTicker> {
        val symbolsJson = SupportedCoins.all.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ","
        ) { "\"${it.binanceSymbol}\"" }
        val encodedSymbols = URLEncoder.encode(symbolsJson, "UTF-8")
        val json = executeBinanceGet("/api/v3/ticker/24hr?symbols=$encodedSymbols")
        val array = JSONArray(json)
        val result = mutableListOf<CoinTicker>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val binanceSymbol = obj.optString("symbol")
            val def = SupportedCoins.byBinanceSymbol(binanceSymbol) ?: continue
            val lastPrice = obj.optString("lastPrice").toDoubleOrNull() ?: 0.0
            val changePrice = obj.optString("priceChange").toDoubleOrNull() ?: 0.0
            val changePct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
            val high = obj.optString("highPrice").toDoubleOrNull() ?: 0.0
            val low = obj.optString("lowPrice").toDoubleOrNull() ?: 0.0
            val vol = obj.optString("volume").toDoubleOrNull() ?: 0.0
            val quoteVol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
            val closeTime = obj.optLong("closeTime", System.currentTimeMillis())
            result += CoinTicker(
                symbol = def.symbol,
                price = lastPrice,
                change24hRate = changePct / 100.0,
                change24hPrice = changePrice,
                high24h = high,
                low24h = low,
                volume24h = vol,
                quoteVolume24h = quoteVol,
                lastUpdatedMs = closeTime
            )
        }
        return result
    }

    private suspend fun fetchUpbitTickers(): List<CoinTicker> {
        val markets = SupportedCoins.all.joinToString(",") { it.upbitMarket }
        val json = executeGet("https://api.upbit.com/v1/ticker?markets=$markets")
        val array = JSONArray(json)
        val result = mutableListOf<CoinTicker>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val market = obj.optString("market")
            val symbol = market.removePrefix("KRW-")
            result += CoinTicker(
                symbol = symbol,
                price = obj.optDouble("trade_price", 0.0),
                change24hRate = obj.optDouble("signed_change_rate", 0.0),
                change24hPrice = obj.optDouble("signed_change_price", 0.0),
                high24h = obj.optDouble("high_price", 0.0),
                low24h = obj.optDouble("low_price", 0.0),
                volume24h = obj.optDouble("acc_trade_volume_24h", 0.0),
                quoteVolume24h = obj.optDouble("acc_trade_price_24h", 0.0),
                lastUpdatedMs = obj.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return result
    }

    suspend fun fetchFullMarketCatalog(exchange: ExchangeSource): List<MarketSearchItem> =
        withContext(Dispatchers.IO) {
            when (exchange) {
                ExchangeSource.BINANCE -> {
                    val json = executeBinanceGet("/api/v3/ticker/24hr")
                    val array = JSONArray(json)
                    val items = ArrayList<MarketSearchItem>(200)
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val rawSym = obj.optString("symbol")
                        if (!rawSym.endsWith("USDT")) continue
                        val base = rawSym.removeSuffix("USDT")
                        // Skip leveraged tokens or stable-stable pairs with tiny volume
                        if (base.endsWith("UP") || base.endsWith("DOWN") || base.endsWith("BULL") || base.endsWith("BEAR")) {
                            continue
                        }
                        val price = obj.optString("lastPrice").toDoubleOrNull() ?: 0.0
                        val quoteVol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
                        if (price <= 0.0 || quoteVol <= 0.0) continue
                        val pct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
                        val def = SupportedCoins.bySymbol(base)
                        items += MarketSearchItem(
                            symbol = def.symbol,
                            nameKo = def.nameKo,
                            nameEn = def.nameEn,
                            price = price,
                            change24hRate = pct / 100.0,
                            quoteVolume24h = quoteVol,
                            badgeColorHex = def.badgeColorHex
                        )
                    }
                    items.sortedByDescending { it.quoteVolume24h }.take(120)
                }
                ExchangeSource.UPBIT -> {
                    val marketsJson = executeGet("https://api.upbit.com/v1/market/all?isDetails=false")
                    val marketsArr = JSONArray(marketsJson)
                    val nameMap = HashMap<String, Pair<String, String>>()
                    val krwCodes = mutableListOf<String>()
                    for (i in 0 until marketsArr.length()) {
                        val m = marketsArr.getJSONObject(i)
                        val market = m.optString("market")
                        if (!market.startsWith("KRW-")) continue
                        val sym = market.removePrefix("KRW-")
                        krwCodes += market
                        nameMap[sym] = m.optString("korean_name", sym) to m.optString("english_name", sym)
                    }
                    if (krwCodes.isEmpty()) return@withContext emptyList()
                    val items = ArrayList<MarketSearchItem>(krwCodes.size)
                    krwCodes.chunked(90).forEach { chunk ->
                        val tickersJson = executeGet("https://api.upbit.com/v1/ticker?markets=${chunk.joinToString(",")}")
                        val tArr = JSONArray(tickersJson)
                        for (j in 0 until tArr.length()) {
                            val obj = tArr.getJSONObject(j)
                            val sym = obj.optString("market").removePrefix("KRW-")
                            val def = SupportedCoins.bySymbol(sym)
                            val (koName, enName) = nameMap[sym] ?: (def.nameKo to def.nameEn)
                            items += MarketSearchItem(
                                symbol = sym,
                                nameKo = koName,
                                nameEn = enName,
                                price = obj.optDouble("trade_price", 0.0),
                                change24hRate = obj.optDouble("signed_change_rate", 0.0),
                                quoteVolume24h = obj.optDouble("acc_trade_price_24h", 0.0),
                                badgeColorHex = def.badgeColorHex
                            )
                        }
                    }
                    items.sortedByDescending { it.quoteVolume24h }
                }
            }
        }

    /**
     * 봉 데이터. count 를 비우면 지표가 충분히 안정되는 개수를 받는다.
     * - 바이낸스: 한 번에 1000봉(요청 1회). MA99·RSI·MACD 가 처음부터 안정된 값으로 그려진다.
     * - 업비트: 한 번에 200봉까지라 2~4번 나눠 받는다(8·12시간봉은 4시간봉을 묶어 만든다).
     */
    suspend fun fetchCandles(
        exchange: ExchangeSource,
        symbol: String,
        timeframe: Timeframe,
        count: Int? = null,
        before: Long? = null
    ): List<Candle> = withContext(Dispatchers.IO) {
        val coin = SupportedCoins.bySymbol(symbol)
        when (exchange) {
            ExchangeSource.BINANCE ->
                fetchBinanceCandles(coin.binanceSymbol, timeframe.binanceInterval, count ?: BINANCE_DEFAULT_CANDLES, before)
            ExchangeSource.UPBIT ->
                fetchUpbitCandles(coin.upbitMarket, timeframe, count ?: upbitDefaultCount(timeframe), before)
        }
    }

    /**
     * sinceMs 이후의 1분봉. 가격 알림을 15분마다 확인할 때 그 사이 잠깐 닿은 가격도 놓치지 않으려고 쓴다.
     * sinceMs 가 걸친 첫 1분은 알림을 만들기 전 가격이 섞일 수 있어 뺀다.
     */
    suspend fun fetchMinuteCandlesSince(
        exchange: ExchangeSource,
        symbol: String,
        sinceMs: Long
    ): List<Candle> = withContext(Dispatchers.IO) {
        val coin = SupportedCoins.bySymbol(symbol)
        // ponytail: 최대 1000분(약 16시간)까지만 거슬러 본다. 폰이 그보다 오래 꺼져 있었으면 그 앞은 놓친다.
        val count = ((System.currentTimeMillis() - sinceMs) / 60_000L + 2).coerceIn(2, 1000).toInt()
        when (exchange) {
            ExchangeSource.BINANCE -> fetchBinanceCandles(coin.binanceSymbol, "1m", count)
            ExchangeSource.UPBIT -> fetchUpbitPages(coin.upbitMarket, "v1/candles/minutes/1", count, null)
        }.filter { it.timestampMs >= sinceMs }
    }

    private suspend fun fetchBinanceCandles(
        binanceSymbol: String,
        interval: String,
        count: Int,
        before: Long? = null
    ): List<Candle> {
        val end = if (before != null) "&endTime=${before - 1}" else ""
        val json = executeBinanceGet(
            "/api/v3/klines?symbol=$binanceSymbol&interval=$interval&limit=${count.coerceIn(1, 1000)}$end"
        )
        val array = JSONArray(json)
        val list = ArrayList<Candle>(array.length())
        for (i in 0 until array.length()) {
            val item = array.getJSONArray(i)
            // [ openTime, open, high, low, close, volume, closeTime, ... ]
            list += Candle(
                timestampMs = item.optLong(0, 0L),
                open = item.optString(1).toDoubleOrNull() ?: 0.0,
                high = item.optString(2).toDoubleOrNull() ?: 0.0,
                low = item.optString(3).toDoubleOrNull() ?: 0.0,
                close = item.optString(4).toDoubleOrNull() ?: 0.0,
                volume = item.optString(5).toDoubleOrNull() ?: 0.0
            )
        }
        return list.sortedBy { it.timestampMs }
    }

    private fun upbitDefaultCount(timeframe: Timeframe): Int {
        val f = timeframe.upbitAggregationFactor
        val pages = when (f) { 1 -> 2; 2 -> 3; else -> 4 }
        return (pages * UPBIT_PAGE - f) / f
    }

    private suspend fun fetchUpbitCandles(
        market: String,
        timeframe: Timeframe,
        count: Int,
        before: Long? = null
    ): List<Candle> {
        val factor = timeframe.upbitAggregationFactor
        // 묶음 하나가 덜 찬 채로 시작할 수 있어 factor 만큼 더 받는다
        val needBase = (count * factor + factor).coerceAtMost(UPBIT_PAGE * 5)
        val sorted = fetchUpbitPages(market, timeframe.upbitEndpoint, needBase, before)
        if (factor <= 1) return sorted.takeLast(count)

        val groups = sorted.groupBy { timeframe.bucketStart(it.timestampMs) }.entries.sortedBy { it.key }
        return groups
            .filterIndexed { i, g ->
                // 맨 앞 묶음이 덜 찼으면(4시간봉 일부만) 고가·저가가 틀리므로 버린다. 맨 뒤는 진행 중인 봉이라 둔다.
                i == groups.lastIndex || g.value.size >= factor
            }
            .map { (bucketTs, group) ->
                Candle(
                    timestampMs = bucketTs,
                    open = group.first().open,
                    high = group.maxOf { it.high },
                    low = group.minOf { it.low },
                    close = group.last().close,
                    volume = group.sumOf { it.volume }
                )
            }
            .takeLast(count)
    }

    /** 업비트 봉을 200개씩 나눠 받아 시간순으로 돌려준다. */
    private suspend fun fetchUpbitPages(
        market: String,
        endpoint: String,
        needBase: Int,
        before: Long?
    ): List<Candle> {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val raw = ArrayList<Candle>(needBase)
        var cursor = before
        while (raw.size < needBase) {
            val pageSize = (needBase - raw.size).coerceAtMost(UPBIT_PAGE)
            // 업비트 to = 이 시각 이전 캔들(UTC, 미포함)
            val to = if (cursor != null) {
                "&to=" + java.net.URLEncoder.encode(fmt.format(java.util.Date(cursor)) + "Z", "UTF-8")
            } else ""
            val array = JSONArray(
                executeGet("https://api.upbit.com/$endpoint?market=$market&count=$pageSize$to")
            )
            if (array.length() == 0) break
            var oldest = Long.MAX_VALUE
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                // 'timestamp' 는 봉 안 마지막 체결 시각이라 봉 시작 시각이 아니다 → candle_date_time_utc 를 쓴다
                val start = runCatching { fmt.parse(obj.optString("candle_date_time_utc"))!!.time }
                    .getOrElse { obj.optLong("timestamp", 0L) }
                oldest = minOf(oldest, start)
                raw += Candle(
                    timestampMs = start,
                    open = obj.optDouble("opening_price", 0.0),
                    high = obj.optDouble("high_price", 0.0),
                    low = obj.optDouble("low_price", 0.0),
                    close = obj.optDouble("trade_price", 0.0),
                    volume = obj.optDouble("candle_acc_trade_volume", 0.0)
                )
            }
            if (array.length() < pageSize) break
            cursor = oldest
        }
        return raw.distinctBy { it.timestampMs }.sortedBy { it.timestampMs }
    }

    suspend fun fetchOrderBook(
        exchange: ExchangeSource,
        symbol: String
    ): OrderBookState = withContext(Dispatchers.IO) {
        val coin = SupportedCoins.bySymbol(symbol)
        when (exchange) {
            ExchangeSource.BINANCE -> fetchBinanceOrderBook(coin.binanceSymbol)
            ExchangeSource.UPBIT -> fetchUpbitOrderBook(coin.upbitMarket)
        }
    }

    private suspend fun fetchBinanceOrderBook(binanceSymbol: String): OrderBookState {
        val json = executeBinanceGet("/api/v3/depth?symbol=$binanceSymbol&limit=10")
        return parseBinanceDepthJson(JSONObject(json))
    }

    private fun parseBinanceDepthJson(obj: JSONObject): OrderBookState {
        val asksArr = obj.optJSONArray("asks") ?: JSONArray()
        val bidsArr = obj.optJSONArray("bids") ?: JSONArray()
        val rawAsks = mutableListOf<Pair<Double, Double>>()
        val rawBids = mutableListOf<Pair<Double, Double>>()
        for (i in 0 until minOf(asksArr.length(), 10)) {
            val row = asksArr.getJSONArray(i)
            val p = row.optString(0).toDoubleOrNull() ?: 0.0
            val s = row.optString(1).toDoubleOrNull() ?: 0.0
            if (p > 0.0) rawAsks += p to s
        }
        for (i in 0 until minOf(bidsArr.length(), 10)) {
            val row = bidsArr.getJSONArray(i)
            val p = row.optString(0).toDoubleOrNull() ?: 0.0
            val s = row.optString(1).toDoubleOrNull() ?: 0.0
            if (p > 0.0) rawBids += p to s
        }
        return buildOrderBookState(rawAsks, rawBids)
    }

    private suspend fun fetchUpbitOrderBook(market: String): OrderBookState {
        val json = executeGet("https://api.upbit.com/v1/orderbook?markets=$market")
        val array = JSONArray(json)
        if (array.length() == 0) return OrderBookState()
        val units = array.getJSONObject(0).getJSONArray("orderbook_units")
        return parseUpbitOrderBookUnits(units)
    }

    private fun parseUpbitOrderBookUnits(units: JSONArray): OrderBookState {
        val rawAsks = mutableListOf<Pair<Double, Double>>()
        val rawBids = mutableListOf<Pair<Double, Double>>()
        val limit = minOf(units.length(), 10)
        for (i in 0 until limit) {
            val u = units.getJSONObject(i)
            rawAsks += u.optDouble("ask_price", 0.0) to u.optDouble("ask_size", 0.0)
            rawBids += u.optDouble("bid_price", 0.0) to u.optDouble("bid_size", 0.0)
        }
        return buildOrderBookState(rawAsks, rawBids)
    }

    private fun buildOrderBookState(
        rawAsks: List<Pair<Double, Double>>,
        rawBids: List<Pair<Double, Double>>
    ): OrderBookState {
        val sortedAsks = rawAsks.sortedBy { it.first }
        val sortedBids = rawBids.sortedByDescending { it.first }
        val maxSize = maxOf(
            sortedAsks.maxOfOrNull { it.second } ?: 1.0,
            sortedBids.maxOfOrNull { it.second } ?: 1.0,
            1e-9
        )
        val asks = sortedAsks.map { (p, s) ->
            OrderBookEntry(p, s, (s / maxSize).toFloat().coerceIn(0.05f, 1f))
        }
        val bids = sortedBids.map { (p, s) ->
            OrderBookEntry(p, s, (s / maxSize).toFloat().coerceIn(0.05f, 1f))
        }
        val lowestAsk = sortedAsks.firstOrNull()?.first ?: 0.0
        val highestBid = sortedBids.firstOrNull()?.first ?: 0.0
        val spread = if (lowestAsk > 0 && highestBid > 0) (lowestAsk - highestBid).coerceAtLeast(0.0) else 0.0
        val spreadPct = if (lowestAsk > 0) (spread / lowestAsk) * 100.0 else 0.0
        return OrderBookState(
            asks = asks,
            bids = bids,
            spread = spread,
            spreadPercent = spreadPct
        )
    }

    suspend fun fetchRecentTrades(
        exchange: ExchangeSource,
        symbol: String
    ): List<TradeTick> = withContext(Dispatchers.IO) {
        val coin = SupportedCoins.bySymbol(symbol)
        when (exchange) {
            ExchangeSource.BINANCE -> {
                val json = executeBinanceGet("/api/v3/trades?symbol=${coin.binanceSymbol}&limit=25")
                val array = JSONArray(json)
                val trades = ArrayList<TradeTick>(array.length())
                for (i in array.length() - 1 downTo 0) {
                    val obj = array.getJSONObject(i)
                    trades += TradeTick(
                        id = obj.optLong("id", i.toLong()).toString(),
                        price = obj.optString("price").toDoubleOrNull() ?: 0.0,
                        size = obj.optString("qty").toDoubleOrNull() ?: 0.0,
                        isBuy = !obj.optBoolean("isBuyerMaker", false),
                        timestampMs = obj.optLong("time", System.currentTimeMillis())
                    )
                }
                trades
            }
            ExchangeSource.UPBIT -> {
                val json = executeGet(
                    "https://api.upbit.com/v1/trades/ticks?market=${coin.upbitMarket}&count=25"
                )
                val array = JSONArray(json)
                val trades = ArrayList<TradeTick>(array.length())
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    trades += TradeTick(
                        id = obj.optLong("sequential_id", i.toLong()).toString(),
                        price = obj.optDouble("trade_price", 0.0),
                        size = obj.optDouble("trade_volume", 0.0),
                        isBuy = obj.optString("ask_bid") == "BID",
                        timestampMs = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                }
                trades
            }
        }
    }

    suspend fun fetchUsdKrwRateAndBtcCross(): Pair<Double, Pair<Double, Double>?> = withContext(Dispatchers.IO) {
        coroutineScope {
            val fxDeferred = async {
                runCatching {
                    val json = executeGet("https://open.er-api.com/v6/latest/USD")
                    JSONObject(json).getJSONObject("rates").optDouble("KRW", 0.0)
                }.getOrDefault(0.0)
            }
            val upbitBtcDeferred = async {
                runCatching {
                    val json = executeGet("https://api.upbit.com/v1/ticker?markets=KRW-BTC")
                    JSONArray(json).getJSONObject(0).optDouble("trade_price", 0.0)
                }.getOrDefault(0.0)
            }
            val binanceBtcDeferred = async {
                runCatching {
                    val json = executeBinanceGet("/api/v3/ticker/price?symbol=BTCUSDT")
                    JSONObject(json).optString("price").toDoubleOrNull() ?: 0.0
                }.getOrDefault(0.0)
            }
            val fx = fxDeferred.await()
            val upbitBtc = upbitBtcDeferred.await()
            val binanceBtc = binanceBtcDeferred.await()
            val cross = if (upbitBtc > 0.0 && binanceBtc > 0.0) upbitBtc to binanceBtc else null
            fx to cross
        }
    }

    suspend fun fetchSingleTicker(
        exchange: ExchangeSource,
        symbol: String
    ): CoinTicker? = withContext(Dispatchers.IO) {
        val coin = SupportedCoins.bySymbol(symbol)
        runCatching {
            when (exchange) {
                ExchangeSource.BINANCE -> {
                    val json = executeBinanceGet("/api/v3/ticker/24hr?symbol=${coin.binanceSymbol}")
                    val obj = JSONObject(json)
                    CoinTicker(
                        symbol = coin.symbol,
                        price = obj.optString("lastPrice").toDoubleOrNull() ?: 0.0,
                        change24hRate = (obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0) / 100.0,
                        change24hPrice = obj.optString("priceChange").toDoubleOrNull() ?: 0.0,
                        high24h = obj.optString("highPrice").toDoubleOrNull() ?: 0.0,
                        low24h = obj.optString("lowPrice").toDoubleOrNull() ?: 0.0,
                        volume24h = obj.optString("volume").toDoubleOrNull() ?: 0.0,
                        quoteVolume24h = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0,
                        lastUpdatedMs = obj.optLong("closeTime", System.currentTimeMillis())
                    )
                }
                ExchangeSource.UPBIT -> {
                    val json = executeGet("https://api.upbit.com/v1/ticker?markets=${coin.upbitMarket}")
                    val obj = JSONArray(json).getJSONObject(0)
                    CoinTicker(
                        symbol = coin.symbol,
                        price = obj.optDouble("trade_price", 0.0),
                        change24hRate = obj.optDouble("signed_change_rate", 0.0),
                        change24hPrice = obj.optDouble("signed_change_price", 0.0),
                        high24h = obj.optDouble("high_price", 0.0),
                        low24h = obj.optDouble("low_price", 0.0),
                        volume24h = obj.optDouble("acc_trade_volume_24h", 0.0),
                        quoteVolume24h = obj.optDouble("acc_trade_price_24h", 0.0),
                        lastUpdatedMs = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                }
            }
        }.getOrNull()
    }

    fun observeRealTimeStream(
        exchange: ExchangeSource,
        activeSymbol: String
    ): Flow<StreamEvent> = callbackFlow {
        val activeCoin = SupportedCoins.bySymbol(activeSymbol)
        val url = when (exchange) {
            ExchangeSource.BINANCE -> {
                val activePair = activeCoin.binanceSymbol.lowercase()
                val tickerStreams = (SupportedCoins.all.map { it.binanceSymbol.lowercase() } + activePair)
                    .distinct()
                    .joinToString("/") { "${it}@ticker" }
                val streams = "$tickerStreams/${activePair}@aggTrade/${activePair}@depth10@100ms"
                "wss://data-stream.binance.vision/stream?streams=$streams"
            }
            ExchangeSource.UPBIT -> "wss://api.upbit.com/websocket/v1"
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CoinChartAndroid/1.0")
            .build()

        val ws = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (exchange == ExchangeSource.UPBIT) {
                    val allCodes = (SupportedCoins.all.map { it.upbitMarket } + activeCoin.upbitMarket)
                        .distinct()
                        .joinToString(",") { "\"$it\"" }
                    val activeCode = "\"${activeCoin.upbitMarket}\""
                    val subscribePayload =
                        """[{"ticket":"coinchart-live"},{"type":"ticker","codes":[$allCodes]},{"type":"trade","codes":[$activeCode]},{"type":"orderbook","codes":[$activeCode]},{"format":"DEFAULT"}]"""
                    webSocket.send(subscribePayload)
                }
                trySend(StreamEvent.Connected)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleRawMessage(exchange, activeSymbol, bytes.utf8()) { trySend(it) }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleRawMessage(exchange, activeSymbol, text) { trySend(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                trySend(StreamEvent.Disconnected(reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                trySend(StreamEvent.Disconnected(t.message ?: "WebSocket error"))
            }
        })

        awaitClose {
            ws.close(1000, "Flow closed")
        }
    }

    private fun handleRawMessage(
        exchange: ExchangeSource,
        activeSymbol: String,
        raw: String,
        emit: (StreamEvent) -> Unit
    ) {
        runCatching {
            val obj = JSONObject(raw)
            when (exchange) {
                ExchangeSource.BINANCE -> parseBinanceWsMessage(obj, activeSymbol, emit)
                ExchangeSource.UPBIT -> parseUpbitWsMessage(obj, emit)
            }
        }
    }

    private fun parseBinanceWsMessage(
        envelope: JSONObject,
        activeSymbol: String,
        emit: (StreamEvent) -> Unit
    ) {
        val stream = envelope.optString("stream")
        val data = envelope.optJSONObject("data") ?: return

        when {
            stream.endsWith("@ticker") -> {
                val binanceSym = data.optString("s")
                val def = SupportedCoins.byBinanceSymbol(binanceSym) ?: return
                val price = data.optString("c").toDoubleOrNull() ?: return
                val changePrice = data.optString("p").toDoubleOrNull() ?: 0.0
                val changePct = data.optString("P").toDoubleOrNull() ?: 0.0
                val high = data.optString("h").toDoubleOrNull() ?: price
                val low = data.optString("l").toDoubleOrNull() ?: price
                val vol = data.optString("v").toDoubleOrNull() ?: 0.0
                val quoteVol = data.optString("q").toDoubleOrNull() ?: 0.0
                val ts = data.optLong("E", System.currentTimeMillis())

                if (price > 0.0) {
                    emit(
                        StreamEvent.TickerUpdate(
                            CoinTicker(
                                symbol = def.symbol,
                                price = price,
                                change24hRate = changePct / 100.0,
                                change24hPrice = changePrice,
                                high24h = high,
                                low24h = low,
                                volume24h = vol,
                                quoteVolume24h = quoteVol,
                                lastUpdatedMs = ts
                            )
                        )
                    )
                }
            }
            stream.endsWith("@aggTrade") -> {
                val binanceSym = data.optString("s")
                val def = SupportedCoins.byBinanceSymbol(binanceSym) ?: return
                val price = data.optString("p").toDoubleOrNull() ?: return
                val qty = data.optString("q").toDoubleOrNull() ?: return
                val tradeId = data.optLong("a", System.nanoTime()).toString()
                val ts = data.optLong("T", System.currentTimeMillis())
                val isBuyerMaker = data.optBoolean("m", false)
                if (price > 0.0 && qty > 0.0) {
                    emit(
                        StreamEvent.TradeUpdate(
                            symbol = def.symbol,
                            trade = TradeTick(
                                id = tradeId,
                                price = price,
                                size = qty,
                                isBuy = !isBuyerMaker,
                                timestampMs = ts
                            )
                        )
                    )
                }
            }
            stream.contains("@depth") -> {
                val pairPrefix = stream.substringBefore("@").uppercase()
                val def = SupportedCoins.byBinanceSymbol(pairPrefix)
                val sym = def?.symbol ?: activeSymbol
                emit(StreamEvent.OrderBookUpdate(sym, parseBinanceDepthJson(data)))
            }
        }
    }

    private fun parseUpbitWsMessage(obj: JSONObject, emit: (StreamEvent) -> Unit) {
        val type = obj.optString("type")
        val code = obj.optString("code")
        val symbol = code.removePrefix("KRW-")
        if (symbol.isBlank()) return

        when (type) {
            "ticker" -> {
                val ticker = CoinTicker(
                    symbol = symbol,
                    price = obj.optDouble("trade_price", 0.0),
                    change24hRate = obj.optDouble("signed_change_rate", 0.0),
                    change24hPrice = obj.optDouble("signed_change_price", 0.0),
                    high24h = obj.optDouble("high_price", 0.0),
                    low24h = obj.optDouble("low_price", 0.0),
                    volume24h = obj.optDouble("acc_trade_volume_24h", 0.0),
                    quoteVolume24h = obj.optDouble("acc_trade_price_24h", 0.0),
                    lastUpdatedMs = obj.optLong("timestamp", System.currentTimeMillis())
                )
                if (ticker.price > 0.0) emit(StreamEvent.TickerUpdate(ticker))
            }
            "trade" -> {
                val trade = TradeTick(
                    id = obj.optLong("sequential_id", System.nanoTime()).toString(),
                    price = obj.optDouble("trade_price", 0.0),
                    size = obj.optDouble("trade_volume", 0.0),
                    isBuy = obj.optString("ask_bid") == "BID",
                    timestampMs = obj.optLong("timestamp", System.currentTimeMillis())
                )
                if (trade.price > 0.0) emit(StreamEvent.TradeUpdate(symbol, trade))
            }
            "orderbook" -> {
                val units = obj.optJSONArray("orderbook_units") ?: return
                emit(StreamEvent.OrderBookUpdate(symbol, parseUpbitOrderBookUnits(units)))
            }
        }
    }
}
