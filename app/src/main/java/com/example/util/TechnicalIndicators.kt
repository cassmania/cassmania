package com.example.util

import com.example.data.model.Candle
import kotlin.math.abs
import kotlin.math.sqrt

data class BollingerPoint(
    val upper: Double,
    val middle: Double,
    val lower: Double
)

/** signal·histogram 은 MACD 선보다 8봉 늦게 시작하므로 그 앞에서는 null */
data class MacdPoint(
    val macd: Double,
    val signal: Double?,
    val histogram: Double?
)

data class StochasticPoint(
    val k: Double,
    val d: Double
)

/** up = 상승 추세(선이 봉 아래), false = 하락 추세(선이 봉 위) */
data class SupertrendPoint(
    val value: Double,
    val up: Boolean
)

/** adx 는 DI 보다 13봉 늦게 시작하므로 그 앞에서는 null */
data class AdxPoint(
    val plusDi: Double,
    val minusDi: Double,
    val adx: Double?
)

data class SupportResistanceLevel(
    val price: Double,
    val isResistance: Boolean,
    val touches: Int,
    val anchorIndices: List<Int>
)

data class TrendlineSegment(
    val anchor1Index: Int,
    val anchor1Price: Double,
    val anchor2Index: Int,
    val anchor2Price: Double,
    val projectedEndIndex: Int,
    val projectedEndPrice: Double,
    val isUptrend: Boolean
) {
    val isSlopePositive: Boolean get() = anchor2Price >= anchor1Price
}

data class PriceStructureData(
    val resistanceLevels: List<SupportResistanceLevel> = emptyList(),
    val supportLevels: List<SupportResistanceLevel> = emptyList(),
    val uptrendLine: TrendlineSegment? = null,
    val downtrendLine: TrendlineSegment? = null
)

enum class IndicatorSignal(val label: String) {
    STRONG_BUY("강세 우위"),
    OVERBOUGHT("과매수 주의"),
    NEUTRAL("중립 횡보"),
    OVERSOLD("과매도 반등권"),
    STRONG_SELL("약세 우위")
}

data class TechnicalIndicatorData(
    val ma7: List<Double?> = emptyList(),
    val ma25: List<Double?> = emptyList(),
    val ma99: List<Double?> = emptyList(),
    val bollinger: List<BollingerPoint?> = emptyList(),
    val rsi14: List<Double?> = emptyList(),
    val macd: List<MacdPoint?> = emptyList(),
    val stochastic: List<StochasticPoint?> = emptyList(),
    val supertrend: List<SupertrendPoint?> = emptyList(),
    val cci20: List<Double?> = emptyList(),
    val adx14: List<AdxPoint?> = emptyList(),
    val priceStructure: PriceStructureData = PriceStructureData(),
    val summarySignal: IndicatorSignal = IndicatorSignal.NEUTRAL
)

object TechnicalIndicators {

    fun calculateAll(candles: List<Candle>): TechnicalIndicatorData {
        if (candles.isEmpty()) return TechnicalIndicatorData()
        val closes = candles.map { it.close }

        val ma7 = sma(closes, 7)
        val ma25 = sma(closes, 25)
        val ma99 = sma(closes, 99)
        val bb = bollingerBands(closes, period = 20, multiplier = 2.0)
        val rsi = rsi(closes, period = 14)
        val macd = macd(closes, fastPeriod = 12, slowPeriod = 26, signalPeriod = 9)
        val stoch = stochastic(candles, kPeriod = 14, smoothK = 3, dPeriod = 3)
        val visibleSlice = candles.takeLast(72)
        val structure = analyzePriceStructure(visibleSlice)

        val signal = evaluateSignal(
            lastClose = closes.last(),
            lastMa7 = ma7.lastOrNull(),
            lastMa25 = ma25.lastOrNull(),
            lastRsi = rsi.lastOrNull(),
            lastMacd = macd.lastOrNull()
        )

        return TechnicalIndicatorData(
            ma7 = ma7,
            ma25 = ma25,
            ma99 = ma99,
            bollinger = bb,
            rsi14 = rsi,
            macd = macd,
            stochastic = stoch,
            supertrend = supertrend(candles),
            cci20 = cci(candles),
            adx14 = adx(candles),
            priceStructure = structure,
            summarySignal = signal
        )
    }

