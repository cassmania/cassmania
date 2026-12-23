package com.example.data.model

/** roundTripFeePct: 사고팔 때 드는 기본 수수료 합계(%). 바이낸스 현물 0.1%×2, 업비트 원화마켓 0.05%×2 */
enum class ExchangeSource(val displayName: String, val quoteCurrency: String, val roundTripFeePct: Double) {
    BINANCE("Binance", "USDT", 0.2),
    UPBIT("Upbit", "KRW", 0.1)
}

enum class Timeframe(
    val shortLabel: String,
    val binanceInterval: String,
    val upbitEndpoint: String,
    val upbitAggregationFactor: Int,
    val candleMillis: Long
) {
    D1("일봉", "1d", "v1/candles/days", 1, 86_400_000L),
    H12("12시간", "12h", "v1/candles/minutes/240", 3, 43_200_000L),
    H8("8시간", "8h", "v1/candles/minutes/240", 2, 28_800_000L),
    H4("4시간", "4h", "v1/candles/minutes/240", 1, 14_400_000L),
    H1("1시간", "1h", "v1/candles/minutes/60", 1, 3_600_000L),
    W1("주봉", "1w", "v1/candles/weeks", 1, 604_800_000L),
    MO1("월봉", "1M", "v1/candles/months", 1, 2_592_000_000L);

    fun labelFor(@Suppress("UNUSED_PARAMETER") exchange: ExchangeSource): String = shortLabel

    fun effectiveMillis(@Suppress("UNUSED_PARAMETER") exchange: ExchangeSource): Long = candleMillis

    /**
     * 이 시각이 속한 봉의 시작 시각(UTC).
     * 바이낸스·업비트 모두 시간봉·일봉은 UTC 0시 기준, 주봉은 월요일 0시, 월봉은 매달 1일 0시에 시작한다.
     * (예전에는 주봉·월봉도 고정 길이로 나눠 목요일·30일마다 엉뚱한 새 봉이 생겼다)
     */
    fun bucketStart(timestampMs: Long): Long = when (this) {
        W1 -> {
            val day = Math.floorDiv(timestampMs, DAY_MS)
            // 1970-01-01 은 목요일 → (day + 3) mod 7 = 월요일부터 지난 날 수
            (day - Math.floorMod(day + 3, 7L)) * DAY_MS
        }
        MO1 -> {
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
            cal.timeInMillis = timestampMs
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
        else -> Math.floorDiv(timestampMs, candleMillis) * candleMillis
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}

enum class ChartMode {
    CANDLE,
    LINE
}

/**
 * 차트에 겹치거나 아래에 붙이는 지표 하나. 켜고 끄는 버튼·설정·저장이 모두 이 목록을 따라간다
 * (지표를 더할 때 여기 한 줄과 그리는 코드만 더하면 된다).
 */
enum class ChartLayer(
    val prefKey: String,
    val chipLabel: String,
    val settingLabel: String,
    val defaultOn: Boolean
) {
    SUPPORT_RESISTANCE("show_support_resistance", "지지·저항", "지지선 / 저항선 (S·R)", true),
    TRENDLINES("show_trendlines", "추세선", "자동 추세선 (상승·하락)", true),
    MA("show_ma", "MA 7·25·99", "이동평균선 (MA 7 / 25 / 99)", true),
    SUPERTREND("show_supertrend", "슈퍼트렌드", "슈퍼트렌드 (10, 3)", false),
    BOLLINGER("show_bollinger", "볼린저밴드", "볼린저 밴드 (BB 20, 2)", false),
    VOLUME("show_volume", "거래량", "거래량 히스토그램", true),
    RSI("show_rsi", "RSI(14)", "RSI (14) 오실레이터", true),
    MACD("show_macd", "MACD", "MACD (12, 26, 9)", true),
    STOCHASTIC("show_stochastic", "스토캐스틱", "스토캐스틱 (14, 3, 3)", false),
    CCI("show_cci", "CCI(20)", "CCI (20)", false),
    ADX("show_adx", "ADX(14)", "ADX · DI (14) 추세 강도", false);

    companion object {
        val DEFAULTS: Set<ChartLayer> = entries.filter { it.defaultOn }.toSet()
        val OSCILLATORS: Set<ChartLayer> = setOf(RSI, MACD, STOCHASTIC, CCI, ADX)
    }
}

enum class ConnectionStatus {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    POLLING
}

enum class ThemeMode(val label: String) {
    SYSTEM("시스템"),
    LIGHT("라이트"),
    DARK("다크")
}

enum class SortOption(val label: String) {
    DEFAULT("기본순"),
    CHANGE_DESC("상승률순"),
    CHANGE_ASC("하락률순"),
    VOLUME_DESC("거래대금순"),
    PRICE_DESC("가격순")
}

enum class InspectorTab {
    ORDER_BOOK,
    TRADES,
    MARKETS
}

data class CoinDefinition(
    val symbol: String,
    val nameKo: String,
    val nameEn: String,
    val binanceSymbol: String,
    val upbitMarket: String,
    val badgeColorHex: Long
)

object SupportedCoins {
    val coreWatchlist: List<CoinDefinition> = listOf(
        CoinDefinition("BTC", "비트코인", "Bitcoin", "BTCUSDT", "KRW-BTC", 0xFFF7931A),
        CoinDefinition("ETH", "이더리움", "Ethereum", "ETHUSDT", "KRW-ETH", 0xFF627EEA),
        CoinDefinition("SOL", "솔라나", "Solana", "SOLUSDT", "KRW-SOL", 0xFF14F195),
        CoinDefinition("XRP", "리플", "XRP", "XRPUSDT", "KRW-XRP", 0xFF23292F),
        CoinDefinition("BNB", "비앤비", "BNB", "BNBUSDT", "KRW-BNB", 0xFFF3BA2F),
        CoinDefinition("DOGE", "도지코인", "Dogecoin", "DOGEUSDT", "KRW-DOGE", 0xFFC2A633),
        CoinDefinition("ADA", "에이다", "Cardano", "ADAUSDT", "KRW-ADA", 0xFF0033AD),
        CoinDefinition("AVAX", "아발란체", "Avalanche", "AVAXUSDT", "KRW-AVAX", 0xFFE84142),
        CoinDefinition("LINK", "체인링크", "Chainlink", "LINKUSDT", "KRW-LINK", 0xFF2A5ADA),
        CoinDefinition("SUI", "수이", "Sui", "SUIUSDT", "KRW-SUI", 0xFF4DA2FF),
        CoinDefinition("DOT", "폴카닷", "Polkadot", "DOTUSDT", "KRW-DOT", 0xFFE6007A),
        CoinDefinition("TRX", "트론", "TRON", "TRXUSDT", "KRW-TRX", 0xFFFF060A)
    )

    private val extendedCatalog: List<CoinDefinition> = coreWatchlist + listOf(
        CoinDefinition("TON", "톤코인", "Toncoin", "TONUSDT", "KRW-TON", 0xFF0098EA),
        CoinDefinition("SHIB", "시바이누", "Shiba Inu", "SHIBUSDT", "KRW-SHIB", 0xFFFFA409),
        CoinDefinition("PEPE", "페페", "Pepe", "PEPEUSDT", "KRW-PEPE", 0xFF3C9E47),
        CoinDefinition("NEAR", "니어프로토콜", "NEAR Protocol", "NEARUSDT", "KRW-NEAR", 0xFF00C08B),
        CoinDefinition("APT", "앱토스", "Aptos", "APTUSDT", "KRW-APT", 0xFF2ED8A7),
        CoinDefinition("ARB", "아비트럼", "Arbitrum", "ARBUSDT", "KRW-ARB", 0xFF28A0F0),
        CoinDefinition("OP", "옵티미즘", "Optimism", "OPUSDT", "KRW-OP", 0xFFFF0420),
        CoinDefinition("BCH", "비트코인캐시", "Bitcoin Cash", "BCHUSDT", "KRW-BCH", 0xFF0AC18E),
        CoinDefinition("LTC", "라이트코인", "Litecoin", "LTCUSDT", "KRW-LTC", 0xFF345D9D),
        CoinDefinition("UNI", "유니스왑", "Uniswap", "UNIUSDT", "KRW-UNI", 0xFFFF007A),
        CoinDefinition("AAVE", "에이브", "Aave", "AAVEUSDT", "KRW-AAVE", 0xFFB6509E),
        CoinDefinition("ETC", "이더리움클래식", "Ethereum Classic", "ETCUSDT", "KRW-ETC", 0xFF328332),
        CoinDefinition("HBAR", "헤데라", "Hedera", "HBARUSDT", "KRW-HBAR", 0xFF4B5563),
        CoinDefinition("ATOM", "코스모스", "Cosmos", "ATOMUSDT", "KRW-ATOM", 0xFF6F7390),
        CoinDefinition("FIL", "파일코인", "Filecoin", "FILUSDT", "KRW-FIL", 0xFF0090FF),
        CoinDefinition("RENDER", "렌더", "Render", "RENDERUSDT", "KRW-RENDER", 0xFFEF4444),
        CoinDefinition("WLD", "월드코인", "Worldcoin", "WLDUSDT", "KRW-WLD", 0xFF6366F1),
        CoinDefinition("SEI", "세이", "Sei", "SEIUSDT", "KRW-SEI", 0xFF991B1B),
        CoinDefinition("STX", "스택스", "Stacks", "STXUSDT", "KRW-STX", 0xFF5546FF),
        CoinDefinition("ALGO", "알고랜드", "Algorand", "ALGOUSDT", "KRW-ALGO", 0xFF1F2937),
        CoinDefinition("SAND", "샌드박스", "The Sandbox", "SANDUSDT", "KRW-SAND", 0xFF00ADEF),
        CoinDefinition("MANA", "디센트럴랜드", "Decentraland", "MANAUSDT", "KRW-MANA", 0xFFFF2D55),
        CoinDefinition("EOS", "이오스", "EOS", "EOSUSDT", "KRW-EOS", 0xFF4B5563)
    )

    // Kept for backwards compatibility with existing callers
    val all: List<CoinDefinition> get() = coreWatchlist

    private val paletteColors = longArrayOf(
        0xFF0A84FF, 0xFF30D158, 0xFFFF9F0A, 0xFFBF5AF2, 0xFFFF453A, 0xFF5AC8FA, 0xFF64D2FF
    )

    fun bySymbol(symbol: String): CoinDefinition {
        val clean = symbol.uppercase()
        return extendedCatalog.firstOrNull { it.symbol == clean }
            ?: CoinDefinition(
                symbol = clean,
                nameKo = clean,
                nameEn = clean,
                binanceSymbol = "${clean}USDT",
                upbitMarket = "KRW-$clean",
                badgeColorHex = paletteColors[kotlin.math.abs(clean.hashCode()) % paletteColors.size]
            )
    }

    fun byBinanceSymbol(binanceSymbol: String): CoinDefinition? {
        val upper = binanceSymbol.uppercase()
        extendedCatalog.firstOrNull { it.binanceSymbol == upper }?.let { return it }
        if (upper.endsWith("USDT")) {
            return bySymbol(upper.removeSuffix("USDT"))
        }
        return null
    }
}

data class CoinTicker(
    val symbol: String,
    val price: Double,
    val change24hRate: Double,
    val change24hPrice: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val quoteVolume24h: Double,
    val lastUpdatedMs: Long,
    val sparkline: List<Double> = emptyList(),
    val priceDirection: Int = 0
)

data class MarketSearchItem(
    val symbol: String,
    val nameKo: String,
    val nameEn: String,
    val price: Double,
    val change24hRate: Double,
    val quoteVolume24h: Double,
    val badgeColorHex: Long
)

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class OrderBookEntry(
    val price: Double,
    val size: Double,
    val depthRatio: Float
)

data class OrderBookState(
    val asks: List<OrderBookEntry> = emptyList(),
    val bids: List<OrderBookEntry> = emptyList(),
    val spread: Double = 0.0,
    val spreadPercent: Double = 0.0
)

data class TradeTick(
    val id: String,
    val price: Double,
    val size: Double,
    val isBuy: Boolean,
    val timestampMs: Long
)
