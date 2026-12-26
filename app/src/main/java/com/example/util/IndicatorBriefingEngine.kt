package com.example.util

import com.example.data.model.Candle
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.Timeframe
import java.util.Locale
import kotlin.math.abs

enum class BriefingSentiment {
    BULLISH,
    NEUTRAL,
    BEARISH
}

data class IndicatorBriefingItem(
    val id: String,
    val title: String,
    val badgeLabel: String,
    val sentiment: BriefingSentiment,
    val liveValueText: String,
    val interpretationText: String,
    val meaningGuideText: String,
    val gaugeRatio: Float? = null,
    val gaugeLabelLeft: String? = null,
    val gaugeLabelRight: String? = null
) {
    /** 카드의 복사 단추와 아지트 글이 함께 쓰는 문구 */
    fun copyText(): String = "■ $title [$badgeLabel] $liveValueText\n$interpretationText"
}

data class IndicatorBriefingReport(
    val bullishCount: Int,
    val neutralCount: Int,
    val bearishCount: Int,
    val headlineSummary: String,
    val executiveBriefing: String,
    val items: List<IndicatorBriefingItem>
) {
    fun copyText(timeframeLabel: String): String =
        "실시간 종합 브리핑 ($timeframeLabel)\n$headlineSummary\n$executiveBriefing\n강세 $bullishCount / 중립 $neutralCount / 약세 $bearishCount"
}

object IndicatorBriefingEngine {

