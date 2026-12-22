import com.example.util.BacktestResult
import com.example.util.IndicatorBacktest
import com.example.util.TechnicalIndicators
import com.example.util.wilsonLowerBound

fun tune() {
    data class Cfg(val z: Double, val minS: Int, val halves: Boolean, val fee: Boolean)
    val cfgs = listOf(
        Cfg(2.50, 20, true, true), Cfg(1.96, 20, true, true), Cfg(1.645, 20, true, true),
        Cfg(1.96, 20, false, true), Cfg(1.645, 20, false, false), Cfg(1.96, 15, true, true), Cfg(2.24, 20, true, false)
    )
    fun ok(r: BacktestResult, c: Cfg) = r.samples >= c.minS &&
        wilsonLowerBound(r.hits, r.samples, c.z) > r.baselineRate &&
        (!c.halves || r.stable) && (!c.fee || r.avgReturnPct > 0)
    val sets = mapOf(
        "random" to (1..400).map { syntheticCandles(1000, it) },
        "phi0.2" to (1..300).map { trendingCandles(1000, it, 0.2) },
        "phi0.3" to (1..300).map { trendingCandles(1000, it, 0.3) }
    )
    val reports = sets.mapValues { (_, list) -> list.map { IndicatorBacktest.run(it, TechnicalIndicators.calculateAll(it), 10, 0.2) } }
    for (c in cfgs) {
        val line = reports.entries.joinToString("  ") { (k, rs) ->
            "$k=%.1f%%".format(rs.count { rep -> rep.results.any { ok(it, c) } } * 100.0 / rs.size)
        }
        println("$c  $line")
    }
}
