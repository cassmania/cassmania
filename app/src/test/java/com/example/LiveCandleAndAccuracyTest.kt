package com.example

import com.example.data.model.Candle
import com.example.data.model.Timeframe
import com.example.ui.mergeLivePrice
import com.example.util.IndicatorBacktest
import com.example.util.TechnicalIndicators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.exp
import kotlin.random.Random

class LiveCandleAndAccuracyTest {
    private fun utc(y: Int, m: Int, d: Int, h: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(y, m - 1, d, h, 0, 0)
        }.timeInMillis

    @Test
    fun weeklyCandleStartsOnMondayUtc() {
        // 2026-12-24 은 목요일. 예전 계산(고정 7일)은 목요일에 새 주봉을 만들었다.
        assertEquals(utc(2026, 12, 21), Timeframe.W1.bucketStart(utc(2026, 12, 24, 15)))
        assertEquals(utc(2026, 12, 21), Timeframe.W1.bucketStart(utc(2026, 12, 21)))
        assertEquals(utc(2026, 12, 28), Timeframe.W1.bucketStart(utc(2026, 12, 28, 1)))
    }

    @Test
    fun monthlyCandleStartsOnFirstDay() {
        assertEquals(utc(2026, 12, 1), Timeframe.MO1.bucketStart(utc(2026, 12, 22, 17)))
        assertEquals(utc(2027, 2, 1), Timeframe.MO1.bucketStart(utc(2027, 2, 28, 23)))
    }

    @Test
    fun hourBucketsAlignToUtcMidnight() {
        assertEquals(utc(2026, 12, 22, 16), Timeframe.H8.bucketStart(utc(2026, 12, 22, 17)))
        assertEquals(utc(2026, 12, 22, 12), Timeframe.H12.bucketStart(utc(2026, 12, 22, 17)))
    }

    @Test
    fun livePriceUpdatesCurrentCandleThenOpensNextOne() {
        val start = utc(2026, 12, 21)
        val list = mutableListOf(Candle(start, 100.0, 105.0, 95.0, 101.0, 10.0))
        mergeLivePrice(list, 110.0, start + 3_600_000L, Timeframe.W1, 1.0)
        assertEquals(1, list.size)
        assertEquals(110.0, list.last().high, 0.0)
        assertEquals(11.0, list.last().volume, 1e-9)
        // 목요일 체결: 예전에는 여기서 엉뚱한 새 봉이 생겼다
        mergeLivePrice(list, 108.0, utc(2026, 12, 24, 3), Timeframe.W1, 1.0)
        assertEquals(1, list.size)
        // 다음 주 월요일 → 새 봉
        mergeLivePrice(list, 107.0, utc(2026, 12, 28, 0) + 1000, Timeframe.W1, 2.0)
        assertEquals(2, list.size)
        assertEquals(utc(2026, 12, 28), list.last().timestampMs)
        assertEquals(108.0, list.last().open, 0.0)
        // 지난 주 시각으로 늦게 온 체결은 현재 봉을 건드리지 않는다
        mergeLivePrice(list, 1.0, utc(2026, 12, 25), Timeframe.W1, 5.0)
        assertEquals(107.0, list.last().close, 0.0)
        assertEquals(2.0, list.last().volume, 1e-9)
    }

    @Test
    fun randomPricesRarelyProduceARecommendation() {
        // 앞날을 알 수 없는 무작위 가격에서는 '추천 지표'가 거의 뜨지 않아야 한다(예전 규칙은 약 16%)
        var flagged = 0
        val runs = 150
        for (seed in 1..runs) {
            val rnd = Random(seed)
            var p = 40_000.0
            val c = (0 until 1000).map { i ->
                val o = p
                val cl = o * exp(rnd.nextDouble(-0.02, 0.0205))
                p = cl
                Candle(i * 3_600_000L, o, maxOf(o, cl) * 1.004, minOf(o, cl) * 0.996, cl, 100.0)
            }
            val r = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), 10, feePct = 0.2)
            if (r.recommended != null) flagged++
        }
        assertTrue("false positives $flagged/$runs", flagged * 100 / runs <= 6)
    }
}