    fun analyzePriceStructure(visibleCandles: List<Candle>): PriceStructureData {
        val n = visibleCandles.size
        if (n < 8) return PriceStructureData()

        val pivotRadius = when {
            n < 18 -> 1
            n < 36 -> 2
            else -> 3
        }

        val maxHigh = visibleCandles.maxOf { it.high }
        val minLow = visibleCandles.minOf { it.low }
        val priceRange = (maxHigh - minLow).coerceAtLeast(1e-9)
        val clusterTolerance = priceRange * 0.032

        val pivotHighs = mutableListOf<Pair<Int, Double>>()
        val pivotLows = mutableListOf<Pair<Int, Double>>()

        for (i in pivotRadius until (n - pivotRadius)) {
            val h = visibleCandles[i].high
            val l = visibleCandles[i].low
            var isHigh = true
            var isLow = true
            var strictlyGreater = false
            var strictlyLess = false

            for (j in (i - pivotRadius)..(i + pivotRadius)) {
                if (j == i) continue
                if (visibleCandles[j].high > h) isHigh = false else if (visibleCandles[j].high < h) strictlyGreater = true
                if (visibleCandles[j].low < l) isLow = false else if (visibleCandles[j].low > l) strictlyLess = true
            }
            if (isHigh && strictlyGreater) pivotHighs += i to h
            if (isLow && strictlyLess) pivotLows += i to l
        }

        val lastPrice = visibleCandles.last().close

        val highClusters = clusterPivots(pivotHighs, clusterTolerance, isResistance = true)
        val lowClusters = clusterPivots(pivotLows, clusterTolerance, isResistance = false)

        // Resistance: prefer levels above current price, sorted closest first (R1, R2)
        val resistances = highClusters
            .filter { it.price >= lastPrice * 0.998 }
            .sortedWith(compareByDescending<SupportResistanceLevel> { it.touches }.thenBy { it.price })
            .take(2)
            .sortedBy { it.price }
            .ifEmpty {
                highClusters.sortedByDescending { it.price }.take(1)
            }

        // Support: prefer levels below current price, sorted closest first (S1, S2)
        val supports = lowClusters
            .filter { it.price <= lastPrice * 1.002 }
            .filter { sup -> resistances.none { abs(it.price - sup.price) < clusterTolerance * 0.5 } }
            .sortedWith(compareByDescending<SupportResistanceLevel> { it.touches }.thenByDescending { it.price })
            .take(2)
            .sortedByDescending { it.price }
            .ifEmpty {
                lowClusters.sortedBy { it.price }.take(1)
            }

        val uptrend = findBestTrendline(
            candles = visibleCandles,
            pivots = pivotLows,
            isUptrend = true,
            tolerance = priceRange * 0.015
        )
        val downtrend = findBestTrendline(
            candles = visibleCandles,
            pivots = pivotHighs,
            isUptrend = false,
            tolerance = priceRange * 0.015
        )

        return PriceStructureData(
            resistanceLevels = resistances,
            supportLevels = supports,
            uptrendLine = uptrend,
            downtrendLine = downtrend
        )
    }

    private fun clusterPivots(
        pivots: List<Pair<Int, Double>>,
        tolerance: Double,
        isResistance: Boolean
    ): List<SupportResistanceLevel> {
        if (pivots.isEmpty()) return emptyList()
        val sorted = pivots.sortedBy { it.second }
        val clusters = mutableListOf<MutableList<Pair<Int, Double>>>()

        for (p in sorted) {
            val match = clusters.lastOrNull()?.let { cluster ->
                val avg = cluster.map { it.second }.average()
                if (abs(p.second - avg) <= tolerance) cluster else null
            }
            if (match != null) {
                match += p
            } else {
                clusters += mutableListOf(p)
            }
        }

        return clusters.map { cluster ->
            SupportResistanceLevel(
                price = cluster.map { it.second }.average(),
                isResistance = isResistance,
                touches = cluster.size,
                anchorIndices = cluster.map { it.first }
            )
        }
    }

