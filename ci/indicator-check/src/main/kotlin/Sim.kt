import com.example.data.model.Candle
import com.example.util.TechnicalIndicators

/**
 * 실시간 체결이 몰릴 때 앱이 하는 계산량을 흉내 낸다(같은 이벤트, 같은 지표 코드).
 * - 예전 방식: 체결·시세 한 건마다 봉 목록을 통째로 복사하고 지표 전체를 다시 계산
 * - 새 방식: 0.25초 동안 모았다가 한 번 복사하고 한 번 계산
 * tradesPerSec 는 BTC 기준 보통 20~60, 급등락 때 100 이상.
 */
fun simulate(tradesPerSec: Int, seconds: Int = 60, candles: Int = 1000) {
    val base = syntheticCandles(candles)
    fun runOld(): Pair<Long, Int> {
        var list: List<Candle> = base
        var calcs = 0
        val t0 = System.nanoTime()
        for (s in 0 until seconds) for (k in 0 until tradesPerSec + 1) { // +1 = 고른 종목 시세 1건/초
            val last = list.last()
            val p = last.close * (1 + (k % 7 - 3) * 1e-5)
            list = list.dropLast(1) + last.copy(close = p, high = maxOf(last.high, p), low = minOf(last.low, p))
            TechnicalIndicators.calculateAll(list); calcs++
        }
        return (System.nanoTime() - t0) / 1_000_000 to calcs
    }
    fun runNew(): Pair<Long, Int> {
        var list: List<Candle> = base
        var calcs = 0
        val perFlush = (tradesPerSec + 1) / 4.0
        val t0 = System.nanoTime()
        for (f in 0 until seconds * 4) {
            val work = ArrayList(list)
            var i = 0
            while (i < perFlush) {
                val last = work.last()
                val p = last.close * (1 + (i % 7 - 3) * 1e-5)
                work[work.lastIndex] = last.copy(close = p, high = maxOf(last.high, p), low = minOf(last.low, p)); i++
            }
            list = work
            TechnicalIndicators.calculateAll(list); calcs++
        }
        return (System.nanoTime() - t0) / 1_000_000 to calcs
    }
    runOld(); runNew() // 데우기
    val (oldMs, oldN) = runOld()
    val (newMs, newN) = runNew()
    println("체결 초당 ${tradesPerSec}건 · ${seconds}초 · 봉 ${candles}개: 예전 지표 계산 ${oldN}번 ${oldMs}ms → 새 방식 ${newN}번 ${newMs}ms (PC 자바 기준, 폰은 보통 5~10배 느림)")
}
