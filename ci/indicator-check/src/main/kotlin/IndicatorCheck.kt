// 사용법
//   bench                      : 지표 계산 속도(봉 200/1000/5000개) 측정
//   dump <in.csv> <out.csv>    : 봉 CSV(ts,open,high,low,close,volume)로 앱 지표를 계산해 CSV로 저장
//   backtest <in.csv> <h>      : 앱의 적중률 계산 결과를 그대로 출력
import com.example.data.model.Candle
import com.example.util.TechnicalIndicators
import java.io.File
import kotlin.math.exp
import kotlin.random.Random

fun syntheticCandles(n: Int, seed: Int = 7): List<Candle> {
    val rnd = Random(seed)
    var p = 40_000.0
    return (0 until n).map { i ->
        val o = p
        val c = o * exp(rnd.nextDouble(-0.02, 0.0205))
        val h = maxOf(o, c) * (1 + rnd.nextDouble(0.0, 0.01))
        val l = minOf(o, c) * (1 - rnd.nextDouble(0.0, 0.01))
        p = c
        Candle(i * 3_600_000L, o, h, l, c, rnd.nextDouble(10.0, 500.0))
    }
}

fun readCandles(path: String): List<Candle> = File(path).readLines().drop(1).filter { it.isNotBlank() }.map { line ->
    val f = line.split(',')
    Candle(f[0].toLong(), f[1].toDouble(), f[2].toDouble(), f[3].toDouble(), f[4].toDouble(), f[5].toDouble())
}

fun bench() {
    for (n in listOf(200, 1000, 5000)) {
        val c = syntheticCandles(n)
        repeat(200) { TechnicalIndicators.calculateAll(c) } // 데우기
        val iters = if (n >= 5000) 300 else 1000
        val t0 = System.nanoTime()
        repeat(iters) { TechnicalIndicators.calculateAll(c) }
        val us = (System.nanoTime() - t0) / 1000.0 / iters
        println("calculateAll n=$n : %.1f µs/회".format(us))
    }
}

fun dump(inp: String, out: String) {
    val c = readCandles(inp)
    val ind = TechnicalIndicators.calculateAll(c)
    fun d(v: Double?) = v?.toString() ?: ""
    val extra = extraColumns(ind)
    File(out).printWriter().use { w ->
        w.println("ts,ma7,ma25,ma99,bb_up,bb_mid,bb_low,rsi14,macd,macd_sig,macd_hist,stoch_k,stoch_d" + extra.joinToString("") { ",${it.first}" })
        for (i in c.indices) {
            val bb = ind.bollinger.getOrNull(i); val m = ind.macd.getOrNull(i); val s = ind.stochastic.getOrNull(i)
            w.println(listOf(c[i].timestampMs.toString(), d(ind.ma7.getOrNull(i)), d(ind.ma25.getOrNull(i)), d(ind.ma99.getOrNull(i)),
                d(bb?.upper), d(bb?.middle), d(bb?.lower), d(ind.rsi14.getOrNull(i)), d(m?.macd), d(m?.signal), d(m?.histogram),
                d(s?.k), d(s?.d)).joinToString(",") + extra.joinToString("") { "," + d(it.second.getOrNull(i)) })
        }
    }
}

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "bench" -> bench()
        "dump" -> dump(args[1], args[2])
        "fpr" -> falsePositiveRate(args.getOrNull(1)?.toInt() ?: 500)
        "tune" -> tune()
        "sim" -> simulate(args.getOrNull(1)?.toInt() ?: 40)
        "buckets" -> bucketCheck(args[1], args[2])
        "power" -> detectionRate(args.getOrNull(1)?.toInt() ?: 300, args.getOrNull(2)?.toDouble() ?: 0.2)
        "backtest" -> backtest(args[1], args[2].toInt(), args.getOrNull(3)?.toDouble() ?: 0.2)
        else -> println("bench | dump in out | backtest in h")
    }
}