    private fun findBestTrendline(
        candles: List<Candle>,
        pivots: List<Pair<Int, Double>>,
        isUptrend: Boolean,
        tolerance: Double
    ): TrendlineSegment? {
        if (pivots.size < 2) return null
        val lastIdx = candles.lastIndex
        val minGap = if (candles.size < 20) 2 else 4

        var bestScore = Double.NEGATIVE_INFINITY
        var bestSegment: TrendlineSegment? = null

        for (a in 0 until pivots.size - 1) {
            val (i1, p1) = pivots[a]
            for (b in (a + 1) until pivots.size) {
                val (i2, p2) = pivots[b]
                if (i2 - i1 < minGap) continue
                if (isUptrend && p2 <= p1) continue
                if (!isUptrend && p2 >= p1) continue

                val slope = (p2 - p1) / (i2 - i1).toDouble()
                val projectedEnd = p1 + slope * (lastIdx - i1)
                if (projectedEnd <= 0.0) continue

                // Count violations and extra pivot touches between i1 and lastIdx
                var violations = 0
                var touchBonuses = 0
                for (k in i1..lastIdx) {
                    val lineVal = p1 + slope * (k - i1)
                    if (isUptrend) {
                        if (candles[k].close < lineVal - tolerance) violations++
                        if (abs(candles[k].low - lineVal) <= tolerance) touchBonuses++
                    } else {
                        if (candles[k].close > lineVal + tolerance) violations++
                        if (abs(candles[k].high - lineVal) <= tolerance) touchBonuses++
                    }
                }

                // Prefer clean lines with wide anchor span, recent second anchor, and multiple touches
                val spanScore = (i2 - i1) * 0.45
                val recencyScore = i2 * 0.35
                val score = (touchBonuses * 4.0) + spanScore + recencyScore - (violations * 6.5)

                if (score > bestScore && violations <= 3) {
                    bestScore = score
                    bestSegment = TrendlineSegment(
                        anchor1Index = i1,
                        anchor1Price = p1,
                        anchor2Index = i2,
                        anchor2Price = p2,
                        projectedEndIndex = lastIdx,
                        projectedEndPrice = projectedEnd,
                        isUptrend = isUptrend
                    )
                }
            }
        }
        return bestSegment
    }

    private fun evaluateSignal(
        lastClose: Double,
        lastMa7: Double?,
        lastMa25: Double?,
        lastRsi: Double?,
        lastMacd: MacdPoint?
    ): IndicatorSignal {
        if (lastRsi != null && lastRsi >= 72.0) return IndicatorSignal.OVERBOUGHT
        if (lastRsi != null && lastRsi <= 28.0) return IndicatorSignal.OVERSOLD

        var score = 0
        if (lastMa7 != null && lastMa25 != null) {
            score += if (lastMa7 > lastMa25) 1 else -1
            score += if (lastClose > lastMa7) 1 else -1
        }
        lastMacd?.histogram?.let { score += if (it >= 0.0) 1 else -1 }
        if (lastRsi != null) {
            if (lastRsi > 55.0) score += 1 else if (lastRsi < 45.0) score -= 1
        }

        return when {
            score >= 2 -> IndicatorSignal.STRONG_BUY
            score <= -2 -> IndicatorSignal.STRONG_SELL
            else -> IndicatorSignal.NEUTRAL
        }
    }