    fun generateReport(
        symbol: String,
        coinNameKo: String,
        exchange: ExchangeSource,
        timeframe: Timeframe,
        ticker: CoinTicker?,
        candles: List<Candle>,
        indicators: TechnicalIndicatorData,
        kimchiPremiumPercent: Double?
    ): IndicatorBriefingReport {
        val currentPrice = ticker?.price?.takeIf { it > 0.0 }
            ?: candles.lastOrNull()?.close
            ?: 0.0

        val items = mutableListOf<IndicatorBriefingItem>()

        // 1. Support & Resistance Briefing
        val sr = indicators.priceStructure
        val r1 = sr.resistanceLevels.firstOrNull()
        val s1 = sr.supportLevels.firstOrNull()
        val srText = buildString {
            if (r1 != null) append("저항 R1 ${FormatUtils.formatPrice(r1.price, exchange)}")
            if (r1 != null && s1 != null) append("  ·  ")
            if (s1 != null) append("지지 S1 ${FormatUtils.formatPrice(s1.price, exchange)}")
            if (r1 == null && s1 == null) append("피벗 구간 계산 중")
        }
        val (srBadge, srSentiment, srInterp) = when {
            currentPrice > 0.0 && r1 != null && s1 != null -> {
                val distToR1 = ((r1.price - currentPrice) / currentPrice) * 100.0
                val distToS1 = ((currentPrice - s1.price) / currentPrice) * 100.0
                when {
                    distToR1 <= 0.6 -> Triple(
                        "저항선 근접",
                        BriefingSentiment.NEUTRAL,
                        "현재가(${FormatUtils.formatPrice(currentPrice, exchange)})가 1차 저항선 R1(${FormatUtils.formatPrice(r1.price, exchange)}) 바로 아래(${String.format(Locale.US, "+%.2f%%", distToR1)})에 위치해 돌파 여부를 시험 중입니다."
                    )
                    distToS1 <= 0.6 -> Triple(
                        "지지선 테스트",
                        BriefingSentiment.BULLISH,
                        "현재가가 1차 지지선 S1(${FormatUtils.formatPrice(s1.price, exchange)}) 부근(${String.format(Locale.US, "%+.2f%%", -distToS1)})에서 매수 방어력을 확인하고 있습니다."
                    )
                    distToS1 < distToR1 -> Triple(
                        "지지권 안정",
                        BriefingSentiment.BULLISH,
                        "가장 가까운 지지선 S1 대비 +${String.format(Locale.US, "%.2f%%", distToS1)} 위에 있으며, 저항선 R1까지 +${String.format(Locale.US, "%.2f%%", distToR1)} 상승 여력이 남아 있습니다."
                    )
                    else -> Triple(
                        "박스권 상단",
                        BriefingSentiment.NEUTRAL,
                        "지지선 S1(${FormatUtils.formatPrice(s1.price, exchange)})과 저항선 R1(${FormatUtils.formatPrice(r1.price, exchange)}) 사이의 상단 영역에서 등락 중입니다."
                    )
                }
            }
            else -> Triple(
                "구조 분석",
                BriefingSentiment.NEUTRAL,
                "${timeframe.shortLabel} 기준 스윙 고점과 저점의 매물대를 집계해 핵심 가격대를 도출하고 있습니다."
            )
        }
        items += IndicatorBriefingItem(
            id = "sr",
            title = "지지선 · 저항선 (S1·R1)",
            badgeLabel = srBadge,
            sentiment = srSentiment,
            liveValueText = srText,
            interpretationText = srInterp,
            meaningGuideText = "지지선은 과거 매수세가 강하게 유입돼 하락이 멈춘 가격대이며, 저항선은 매도 물량이 집중돼 상승이 막혔던 가격대입니다. 거래량을 동반해 저항선을 돌파하면 추가 상승, 지지선을 이탈하면 추가 하락 압력이 커집니다."
        )

        // 2. Trendlines Briefing
        val upTrend = sr.uptrendLine
        val downTrend = sr.downtrendLine
        val trendValueText = buildString {
            if (upTrend != null) append("상승추세 ${FormatUtils.formatPrice(upTrend.projectedEndPrice, exchange)}")
            if (upTrend != null && downTrend != null) append("  ·  ")
            if (downTrend != null) append("하락추세 ${FormatUtils.formatPrice(downTrend.projectedEndPrice, exchange)}")
            if (upTrend == null && downTrend == null) append("추세선 형성 대기")
        }
        val (trBadge, trSentiment, trInterp) = when {
            upTrend != null && downTrend != null && currentPrice > 0.0 -> {
                val aboveUp = currentPrice >= upTrend.projectedEndPrice
                val aboveDown = currentPrice >= downTrend.projectedEndPrice
                when {
                    aboveUp && aboveDown -> Triple(
                        "하락추세 돌파",
                        BriefingSentiment.BULLISH,
                        "현재가가 하락 추세선(${FormatUtils.formatPrice(downTrend.projectedEndPrice, exchange)})을 상향 돌파했으며 상승 추세선 위에서 강세 구조를 유지 중입니다."
                    )
                    aboveUp -> Triple(
                        "삼각수렴 진행",
                        BriefingSentiment.NEUTRAL,
                        "상승 추세선(${FormatUtils.formatPrice(upTrend.projectedEndPrice, exchange)}) 지지를 받으며 하락 추세선(${FormatUtils.formatPrice(downTrend.projectedEndPrice, exchange)})과 수렴 구간을 형성하고 있습니다."
                    )
                    else -> Triple(
                        "추세선 하회",
                        BriefingSentiment.BEARISH,
                        "현재가가 상승 추세선 아래로 내려와 단기 추세 약화 신호가 관찰됩니다."
                    )
                }
            }
            upTrend != null && currentPrice > 0.0 -> {
                val above = currentPrice >= upTrend.projectedEndPrice
                Triple(
                    if (above) "상승 추세 유지" else "추세 이탈 주의",
                    if (above) BriefingSentiment.BULLISH else BriefingSentiment.BEARISH,
                    if (above) "피벗 저점을 연결한 상승 추세선(${FormatUtils.formatPrice(upTrend.projectedEndPrice, exchange)}) 위에서 저점을 높여가고 있습니다."
                    else "상승 추세선(${FormatUtils.formatPrice(upTrend.projectedEndPrice, exchange)})을 하회해 지지 회복 여부를 확인해야 합니다."
                )
            }
            downTrend != null && currentPrice > 0.0 -> {
                val broke = currentPrice > downTrend.projectedEndPrice
                Triple(
                    if (broke) "추세 반전 시도" else "하락 추세 저항",
                    if (broke) BriefingSentiment.BULLISH else BriefingSentiment.BEARISH,
                    if (broke) "하락 추세선(${FormatUtils.formatPrice(downTrend.projectedEndPrice, exchange)}) 위로 올라서며 하락 압력을 완화하고 있습니다."
                    else "피벗 고점을 이은 하락 추세선(${FormatUtils.formatPrice(downTrend.projectedEndPrice, exchange)}) 아래에서 저항을 받고 있습니다."
                )
            }
            else -> Triple(
                "횡보 구간",
                BriefingSentiment.NEUTRAL,
                "뚜렷한 기울기의 피벗 고·저점 쌍이 아직 적거나 수평 박스권 흐름을 보이고 있습니다."
            )
        }
        items += IndicatorBriefingItem(
            id = "trendline",
            title = "자동 추세선 (상승·하락)",
            badgeLabel = trBadge,
            sentiment = trSentiment,
            liveValueText = trendValueText,
            interpretationText = trInterp,
            meaningGuideText = "상승 추세선은 높아지는 저점(Higher Low)을 연결해 추세 지지력을 보여주며, 하락 추세선은 낮아지는 고점(Lower High)을 연결해 하락 압력선을 보여줍니다. 점선 연장선을 종가 기준으로 돌파/이탈할 때 추세 전환이 확인됩니다."
        )

        // 3. Moving Averages (MA 7 / 25 / 99)
        val ma7 = indicators.ma7.lastOrNull()
        val ma25 = indicators.ma25.lastOrNull()
        val ma99 = indicators.ma99.lastOrNull()
        val maText = buildString {
            if (ma7 != null) append("MA7 ${FormatUtils.formatPrice(ma7, exchange)}")
            if (ma25 != null) append(" · MA25 ${FormatUtils.formatPrice(ma25, exchange)}")
            if (ma99 != null) append(" · MA99 ${FormatUtils.formatPrice(ma99, exchange)}")
            if (isEmpty()) append("데이터 수집 중")
        }
        val (maBadge, maSentiment, maInterp) = when {
            ma7 != null && ma25 != null && ma99 != null -> when {
                ma7 > ma25 && ma25 > ma99 -> Triple(
                    "완전 정배열",
                    BriefingSentiment.BULLISH,
                    "단기(MA7) > 중기(MA25) > 장기(MA99) 순으로 정배열이 완성되어 모든 기간의 매수 평균 단가가 상승 추세를 지지하고 있습니다."
                )
                ma7 < ma25 && ma25 < ma99 -> Triple(
                    "완전 역배열",
                    BriefingSentiment.BEARISH,
                    "단기(MA7) < 중기(MA25) < 장기(MA99) 역배열 상태여서 반등 시 이평선들이 순차적 저항으로 작용할 수 있습니다."
                )
                ma7 > ma25 -> Triple(
                    "단기 골든크로스",
                    BriefingSentiment.BULLISH,
                    "MA7이 MA25를 상회하며 단기 반등 모멘텀이 살아나고 있습니다. 장기선 MA99 돌파 여부가 다음 관건입니다."
                )
                else -> Triple(
                    "단기 데드크로스",
                    BriefingSentiment.BEARISH,
                    "MA7이 MA25 아래로 내려와 단기 조정 흐름이 나타나고 있습니다."
                )
            }
            ma7 != null && ma25 != null -> {
                val up = ma7 >= ma25
                Triple(
                    if (up) "단기 상승 배열" else "단기 하락 배열",
                    if (up) BriefingSentiment.BULLISH else BriefingSentiment.BEARISH,
                    if (up) "MA7이 MA25 위에 위치해 최근 7개 봉의 매수세가 중기 평균을 웃돌고 있습니다."
                    else "MA7이 MA25 아래에 위치해 최근 단기 수급이 약해진 상태입니다."
                )
            }
            else -> Triple("계산 중", BriefingSentiment.NEUTRAL, "이동평균선을 계산할 캔들 수가 부족합니다.")
        }
        items += IndicatorBriefingItem(
            id = "ma",
            title = "이동평균선 (MA 7 · 25 · 99)",
            badgeLabel = maBadge,
            sentiment = maSentiment,
            liveValueText = maText,
            interpretationText = maInterp,
            meaningGuideText = "이동평균선(MA)은 최근 N개 봉의 평균 종가를 이은 추세선입니다. 단기선(7)이 중·장기선(25·99) 위로 올라서는 골든크로스·정배열은 상승 추세, 반대로 아래로 내려가는 데드크로스·역배열은 하락 추세 신호로 해석합니다."
        )

        // 4. Bollinger Bands (20, 2)
        val bb = indicators.bollinger.lastOrNull()
        val bbWidthPct = if (bb != null && bb.middle > 0.0) ((bb.upper - bb.lower) / bb.middle) * 100.0 else 0.0
        val bbPos = if (bb != null && (bb.upper - bb.lower) > 0.0 && currentPrice > 0.0) {
            ((currentPrice - bb.lower) / (bb.upper - bb.lower)).toFloat().coerceIn(0f, 1f)
        } else null
        val bbValueText = if (bb != null) {
            "상단 ${FormatUtils.formatPrice(bb.upper, exchange)} · 중심 ${FormatUtils.formatPrice(bb.middle, exchange)} · 하단 ${FormatUtils.formatPrice(bb.lower, exchange)}"
        } else "계산 중"
        val (bbBadge, bbSentiment, bbInterp) = when {
            bb != null && bbPos != null -> when {
                bbPos >= 0.88f -> Triple(
                    "상단 밴드 과열",
                    BriefingSentiment.BEARISH,
                    "가격이 볼린저 상단(${FormatUtils.formatPrice(bb.upper, exchange)})에 바짝 붙어 단기 과매수 되돌림 또는 강한 밴드 타기(추세 확장) 구간입니다. (밴드폭 ${String.format(Locale.US, "%.1f%%", bbWidthPct)})"
                )
                bbPos <= 0.12f -> Triple(
                    "하단 밴드 지지권",
                    BriefingSentiment.BULLISH,
                    "가격이 볼린저 하단(${FormatUtils.formatPrice(bb.lower, exchange)}) 부근까지 하락해 통계적 저평가·기술적 반등 가능 구간입니다. (밴드폭 ${String.format(Locale.US, "%.1f%%", bbWidthPct)})"
                )
                bbWidthPct < 2.2 -> Triple(
                    "스퀴즈(변동성 응축)",
                    BriefingSentiment.NEUTRAL,
                    "밴드폭이 ${String.format(Locale.US, "%.1f%%", bbWidthPct)}로 좁아진 스퀴즈 상태입니다. 조만간 위아래 큰 방향성 돌파가 나올 가능성이 높습니다."
                )
                bbPos >= 0.5f -> Triple(
                    "중심선 상단 안착",
                    BriefingSentiment.BULLISH,
                    "현재가가 20일 중심선(${FormatUtils.formatPrice(bb.middle, exchange)}) 위에서 안정적으로 추세를 이어가고 있습니다."
                )
                else -> Triple(
                    "중심선 하단 위치",
                    BriefingSentiment.BEARISH,
                    "현재가가 20일 중심선(${FormatUtils.formatPrice(bb.middle, exchange)}) 아래에 있어 중심선 회복 여부가 중요합니다."
                )
            }
            else -> Triple("계산 중", BriefingSentiment.NEUTRAL, "볼린저 밴드 계산을 위해 최소 20개 이상의 캔들이 필요합니다.")
        }
        items += IndicatorBriefingItem(
            id = "bb",
            title = "볼린저 밴드 (BB 20, 2)",
            badgeLabel = bbBadge,
            sentiment = bbSentiment,
            liveValueText = bbValueText,
            interpretationText = bbInterp,
            meaningGuideText = "볼린저 밴드는 20기간 이동평균선 위아래로 표준편차 2배(약 95% 확률 범위)를 표시한 변동성 지표입니다. 밴드가 좁아지는 스퀴즈 이후에는 큰 시세 분출이 자주 발생하며, 중심선(MA20)은 단기 추세의 기준선 역할을 합니다.",
            gaugeRatio = bbPos,
            gaugeLabelLeft = "하단 0%",
            gaugeLabelRight = "상단 100%"
        )

        // 5. RSI (14)
        val rsiVal = indicators.rsi14.lastOrNull()
        val (rsiBadge, rsiSentiment, rsiInterp) = when {
            rsiVal == null -> Triple("계산 중", BriefingSentiment.NEUTRAL, "RSI 계산을 위해 최소 15개 이상의 캔들이 필요합니다.")
            rsiVal >= 70.0 -> Triple(
                "과매수 (≥70)",
                BriefingSentiment.BEARISH,
                "RSI가 ${String.format(Locale.US, "%.1f", rsiVal)}로 과매수 기준(70)을 넘어섰습니다. 매수 탄력이 강하지만 단기 차익실현 매물에 유의해야 합니다."
            )
            rsiVal <= 30.0 -> Triple(
                "과매도 (≤30)",
                BriefingSentiment.BULLISH,
                "RSI가 ${String.format(Locale.US, "%.1f", rsiVal)}로 과매도 기준(30) 이하입니다. 투매가 과도해 기술적 반발 매수세가 유입되기 쉬운 구간입니다."
            )
            rsiVal >= 55.0 -> Triple(
                "강세 모멘텀",
                BriefingSentiment.BULLISH,
                "RSI가 ${String.format(Locale.US, "%.1f", rsiVal)}로 50 기준선 위에서 건강한 매수 우위 흐름을 보여주고 있습니다."
            )
            rsiVal <= 45.0 -> Triple(
                "약세 모멘텀",
                BriefingSentiment.BEARISH,
                "RSI가 ${String.format(Locale.US, "%.1f", rsiVal)}로 50 기준선 아래에 머물러 매도 압력이 우세한 상태입니다."
            )
            else -> Triple(
                "중립 구간",
                BriefingSentiment.NEUTRAL,
                "RSI가 ${String.format(Locale.US, "%.1f", rsiVal)}로 매수·매도 세력이 균형을 이루는 50 부근에 위치합니다."
            )
        }
        items += IndicatorBriefingItem(
            id = "rsi",
            title = "RSI (14) 상대강도지수",
            badgeLabel = rsiBadge,
            sentiment = rsiSentiment,
            liveValueText = rsiVal?.let { "현재 RSI ${String.format(Locale.US, "%.1f", it)} / 100" } ?: "계산 중",
            interpretationText = rsiInterp,
            meaningGuideText = "RSI는 최근 14개 봉 동안의 상승폭과 하락폭 비율을 0~100으로 나타낸 모멘텀 지표입니다. 일반적으로 70 이상은 단기 과열(과매수), 30 이하는 침체(과매도), 50 이상이면 상승 우위로 판단합니다.",
            gaugeRatio = rsiVal?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) },
            gaugeLabelLeft = "0 (과매도 ≤30)",
            gaugeLabelRight = "(과매수 ≥70) 100"
        )

        // 6. MACD (12, 26, 9)
        val macdPoint = indicators.macd.lastOrNull()
        val hist = macdPoint?.histogram
        val prevHist = indicators.macd.getOrNull(indicators.macd.size - 2)?.histogram
        val (macdBadge, macdSentiment, macdInterp) = when {
            hist == null -> Triple("계산 중", BriefingSentiment.NEUTRAL, "MACD(12,26,9)는 최소 35개 이상의 캔들이 필요합니다.")
            prevHist != null && prevHist <= 0.0 && hist > 0.0 -> Triple(
                "골든크로스 발생",
                BriefingSentiment.BULLISH,
                "MACD선(DIF)이 시그널선(DEA)을 상향 돌파하며 히스토그램이 양전환했습니다. 상승 추세 전환의 대표 신호입니다."
            )
            prevHist != null && prevHist >= 0.0 && hist < 0.0 -> Triple(
                "데드크로스 발생",
                BriefingSentiment.BEARISH,
                "MACD선(DIF)이 시그널선(DEA) 아래로 하향 돌파하며 히스토그램이 음전환했습니다. 단기 하락 압력 확대 신호입니다."
            )
            hist >= 0.0 -> Triple(
                "상승 모멘텀 확장",
                BriefingSentiment.BULLISH,
                "히스토그램이 양수(${formatSignedShort(hist)})를 유지해 단기 지수이평이 장기 지수이평보다 강한 상승 탄력을 보이고 있습니다."
            )
            else -> Triple(
                "하락 모멘텀 지속",
                BriefingSentiment.BEARISH,
                "히스토그램이 음수(${formatSignedShort(hist)}) 구간에 있어 매도 모멘텀이 우세합니다."
            )
        }
        items += IndicatorBriefingItem(
            id = "macd",
            title = "MACD (12, 26, 9)",
            badgeLabel = macdBadge,
            sentiment = macdSentiment,
            liveValueText = macdPoint?.let { m ->
                listOfNotNull(
                    "DIF ${formatSignedShort(m.macd)}",
                    m.signal?.let { "DEA ${formatSignedShort(it)}" },
                    m.histogram?.let { "HIST ${formatSignedShort(it)}" }
                ).joinToString(" · ")
            } ?: "계산 중",
            interpretationText = macdInterp,
            meaningGuideText = "MACD는 12기간 EMA와 26기간 EMA의 차이(DIF)를 9기간 시그널선(DEA)과 비교해 추세 방향과 힘의 변화를 측정합니다. 히스토그램이 0선 위로 커질수록 상승 힘이 강해짐을 뜻합니다."
        )

        // 7. Stochastic (14, 3, 3)
        val stoch = indicators.stochastic.lastOrNull()
        val (stBadge, stSentiment, stInterp) = when {
            stoch == null -> Triple("계산 중", BriefingSentiment.NEUTRAL, "스토캐스틱(14,3,3) 계산을 위한 캔들 데이터가 더 필요합니다.")
            stoch.k >= 80.0 && stoch.d >= 80.0 -> Triple(
                "과열권 (≥80)",
                BriefingSentiment.BEARISH,
                "%K(${String.format(Locale.US, "%.1f", stoch.k)})와 %D(${String.format(Locale.US, "%.1f", stoch.d)})가 모두 80 이상 과매수 영역에 있어 단기 숨고르기 가능성이 있습니다."
            )
            stoch.k <= 20.0 && stoch.d <= 20.0 -> Triple(
                "침체권 (≤20)",
                BriefingSentiment.BULLISH,
                "%K(${String.format(Locale.US, "%.1f", stoch.k)})와 %D(${String.format(Locale.US, "%.1f", stoch.d)})가 20 이하 침체권에 진입해 바닥권 반등 시그널이 임박할 수 있습니다."
            )
            stoch.k >= stoch.d -> Triple(
                "%K 상향 교차",
                BriefingSentiment.BULLISH,
                "빠른 %K(${String.format(Locale.US, "%.1f", stoch.k)})가 느린 %D(${String.format(Locale.US, "%.1f", stoch.d)}) 위에 있어 단기 매수 타이밍 우위입니다."
            )
            else -> Triple(
                "%K 하향 교차",
                BriefingSentiment.BEARISH,
                "%K(${String.format(Locale.US, "%.1f", stoch.k)})가 %D(${String.format(Locale.US, "%.1f", stoch.d)}) 아래로 내려가 단기 탄력이 둔화되고 있습니다."
            )
        }
        items += IndicatorBriefingItem(
            id = "stoch",
            title = "스토캐스틱 (14, 3, 3)",
            badgeLabel = stBadge,
            sentiment = stSentiment,
            liveValueText = stoch?.let {
                "%K ${String.format(Locale.US, "%.1f", it.k)} · %D ${String.format(Locale.US, "%.1f", it.d)}"
            } ?: "계산 중",
            interpretationText = stInterp,
            meaningGuideText = "스토캐스틱은 최근 14개 봉의 최고가~최저가 범위에서 현재 종가가 어디에 위치하는지 백분율로 보여줍니다. 20 이하에서 %K가 %D를 상향 돌파할 때 단기 매수, 80 이상에서 하향 돌파할 때 단기 매도 신호로 활용합니다.",
            gaugeRatio = stoch?.let { (it.k / 100.0).toFloat().coerceIn(0f, 1f) },
            gaugeLabelLeft = "0 (침체 ≤20)",
            gaugeLabelRight = "(과열 ≥80) 100"
        )

        // 8. 슈퍼트렌드 (10, 3)
        val st = indicators.supertrend.lastOrNull()
        // 지금 방향이 몇 봉째인지(진행 중인 봉 포함)
        val stAge = if (st == null) 0 else indicators.supertrend.asReversed().takeWhile { it?.up == st.up }.size
        val stDist = if (st != null && st.value > 0.0 && currentPrice > 0.0) abs(currentPrice - st.value) / currentPrice * 100.0 else 0.0
        items += IndicatorBriefingItem(
            id = "supertrend",
            title = "슈퍼트렌드 (10, 3)",
            badgeLabel = when { st == null -> "계산 중"; st.up -> "상승 추세"; else -> "하락 추세" },
            sentiment = when { st == null -> BriefingSentiment.NEUTRAL; st.up -> BriefingSentiment.BULLISH; else -> BriefingSentiment.BEARISH },
            liveValueText = st?.let { "기준선 ${FormatUtils.formatPrice(it.value, exchange)} · ${stAge}봉째 유지" } ?: "계산 중",
            interpretationText = when {
                st == null -> "슈퍼트렌드 계산을 위해 최소 10개 이상의 캔들이 필요합니다."
                st.up -> "현재가가 기준선보다 ${String.format(Locale.US, "%.2f%%", stDist)} 위에 있습니다. 종가가 기준선 아래로 내려가면 하락 추세로 바뀝니다."
                else -> "현재가가 기준선보다 ${String.format(Locale.US, "%.2f%%", stDist)} 아래에 있습니다. 종가가 기준선 위로 올라서면 상승 추세로 바뀝니다."
            },
            meaningGuideText = "슈퍼트렌드는 최근 변동폭(ATR 10)의 3배만큼 떨어진 곳에 그은 추세 기준선입니다. 추세가 이어질 때는 잘 따라가지만, 옆으로 기는 장에서는 방향이 자주 바뀌어 신호가 틀리기 쉽습니다."
        )

        // 9. ADX · DI (14)
        val adxPoint = indicators.adx14.lastOrNull()
        val adxVal = adxPoint?.adx
        val plusWins = adxPoint != null && adxPoint.plusDi >= adxPoint.minusDi
        items += IndicatorBriefingItem(
            id = "adx",
            title = "ADX · DI (14) 추세 강도",
            badgeLabel = when {
                adxVal == null -> "계산 중"
                adxVal < 20.0 -> "추세 약함"
                plusWins -> if (adxVal >= 40.0) "강한 상승 추세" else "상승 추세"
                else -> if (adxVal >= 40.0) "강한 하락 추세" else "하락 추세"
            },
            sentiment = when {
                adxVal == null || adxVal < 20.0 -> BriefingSentiment.NEUTRAL
                plusWins -> BriefingSentiment.BULLISH
                else -> BriefingSentiment.BEARISH
            },
            liveValueText = if (adxPoint != null && adxVal != null) {
                String.format(Locale.US, "ADX %.1f · +DI %.1f · -DI %.1f", adxVal, adxPoint.plusDi, adxPoint.minusDi)
            } else "계산 중",
            interpretationText = when {
                adxVal == null -> "ADX(14)는 최소 28개 이상의 캔들이 필요합니다."
                adxVal < 20.0 -> "ADX가 20 아래라 뚜렷한 추세가 없습니다. 이런 장에서는 이동평균 교차 같은 추세 신호가 자주 틀립니다."
                else -> "ADX ${String.format(Locale.US, "%.1f", adxVal)}로 추세가 있고, ${if (plusWins) "+DI가 -DI보다 높아 상승" else "-DI가 +DI보다 높아 하락"} 쪽 힘이 더 큽니다."
            },
            meaningGuideText = "ADX는 방향과 상관없이 추세의 세기만 잽니다. 20 아래는 추세 없음, 25 위는 추세 있음으로 보고, 방향은 +DI(상승 힘)와 -DI(하락 힘) 중 큰 쪽으로 봅니다.",
            gaugeRatio = adxVal?.let { (it / 60.0).toFloat().coerceIn(0f, 1f) },
            gaugeLabelLeft = "0 (추세 없음)",
            gaugeLabelRight = "(강한 추세) 60"
        )

        // 10. CCI (20)
        val cciVal = indicators.cci20.lastOrNull()
        val cciText = cciVal?.let { String.format(Locale.US, "%.0f", it) }
        items += IndicatorBriefingItem(
            id = "cci",
            title = "CCI (20)",
            badgeLabel = when {
                cciVal == null -> "계산 중"
                cciVal >= 100.0 -> "과열권 (≥100)"
                cciVal <= -100.0 -> "침체권 (≤-100)"
                else -> "보통 범위"
            },
            sentiment = when {
                cciVal == null -> BriefingSentiment.NEUTRAL
                cciVal >= 100.0 -> BriefingSentiment.BEARISH
                cciVal <= -100.0 -> BriefingSentiment.BULLISH
                else -> BriefingSentiment.NEUTRAL
            },
            liveValueText = cciText?.let { "현재 CCI $it" } ?: "계산 중",
            interpretationText = when {
                cciVal == null -> "CCI 계산을 위해 최소 20개 이상의 캔들이 필요합니다."
                cciVal >= 100.0 -> "가격이 최근 20봉 평균보다 평소보다 많이 위에 있습니다($cciText). 되돌림이 나오기 쉽지만, 강한 상승장에서는 오래 머물기도 합니다."
                cciVal <= -100.0 -> "가격이 최근 20봉 평균보다 평소보다 많이 아래에 있습니다($cciText). 반등이 나오기 쉽지만, 강한 하락장에서는 오래 머물기도 합니다."
                else -> "최근 20봉 평균에서 평소 벗어나는 정도 안에 있습니다($cciText)."
            },
            meaningGuideText = "CCI는 지금 가격이 최근 20봉 평균에서 얼마나 벗어났는지를 평소 벗어나는 폭과 비교한 값입니다. 보통 -100~+100 사이에 있고, 그 밖이면 평소와 다른 움직임입니다.",
            gaugeRatio = cciVal?.let { ((it + 200.0) / 400.0).toFloat().coerceIn(0f, 1f) },
            gaugeLabelLeft = "-200",
            gaugeLabelRight = "+200"
        )

        // 11. Volume & Kimchi Premium
        // 진행 중인 봉은 거래량이 덜 찼으므로 마감된 마지막 봉을 그 앞 20봉과 견준다
        // (예전에는 새 봉이 열린 직후 늘 '평균의 0.1배'처럼 나왔다)
        val closed = candles.dropLast(1)
        val volBar = closed.lastOrNull()
        val recentVol = volBar?.volume ?: 0.0
        val avgVol = closed.dropLast(1).takeLast(20).map { it.volume }.average().takeIf { !it.isNaN() } ?: 0.0
        val volRatio = if (avgVol > 0.0) recentVol / avgVol else 1.0
        val volValueText = buildString {
            append("24H ${FormatUtils.formatQuoteVolume(ticker?.quoteVolume24h ?: 0.0, exchange)}")
            if (avgVol > 0.0) append(" · 마감봉 평균대비 ${String.format(Locale.US, "%.1f", volRatio)}배")
            if (kimchiPremiumPercent != null) {
                append(" · 김프 ${FormatUtils.formatSignedPercentValue(kimchiPremiumPercent)}")
            }
        }
        val volSentiment = when {
            volRatio >= 1.5 && volBar != null && volBar.close >= volBar.open -> BriefingSentiment.BULLISH
            volRatio >= 1.5 -> BriefingSentiment.BEARISH
            else -> BriefingSentiment.NEUTRAL
        }
        val volBadge = when {
            volRatio >= 1.8 -> "거래량 급증"
            volRatio >= 1.2 -> "거래 활발"
            else -> "평균 수준"
        }
        val volInterp = buildString {
            append("마지막으로 마감된 캔들의 거래량이 그 앞 20봉 평균 대비 ${String.format(Locale.US, "%.2f", volRatio)}배 수준입니다. ")
            if (kimchiPremiumPercent != null) {
                append("현재 업비트-바이낸스 간 김치 프리미엄은 ${FormatUtils.formatSignedPercentValue(kimchiPremiumPercent)}입니다.")
            }
        }
        items += IndicatorBriefingItem(
            id = "volume",
            title = "거래량 · 김치 프리미엄",
            badgeLabel = volBadge,
            sentiment = volSentiment,
            liveValueText = volValueText,
            interpretationText = volInterp,
            meaningGuideText = "거래량은 가격 움직임의 신뢰도를 검증하는 지표입니다. 평균 대비 1.5배 이상 거래량이 실린 돌파는 신뢰도가 높고, 거래량 없는 등락은 속임수(페이크)일 가능성이 높습니다. 김치 프리미엄은 국내 원화 마켓과 글로벌 USDT 시세의 괴리율입니다."
        )

        val bullCount = items.count { it.sentiment == BriefingSentiment.BULLISH }
        val bearCount = items.count { it.sentiment == BriefingSentiment.BEARISH }
        val neutCount = items.count { it.sentiment == BriefingSentiment.NEUTRAL }

        val headline = when {
            indicators.summarySignal == IndicatorSignal.OVERBOUGHT -> "과매수 과열 주의 · 단기 변동성 대비"
            indicators.summarySignal == IndicatorSignal.OVERSOLD -> "과매도 구간 진입 · 기술적 반등 주시"
            bullCount >= bearCount + 2 -> "강세 우위 · 추세 및 모멘텀 긍정적"
            bearCount >= bullCount + 2 -> "약세 우위 · 지지선 방어 여부 확인"
            else -> "중립 혼조 · 방향성 돌파 대기 구간"
        }

        val executive = buildString {
            append("현재 $coinNameKo($symbol/${exchange.quoteCurrency}) ${timeframe.shortLabel} 기준 ")
            if (currentPrice > 0.0) {
                append("가격은 ${FormatUtils.formatPrice(currentPrice, exchange)}이며 ")
            }
            append("전체 ${items.size}개 진단 항목 중 강세 ${bullCount}개, 중립 ${neutCount}개, 약세 ${bearCount}개로 분석됩니다. ")
            if (r1 != null && s1 != null) {
                append("핵심 저항선 R1(${FormatUtils.formatPrice(r1.price, exchange)})과 지지선 S1(${FormatUtils.formatPrice(s1.price, exchange)})을 기준으로, ")
            }
            if (rsiVal != null) {
                append("RSI(14)는 ${String.format(Locale.US, "%.1f", rsiVal)} 수준을 기록하고 있습니다.")
            }
        }

        return IndicatorBriefingReport(
            bullishCount = bullCount,
            neutralCount = neutCount,
            bearishCount = bearCount,
            headlineSummary = headline,
            executiveBriefing = executive,
            items = items
        )
    }

    private fun formatSignedShort(value: Double): String {
        val sign = if (value > 0) "+" else ""
        return when {
            abs(value) >= 100.0 -> "$sign${String.format(Locale.US, "%.1f", value)}"
            abs(value) >= 1.0 -> "$sign${String.format(Locale.US, "%.2f", value)}"
            else -> "$sign${String.format(Locale.US, "%.4f", value)}"
        }
    }
}
