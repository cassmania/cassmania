import com.example.util.IndicatorBacktest
import com.example.util.TechnicalIndicators

/** 고치기 전 판: 같은 데이터로 예전 화면 문구가 무엇이었는지 */
fun backtest(inp: String, h: Int, @Suppress("UNUSED_PARAMETER") feePct: Double = 0.2) {
    val c = readCandles(inp)
    val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), h)
    println("지표\t표본\t적중\t기준")
    r.results.forEach { println("${it.name}\t${it.samples}\t%.3f\t%.3f".format(it.hitRate, it.baselineRate)) }
    val best = r.best
    println("화면 문구: " + if (best == null) "(문구 없음)" else
        (if (best.reliable) "추천 지표 " else "우위 약함 · 최선 ") +
            "${best.name} · 적중 ${(best.hitRate * 100).toInt()}% (${best.samples}회, 기준 ${(best.baselineRate * 100).toInt()}%)")
}

/** 앞날을 알 수 없는 무작위 가격(동전 던지기)에서 '추천'이 잘못 뜨는 비율. 낮을수록 믿을 만하다. */
fun falsePositiveRate(series: Int, n: Int = 1000) {
    var flagged = 0
    for (seed in 1..series) {
        val c = syntheticCandles(n, seed)
        val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), 10)
        if (r.best?.reliable == true) flagged++
    }
    println("무작위 가격 ${series}개 중 '추천 지표'가 뜬 경우: $flagged (%.1f%%)".format(flagged * 100.0 / series))
}

/** 실제로 추세가 이어지는 가격(수익률 자기상관 phi)에서 추천이 제대로 뜨는 비율. 높을수록 좋은 지표를 놓치지 않는다. */
fun trendingCandles(n: Int, seed: Int, phi: Double): List<com.example.data.model.Candle> {
    val rnd = kotlin.random.Random(seed)
    var p = 40_000.0
    var prev = 0.0
    return (0 until n).map { i ->
        val shock = rnd.nextDouble(-0.02, 0.02)
        val ret = phi * prev + shock
        prev = ret
        val o = p
        val c = o * kotlin.math.exp(ret)
        val h = maxOf(o, c) * (1 + rnd.nextDouble(0.0, 0.005))
        val l = minOf(o, c) * (1 - rnd.nextDouble(0.0, 0.005))
        p = c
        com.example.data.model.Candle(i * 3_600_000L, o, h, l, c, 100.0)
    }
}

fun detectionRate(series: Int, phi: Double, n: Int = 1000) {
    var flagged = 0
    for (seed in 1..series) {
        val c = trendingCandles(n, seed, phi)
        val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), 10)
        if (r.best?.reliable == true) flagged++
    }
    println("추세 강도 phi=$phi 가격 ${series}개 중 추천이 뜬 경우: $flagged (%.1f%%)".format(flagged * 100.0 / series))
}

fun bucketCheck(@Suppress("UNUSED_PARAMETER") inp: String, @Suppress("UNUSED_PARAMETER") tfName: String) =
    println("(예전 판에는 경계 계산 함수가 없음)")
