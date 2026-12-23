package com.example.util

import com.example.data.model.Candle
import kotlin.math.sqrt

/** 지표 하나의 과거 신호 성적. */
data class BacktestResult(
    val name: String,
    val rule: String,
    val samples: Int,
    val hits: Int,
    /** 같은 방향으로 무작위 진입했을 때 기대 적중률(추세 효과 제거용) */
    val baselineRate: Double,
    /** 신호 한 번당 평균 수익률(%). 왕복 수수료를 뺀 값. */
    val avgReturnPct: Double,
    /** 마지막 신호: +1 매수, -1 매도, 0 없음 */
    val lastSignal: Int,
    val lastSignalBarsAgo: Int,
    /** 기간을 앞·뒤 절반으로 나눴을 때 각각의 적중률(표본이 없으면 null). 한쪽에서만 맞았다면 우연일 가능성이 크다. */
    val firstHalfHitRate: Double? = null,
    val secondHalfHitRate: Double? = null,
    val feePct: Double = 0.0
) {
    val hitRate: Double get() = if (samples == 0) 0.0 else hits.toDouble() / samples
    /**
     * 적중률 신뢰 하한(Wilson). 지표 11개를 한꺼번에 비교하므로 우연히 하나가 좋아 보이는 것을 막기 위해
     * 단측 95% 에 본페로니 보정(0.05/11)을 한 z = 2.61 을 쓴다(지표를 더하면 함께 올릴 것). 표본이 적을수록 낮아진다.
     */
    val wilsonLower: Double get() = wilsonLowerBound(hits, samples, Z_ADJUSTED)
    /** 무작위 대비 우위의 보수적 추정치. 순위는 이 값으로 매긴다. */
    val edgeLower: Double get() = if (samples < MIN_SAMPLES) -1.0 else wilsonLower - baselineRate
    val edge: Double get() = hitRate - baselineRate
    /** 앞·뒤 두 기간 모두 무작위보다 잘 맞았는지 */
    val stable: Boolean
        get() = (firstHalfHitRate ?: 0.0) > baselineRate && (secondHalfHitRate ?: 0.0) > baselineRate

    /**
     * 추천해도 되는 지표인지. 네 가지를 모두 넘어야 한다.
     * 1) 표본 20회 이상 2) 보정한 신뢰 하한이 무작위 기준보다 높음
     * 3) 앞·뒤 기간 모두 기준보다 높음 4) 수수료를 빼고도 평균 수익이 플러스
     */
    val reliable: Boolean
        get() = samples >= MIN_SAMPLES && edgeLower > 0.0 && stable && avgReturnPct > 0.0

    companion object {
        const val MIN_SAMPLES = 20
        const val Z_ADJUSTED = 2.61
    }
}

data class BacktestReport(
    val horizon: Int,
    val candleCount: Int,
    val results: List<BacktestResult>
) {
    /** 표본이 충분한 것 중 보수적 우위가 가장 큰 지표(추천 여부와 무관) */
    val best: BacktestResult? get() = results.firstOrNull { it.samples >= BacktestResult.MIN_SAMPLES }
    /** 추천 기준을 모두 넘은 지표. 없으면 null — '믿을 만한 지표 없음'으로 보여 준다. */
    val recommended: BacktestResult? get() = results.firstOrNull { it.reliable }
    /**
     * 추천까지는 못 갔지만 무작위보다 잘 맞았고(표본 20회↑), 앞·뒤 기간 모두 나았고, 수수료 뒤에도 플러스인 지표.
     * 우연일 수 있다는 말과 함께 '후보'로만 보여 준다.
     */
    val candidate: BacktestResult?
        get() = if (recommended != null) null else results.firstOrNull {
            it.samples >= BacktestResult.MIN_SAMPLES && it.edge > 0.0 && it.stable && it.avgReturnPct > 0.0
        }
}

