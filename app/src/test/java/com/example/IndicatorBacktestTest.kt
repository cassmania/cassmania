package com.example

import com.example.data.model.Candle
import com.example.util.IndicatorBacktest
import com.example.util.TechnicalIndicators
import com.example.util.wilsonLowerBound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class IndicatorBacktestTest {
    private fun candles(n: Int) = (0 until n).map { i ->
        val p = 100.0 + 10.0 * sin(i / 8.0)
        Candle(timestampMs = i * 60_000L, open = p, high = p + 1, low = p - 1, close = p, volume = 1.0)
    }

    @Test
    fun wilsonShrinksSmallSamples() {
        assertTrue(wilsonLowerBound(3, 3) < wilsonLowerBound(300, 300))
        assertEquals(0.0, wilsonLowerBound(0, 0), 0.0)
    }

    @Test
    fun scoresEveryRuleWithoutOverlap() {
        val c = candles(600)
        val report = IndicatorBacktest.run(c, TechnicalIndicators.calculateAll(c), horizon = 10)
        assertEquals(11, report.results.size)
        report.results.forEach { r ->
            assertTrue(r.hits <= r.samples)
            // 겹치지 않게 세므로 표본은 (봉 수 / horizon) 을 넘을 수 없다
            assertTrue(r.samples <= 600 / 10)
        }
        // 사인파에서 MA 교차는 추세를 따라가므로 신호가 있어야 한다
        assertTrue(report.results.first { it.name == "MA 7/25 교차" }.samples > 0)
    }
}