    fun sma(values: List<Double>, period: Int): List<Double?> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val result = ArrayList<Double?>(values.size)
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            result.add(if (i >= period - 1) sum / period else null)
        }
        return result
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        if (values.size < period || period <= 0) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        val multiplier = 2.0 / (period + 1.0)
        var initialSum = 0.0
        for (i in 0 until period) {
            initialSum += values[i]
        }
        var prevEma = initialSum / period
        result[period - 1] = prevEma
        for (i in period until values.size) {
            val current = (values[i] - prevEma) * multiplier + prevEma
            result[i] = current
            prevEma = current
        }
        return result
    }

    fun bollingerBands(
        values: List<Double>,
        period: Int = 20,
        multiplier: Double = 2.0
    ): List<BollingerPoint?> {
        if (values.isEmpty()) return emptyList()
        val result = ArrayList<BollingerPoint?>(values.size)
        for (i in values.indices) {
            if (i < period - 1) {
                result.add(null)
            } else {
                // 창마다 평균을 먼저 구하고 편차를 더하는 2단계 계산(큰 가격에서도 오차가 생기지 않음). 목록 복사 없이 계산.
                var sum = 0.0
                for (j in (i - period + 1)..i) sum += values[j]
                val mean = sum / period
                var sq = 0.0
                for (j in (i - period + 1)..i) {
                    val d = values[j] - mean
                    sq += d * d
                }
                // 트레이딩뷰·TA-Lib 과 같은 모집단 표준편차(나누기 N)
                val stdDev = sqrt(sq / period)
                result.add(
                    BollingerPoint(
                        upper = mean + multiplier * stdDev,
                        middle = mean,
                        lower = mean - multiplier * stdDev
                    )
                )
            }
        }
        return result
    }

    fun rsi(values: List<Double>, period: Int = 14): List<Double?> {
        if (values.size <= period) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = values[i] - values[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = computeRsiValue(avgGain, avgLoss)

        for (i in (period + 1) until values.size) {
            val diff = values[i] - values[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = computeRsiValue(avgGain, avgLoss)
        }
        return result
    }

    private fun computeRsiValue(avgGain: Double, avgLoss: Double): Double {
        if (avgLoss == 0.0) return if (avgGain == 0.0) 50.0 else 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun macd(
        values: List<Double>,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9
    ): List<MacdPoint?> {
        if (values.size < slowPeriod) return List(values.size) { null }
        val fastEma = ema(values, fastPeriod)
        val slowEma = ema(values, slowPeriod)

        val macdSeries = ArrayList<Double>()
        val macdIndices = ArrayList<Int>()
        for (i in values.indices) {
            val f = fastEma[i]
            val s = slowEma[i]
            if (f != null && s != null) {
                macdSeries.add(f - s)
                macdIndices.add(i)
            }
        }

        val signalSeries = ema(macdSeries, signalPeriod)
        val result = MutableList<MacdPoint?>(values.size) { null }
        for (j in macdSeries.indices) {
            val sig = signalSeries[j]
            val m = macdSeries[j]
            result[macdIndices[j]] = MacdPoint(
                macd = m,
                signal = sig,
                histogram = sig?.let { m - it }
            )
        }
        return result
    }

    fun stochastic(
        candles: List<Candle>,
        kPeriod: Int = 14,
        smoothK: Int = 3,
        dPeriod: Int = 3
    ): List<StochasticPoint?> {
        val n = candles.size
        if (n < kPeriod + smoothK + dPeriod) return List(n) { null }
        val rawK = DoubleArray(n) { Double.NaN }
        for (i in (kPeriod - 1) until n) {
            var highest = Double.NEGATIVE_INFINITY
            var lowest = Double.POSITIVE_INFINITY
            for (j in (i - kPeriod + 1)..i) {
                if (candles[j].high > highest) highest = candles[j].high
                if (candles[j].low < lowest) lowest = candles[j].low
            }
            val span = highest - lowest
            // 14봉 동안 가격이 전혀 안 움직이면 TA-Lib 과 같이 0 으로 둔다
            rawK[i] = if (span > 0.0) (((candles[i].close - lowest) / span) * 100.0).coerceIn(0.0, 100.0) else 0.0
        }

        val smoothedK = DoubleArray(n) { Double.NaN }
        for (i in (kPeriod - 1 + smoothK - 1) until n) {
            var sum = 0.0
            for (j in (i - smoothK + 1)..i) sum += rawK[j]
            smoothedK[i] = sum / smoothK
        }

        val result = MutableList<StochasticPoint?>(n) { null }
        for (i in (kPeriod - 1 + smoothK - 1 + dPeriod - 1) until n) {
            var sum = 0.0
            for (j in (i - dPeriod + 1)..i) sum += smoothedK[j]
            result[i] = StochasticPoint(k = smoothedK[i], d = sum / dPeriod)
        }
        return result
    }

    /** 실제 변동폭(TR). 첫 봉은 전날 종가가 없으므로 고가-저가(트레이딩뷰 ta.tr(true) 와 같다). */
    private fun trueRange(candles: List<Candle>): DoubleArray = DoubleArray(candles.size) { i ->
        val c = candles[i]
        if (i == 0) c.high - c.low
        else {
            val pc = candles[i - 1].close
            maxOf(c.high - c.low, abs(c.high - pc), abs(c.low - pc))
        }
    }

    /** 와일더 이동평균(ta.rma). from 부터 period 개의 단순평균으로 시작하고, 그 앞은 NaN. */
    private fun rma(values: DoubleArray, period: Int, from: Int): DoubleArray {
        val out = DoubleArray(values.size) { Double.NaN }
        val seed = from + period - 1
        if (seed >= values.size) return out
        var prev = 0.0
        for (i in from..seed) prev += values[i]
        prev /= period
        out[seed] = prev
        for (i in seed + 1 until values.size) {
            prev = (prev * (period - 1) + values[i]) / period
            out[i] = prev
        }
        return out
    }

    /** CCI: (전형가 - 평균) / (0.015 × 평균편차). 가격이 전혀 안 움직이면 TA-Lib 과 같이 0. */
    fun cci(candles: List<Candle>, period: Int = 20): List<Double?> {
        val tp = DoubleArray(candles.size) { val c = candles[it]; (c.high + c.low + c.close) / 3.0 }
        return List(tp.size) { i ->
            if (i < period - 1) return@List null
            var mean = 0.0
            for (j in (i - period + 1)..i) mean += tp[j]
            mean /= period
            var dev = 0.0
            for (j in (i - period + 1)..i) dev += abs(tp[j] - mean)
            dev /= period
            if (dev == 0.0) 0.0 else (tp[i] - mean) / (0.015 * dev)
        }
    }

    /**
     * 슈퍼트렌드. 트레이딩뷰 ta.supertrend(3, 10) 공식 그대로:
     * 밴드는 직전 종가가 넘지 않는 한 유리한 쪽으로만 움직이고, 종가가 반대쪽 밴드를 넘으면 방향이 바뀐다.
     */
    fun supertrend(candles: List<Candle>, period: Int = 10, multiplier: Double = 3.0): List<SupertrendPoint?> {
        val n = candles.size
        val result = MutableList<SupertrendPoint?>(n) { null }
        val atr = rma(trueRange(candles), period, 0)
        var upper = 0.0
        var lower = 0.0
        var up = false
        for (i in (period - 1) until n) {
            val c = candles[i]
            val mid = (c.high + c.low) / 2.0
            var u = mid + multiplier * atr[i]
            var l = mid - multiplier * atr[i]
            if (i >= period) {
                val prevClose = candles[i - 1].close
                if (!(l > lower || prevClose < lower)) l = lower
                if (!(u < upper || prevClose > upper)) u = upper
                up = if (up) c.close >= l else c.close > u
            }
            upper = u
            lower = l
            result[i] = SupertrendPoint(value = if (up) l else u, up = up)
        }
        return result
    }

    /** ADX·DI. 트레이딩뷰 ta.dmi(14, 14) 정의(와일더 평활). */
    fun adx(candles: List<Candle>, period: Int = 14): List<AdxPoint?> {
        val n = candles.size
        val result = MutableList<AdxPoint?>(n) { null }
        if (n <= period) return result
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)
        for (i in 1 until n) {
            val upMove = candles[i].high - candles[i - 1].high
            val downMove = candles[i - 1].low - candles[i].low
            if (upMove > downMove && upMove > 0.0) plusDm[i] = upMove
            if (downMove > upMove && downMove > 0.0) minusDm[i] = downMove
        }
        val tr = rma(trueRange(candles), period, 1)
        val plus = rma(plusDm, period, 1)
        val minus = rma(minusDm, period, 1)
        val dx = DoubleArray(n)
        for (i in period until n) {
            val p = if (tr[i] > 0.0) 100.0 * plus[i] / tr[i] else 0.0
            val m = if (tr[i] > 0.0) 100.0 * minus[i] / tr[i] else 0.0
            dx[i] = if (p + m > 0.0) 100.0 * abs(p - m) / (p + m) else 0.0
            result[i] = AdxPoint(plusDi = p, minusDi = m, adx = null)
        }
        val adx = rma(dx, period, period)
        for (i in (2 * period - 1) until n) result[i] = result[i]!!.copy(adx = adx[i])
        return result
    }
}
