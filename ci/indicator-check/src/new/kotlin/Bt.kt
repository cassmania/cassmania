import com.example.util.IndicatorBacktest
import com.example.util.TechnicalIndicators

/** 새 판: 앱이 차트 위 한 줄로 보여 주는 결론과 지표별 성적 */
fun backtest(inp: String, h: Int, feePct: Double = 0.2) {
    val c = readCandles(inp)
    val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), h, feePct = feePct)
    println("지표\t표본\t적중\t무작위\t앞절반\t뒷절반\t수수료뺀평균%\t추천")
    r.results.forEach {
        println("${it.name}\t${it.samples}\t%.3f\t%.3f\t%s\t%s\t%.3f\t%s".format(
            it.hitRate, it.baselineRate, it.firstHalfHitRate?.let { v -> "%.3f".format(v) } ?: "-",
            it.secondHalfHitRate?.let { v -> "%.3f".format(v) } ?: "-", it.avgReturnPct, if (it.reliable) "예" else "아니오"))
    }
    val rec = r.recommended
    val cand = r.candidate
    println("화면 문구: " + when {
        rec != null -> "추천 지표 ${rec.name} · 적중 ${(rec.hitRate * 100).toInt()}% (${rec.samples}회, 무작위 ${(rec.baselineRate * 100).toInt()}%)"
        cand != null -> "확정된 추천 없음 · 후보 ${cand.name} ${(cand.hitRate * 100).toInt()}% (${cand.samples}회, 무작위 ${(cand.baselineRate * 100).toInt()}%) — 우연일 수 있어요"
        r.best != null -> "믿을 만한 지표 없음 · 8개 모두 무작위로 들어간 것과 구분되지 않아요"
        else -> "신호가 20회 넘게 나온 지표가 아직 없어요"
    })
}

/** 앞날을 알 수 없는 무작위 가격(동전 던지기)에서 '추천'이 잘못 뜨는 비율. 낮을수록 믿을 만하다. */
fun falsePositiveRate(series: Int, n: Int = 1000) {
    var flagged = 0
    for (seed in 1..series) {
        val c = syntheticCandles(n, seed)
        val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), 10, feePct = 0.2)
        if (r.recommended != null) flagged++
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
        val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), 10, feePct = 0.2)
        if (r.recommended != null) flagged++
    }
    println("추세 강도 phi=$phi 가격 ${series}개 중 추천이 뜬 경우: $flagged (%.1f%%)".format(flagged * 100.0 / series))
}

/** 거래소가 준 봉 시작 시각과, 실시간 체결을 봉에 넣을 때 쓰는 경계 계산이 일치하는지 */
fun bucketCheck(inp: String, tfName: String) {
    val tf = com.example.data.model.Timeframe.valueOf(tfName)
    val c = readCandles(inp)
    val newBad = c.count { tf.bucketStart(it.timestampMs) != it.timestampMs }
    val oldBad = c.count { Math.floorDiv(it.timestampMs, tf.candleMillis) * tf.candleMillis != it.timestampMs }
    println("$tfName ${c.size}봉: 새 경계 계산 불일치 ${newBad}개 · 예전 계산 불일치 ${oldBad}개")
}