fun wilsonLowerBound(hits: Int, n: Int, z: Double = 1.96): Double {
    if (n == 0) return 0.0
    val p = hits.toDouble() / n
    val z2 = z * z
    val center = p + z2 / (2 * n)
    val margin = z * sqrt(p * (1 - p) / n + z2 / (4.0 * n * n))
    return ((center - margin) / (1 + z2 / n)).coerceAtLeast(0.0)
}

/**
 * 불러온 차트에 지표별 매수·매도 신호를 대입하고, 신호가 난 봉의 종가에서
 * horizon 봉 뒤 종가까지 방향이 맞았는지 채점한다.
 * - 마지막 봉(아직 진행 중)은 신호에도, 채점에도 쓰지 않는다.
 * - 지표는 그 봉까지의 값만으로 계산되므로(미래 값 안 씀) 신호 시점에 실제로 알 수 있던 정보만 쓴다.
 * - 같은 지표의 신호는 horizon 봉 안에 겹치지 않게 건너뛴다(표본 부풀리기 방지).
 * - 기준선: 같은 기간 아무 봉에서나 같은 방향으로 들어갔을 때의 적중률. 가격이 그대로인 경우는
 *   매수·매도 모두 '빗나감'으로 센다(적중 판정과 같은 규칙).
 */
object IndicatorBacktest {

