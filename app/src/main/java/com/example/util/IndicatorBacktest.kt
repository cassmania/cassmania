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
    val avgReturnPct: Double,
    /** 마지막 신호: +1 매수, -1 매도, 0 없음 */
    val lastSignal: Int,
    val lastSignalBarsAgo: Int
) {
    val hitRate: Double get() = if (samples == 0) 0.0 else hits.toDouble() / samples
    /** 적중률 95% 신뢰구간 하한(Wilson). 표본이 적을수록 낮아진다. */
    val wilsonLower: Double get() = wilsonLowerBound(hits, samples)
    /** 무작위 대비 우위의 보수적 추정치. 순위는 이 값으로 매긴다. */
    val edgeLower: Double get() = if (samples < MIN_SAMPLES) -1.0 else wilsonLower - baselineRate
    val edge: Double get() = hitRate - baselineRate
    val reliable: Boolean get() = samples >= MIN_SAMPLES && edgeLower > 0.0

    companion object {
        const val MIN_SAMPLES = 8
    }
}

data class BacktestReport(
    val horizon: Int,
    val candleCount: Int,
    val results: List<BacktestResult>
) {
    val best: BacktestResult? get() = results.firstOrNull { it.samples >= BacktestResult.MIN_SAMPLES }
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
 * - 마지막 봉(아직 진행 중)은 신호에 쓰지 않는다.
 * - 같은 지표의 신호는 horizon 봉 안에 겹치지 않게 건너뛴다(표본 부풀리기 방지).
 * - 기준선: 같은 기간 아무 봉에서나 같은 방향으로 들어갔을 때의 적중률.
 */
object IndicatorBacktest {

    fun run(candles: List<Candle>, ind: TechnicalIndicatorData, horizon: Int): BacktestReport {
        val n = candles.size
        val closes = candles.map { it.close }
        val lastClosed = n - 2 // n-1 은 진행 중인 봉
        var up = 0
        var total = 0
        for (i in 0..(lastClosed - horizon)) {
            total++
            if (closes[i + horizon] > closes[i]) up++
        }
        val baseUp = if (total == 0) 0.5 else up.toDouble() / total

        fun cross(a: List<Double?>, b: List<Double?>, i: Int): Int {
            val a0 = a.getOrNull(i - 1) ?: return 0
            val b0 = b.getOrNull(i - 1) ?: return 0
            val a1 = a.getOrNull(i) ?: return 0
            val b1 = b.getOrNull(i) ?: return 0
            return when {
                a0 <= b0 && a1 > b1 -> 1
                a0 >= b0 && a1 < b1 -> -1
                else -> 0
            }
        }

        val closeD: List<Double?> = closes
        val zero: List<Double?> = List(n) { 0.0 }
        val macdLine = ind.macd.map { it?.macd }
        val macdSig = ind.macd.map { it?.signal }
        val stK = ind.stochastic.map { it?.k }
        val stD = ind.stochastic.map { it?.d }
        val bbLow = ind.bollinger.map { it?.lower }
        val bbUp = ind.bollinger.map { it?.upper }
        val th30: List<Double?> = List(n) { 30.0 }
        val th70: List<Double?> = List(n) { 70.0 }

        val rules: List<Triple<String, String, (Int) -> Int>> = listOf(
            Triple("MA 7/25 교차", "골든크로스 매수 · 데드크로스 매도") { i -> cross(ind.ma7, ind.ma25, i) },
            Triple("MA 25/99 교차", "중기선이 장기선을 넘으면 매수") { i -> cross(ind.ma25, ind.ma99, i) },
            Triple("MA99 돌파", "종가가 MA99 위로 넘으면 매수") { i -> cross(closeD, ind.ma99, i) },
            Triple("RSI 30/70", "30 위로 복귀 매수 · 70 아래로 이탈 매도") { i ->
                when {
                    cross(ind.rsi14, th30, i) == 1 -> 1
                    cross(ind.rsi14, th70, i) == -1 -> -1
                    else -> 0
                }
            },
            Triple("MACD 시그널 교차", "MACD가 시그널선을 넘으면 매수") { i -> cross(macdLine, macdSig, i) },
            Triple("MACD 0선 교차", "MACD가 0 위로 넘으면 매수") { i -> cross(macdLine, zero, i) },
            Triple("볼린저 밴드 복귀", "하단 밖에서 안으로 복귀 매수 · 상단은 매도") { i ->
                when {
                    cross(closeD, bbLow, i) == 1 -> 1
                    cross(closeD, bbUp, i) == -1 -> -1
                    else -> 0
                }
            },
            Triple("스토캐스틱 과열권 교차", "20 아래 K>D 매수 · 80 위 K<D 매도") { i ->
                val c = cross(stK, stD, i)
                val d = stD.getOrNull(i)
                when {
                    d == null -> 0
                    c == 1 && d < 20.0 -> 1
                    c == -1 && d > 80.0 -> -1
                    else -> 0
                }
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
            for (i in 1..lastClosed) {
                val s = signalAt(i)
                if (s == 0) continue
                lastSig = s
                lastIdx = i
                if (i < nextAllowed || i + horizon > lastClosed) continue
                val r = closes[i + horizon] / closes[i] - 1.0
                samples++
                if (s * r > 0) hits++
                retSum += s * r
                baseSum += if (s > 0) baseUp else 1.0 - baseUp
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
                lastSignalBarsAgo = if (lastIdx < 0) -1 else (n - 1 - lastIdx)
            )
        }.sortedWith(compareByDescending<BacktestResult> { it.edgeLower }.thenByDescending { it.edge })

        return BacktestReport(horizon = horizon, candleCount = n, results = results)
    }
}