    fun run(
        candles: List<Candle>,
        ind: TechnicalIndicatorData,
        horizon: Int,
        feePct: Double = 0.0
    ): BacktestReport {
        val n = candles.size
        val closes = DoubleArray(n) { candles[it].close }
        val lastClosed = n - 2 // n-1 은 진행 중인 봉
        var up = 0
        var down = 0
        var total = 0
        for (i in 0..(lastClosed - horizon)) {
            total++
            if (closes[i + horizon] > closes[i]) up++
            else if (closes[i + horizon] < closes[i]) down++
        }
        val baseUp = if (total == 0) 0.5 else up.toDouble() / total
        val baseDown = if (total == 0) 0.5 else down.toDouble() / total
        val midIndex = (lastClosed - horizon) / 2

        fun cross(a0: Double?, b0: Double?, a1: Double?, b1: Double?): Int {
            if (a0 == null || b0 == null || a1 == null || b1 == null) return 0
            return when {
                a0 <= b0 && a1 > b1 -> 1
                a0 >= b0 && a1 < b1 -> -1
                else -> 0
            }
        }

        fun crossSeries(a: List<Double?>, b: List<Double?>, i: Int): Int =
            cross(a.getOrNull(i - 1), b.getOrNull(i - 1), a.getOrNull(i), b.getOrNull(i))

        fun crossLevel(a: List<Double?>, level: Double, i: Int): Int =
            cross(a.getOrNull(i - 1), level, a.getOrNull(i), level)

        fun closeCross(b: List<Double?>, i: Int): Int =
            if (i < 1) 0 else cross(closes[i - 1], b.getOrNull(i - 1), closes[i], b.getOrNull(i))

        val macdLine = ind.macd.map { it?.macd }
        val macdSig = ind.macd.map { it?.signal }
        val stK = ind.stochastic.map { it?.k }
        val stD = ind.stochastic.map { it?.d }
        val bbLow = ind.bollinger.map { it?.lower }
        val bbUp = ind.bollinger.map { it?.upper }

        val rules: List<Triple<String, String, (Int) -> Int>> = listOf(
            Triple("MA 7/25 교차", "골든크로스 매수 · 데드크로스 매도") { i -> crossSeries(ind.ma7, ind.ma25, i) },
            Triple("MA 25/99 교차", "중기선이 장기선을 넘으면 매수") { i -> crossSeries(ind.ma25, ind.ma99, i) },
            Triple("MA99 돌파", "종가가 MA99 위로 넘으면 매수") { i -> closeCross(ind.ma99, i) },
            Triple("RSI 30/70", "30 위로 복귀 매수 · 70 아래로 이탈 매도") { i ->
                when {
                    crossLevel(ind.rsi14, 30.0, i) == 1 -> 1
                    crossLevel(ind.rsi14, 70.0, i) == -1 -> -1
                    else -> 0
                }
            },
            Triple("MACD 시그널 교차", "MACD가 시그널선을 넘으면 매수") { i -> crossSeries(macdLine, macdSig, i) },
            Triple("MACD 0선 교차", "MACD가 0 위로 넘으면 매수") { i -> crossLevel(macdLine, 0.0, i) },
            Triple("볼린저 밴드 복귀", "하단 밖에서 안으로 복귀 매수 · 상단은 매도") { i ->
                when {
                    closeCross(bbLow, i) == 1 -> 1
                    closeCross(bbUp, i) == -1 -> -1
                    else -> 0
                }
            },
            Triple("스토캐스틱 과열권 교차", "20 아래 K>D 매수 · 80 위 K<D 매도") { i ->
                val c = crossSeries(stK, stD, i)
                val d = stD.getOrNull(i)
                when {
                    d == null -> 0
                    c == 1 && d < 20.0 -> 1
                    c == -1 && d > 80.0 -> -1
                    else -> 0
                }
            },
            Triple("슈퍼트렌드 전환", "하락에서 상승으로 바뀌면 매수 · 반대면 매도") { i ->
                val a = ind.supertrend.getOrNull(i - 1)
                val b = ind.supertrend.getOrNull(i)
                if (a == null || b == null || a.up == b.up) 0 else if (b.up) 1 else -1
            },
            Triple("CCI ±100 복귀", "-100 위로 복귀 매수 · +100 아래로 이탈 매도") { i ->
                when {
                    crossLevel(ind.cci20, -100.0, i) == 1 -> 1
                    crossLevel(ind.cci20, 100.0, i) == -1 -> -1
                    else -> 0
                }
            },
            Triple("DI 교차 (ADX 20↑)", "추세가 있을 때 +DI가 -DI를 넘으면 매수") { i ->
                val a = ind.adx14.getOrNull(i - 1)
                val b = ind.adx14.getOrNull(i)
                if ((b?.adx ?: 0.0) < 20.0) 0 else cross(a?.plusDi, a?.minusDi, b?.plusDi, b?.minusDi)
            }
        )

        val results = rules.map { (name, desc, signalAt) ->
            var samples = 0
            var hits = 0
            var baseSum = 0.0
            var retSum = 0.0
            var lastSig = 0
            var lastIdx = -1
            var nextAllowed = 1
            var s1 = 0; var h1 = 0; var s2 = 0; var h2 = 0
            for (i in 1..lastClosed) {
                val s = signalAt(i)
                if (s == 0) continue
                lastSig = s
                lastIdx = i
                if (i < nextAllowed || i + horizon > lastClosed) continue
                val r = closes[i + horizon] / closes[i] - 1.0
                val hit = s * r > 0
                samples++
                if (hit) hits++
                if (i <= midIndex) { s1++; if (hit) h1++ } else { s2++; if (hit) h2++ }
                retSum += s * r - feePct / 100.0
                baseSum += if (s > 0) baseUp else baseDown
                nextAllowed = i + horizon
            }
            BacktestResult(
                name = name,
                rule = desc,
                samples = samples,
                hits = hits,
                baselineRate = if (samples == 0) 0.5 else baseSum / samples,
                avgReturnPct = if (samples == 0) 0.0 else retSum / samples * 100.0,
                lastSignal = lastSig,
                lastSignalBarsAgo = if (lastIdx < 0) -1 else (n - 1 - lastIdx),
                firstHalfHitRate = if (s1 == 0) null else h1.toDouble() / s1,
                secondHalfHitRate = if (s2 == 0) null else h2.toDouble() / s2,
                feePct = feePct
            )
        }.sortedWith(
            // 추천 기준을 넘은 것 → 표본이 충분한 것(무작위 대비 적중률 차이 순) → 표본 부족 순
            compareByDescending<BacktestResult> { it.reliable }
                .thenByDescending { it.samples >= BacktestResult.MIN_SAMPLES }
                .thenByDescending { it.edge }
        )

        return BacktestReport(horizon = horizon, candleCount = n, results = results)
    }
}
