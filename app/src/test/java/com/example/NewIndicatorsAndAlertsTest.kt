package com.example

import com.example.data.model.Candle
import com.example.data.model.ChartLayer
import com.example.data.model.ExchangeSource
import com.example.data.model.PriceAlert
import com.example.data.model.Timeframe
import com.example.ui.components.parsePriceInput
import com.example.ui.components.priceInputText
import com.example.util.TechnicalIndicators
import com.example.util.TimeframeOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewIndicatorsAndAlertsTest {
    private fun path(vararg closes: Double) = closes.mapIndexed { i, c ->
        val o = if (i == 0) c else closes[i - 1]
        Candle(i * 3_600_000L, o, maxOf(o, c) + 1.0, minOf(o, c) - 1.0, c, 10.0)
    }

    private val rise = DoubleArray(150) { 100.0 + it * 2 }
    private val fall = DoubleArray(60) { 398.0 - it * 6 }

    @Test
    fun supertrendFollowsTheTrendAndFlipsOnce() {
        val st = TechnicalIndicators.supertrend(path(*rise, *fall))
        assertNull(st[8])
        assertNotNull(st[9])
        assertTrue(st[149]!!.up)
        assertFalse(st.last()!!.up)
        // 오르는 동안 기준선은 내려가지 않는다
        for (i in 60..149) assertTrue(st[i]!!.value >= st[i - 1]!!.value)
        assertEquals(1, (100 until 210).count { st[it]!!.up != st[it - 1]!!.up })
    }

    @Test
    fun adxSeesDirectionAndStrength() {
        val adx = TechnicalIndicators.adx(path(*rise, *fall))
        assertNull(adx[13])
        assertNull(adx[26]!!.adx)
        assertNotNull(adx[27]!!.adx)
        assertTrue(adx[149]!!.plusDi > adx[149]!!.minusDi && adx[149]!!.adx!! > 40)
        assertTrue(adx.last()!!.minusDi > adx.last()!!.plusDi)
    }

    @Test
    fun flatPricesDoNotProduceNaN() {
        val flat = List(120) { Candle(it * 3_600_000L, 5.0, 5.0, 5.0, 5.0, 0.0) }
        val ind = TechnicalIndicators.calculateAll(flat)
        assertEquals(0.0, ind.cci20.last()!!, 0.0)
        assertEquals(0.0, ind.adx14.last()!!.adx!!, 0.0)
        assertFalse(ind.supertrend.last()!!.value.isNaN())
    }

    @Test
    fun shortHistoryIsSafe() {
        for (n in 0..40) {
            val ind = TechnicalIndicators.calculateAll(path(*DoubleArray(n) { 10.0 + it % 3 }))
            if (n > 0) assertEquals(n, ind.supertrend.size)
        }
    }

    @Test
    fun macdLineStartsBeforeItsSignal() {
        val macd = TechnicalIndicators.macd(rise.toList())
        assertNull(macd[24])
        assertNotNull(macd[25])
        assertNull(macd[32]!!.signal)
        assertNotNull(macd[33]!!.signal)
        assertNotNull(macd[33]!!.histogram)
    }

    @Test
    fun overviewAgreesWithClearTrends() {
        val up = TimeframeOverview.statusOf(Timeframe.D1, TechnicalIndicators.calculateAll(path(*rise)))
        assertEquals(1, up.overall)
        val none = TimeframeOverview.statusOf(Timeframe.D1, TechnicalIndicators.calculateAll(emptyList()))
        assertEquals(0, none.overall)
    }

    @Test
    fun alertSurvivesStorageAndFiresOnTheRightSide() {
        val a = PriceAlert(ExchangeSource.UPBIT, "PEPE", 0.0123, above = false, checkedUntilMs = 42L)
        assertEquals(a, PriceAlert.decode(a.encode()))
        assertNull(PriceAlert.decode("UPBIT|BTC|abc|true|1"))
        assertNull(PriceAlert.decode("망가진 값"))
        assertTrue(a.isHit(0.0120, 0.0140))
        assertFalse(a.isHit(0.0124, 0.0140))
        assertFalse(a.isHit(0.0, 0.0)) // 빈 시세(0)는 '내려갔다'로 치지 않는다
        val b = a.copy(target = 100.0, above = true)
        assertTrue(b.isHit(90.0, 100.0))
        assertFalse(b.isHit(90.0, 99.9))
    }

    @Test
    fun priceInputRoundTrips() {
        assertEquals("104512", priceInputText(104511.7))
        assertEquals("0.000012346", priceInputText(0.0000123456))
        assertEquals(104512.5, parsePriceInput(" 104,512.5 ")!!, 0.0)
        assertNull(parsePriceInput("0"))
        assertNull(parsePriceInput("NaN"))
        assertNull(parsePriceInput("천원"))
    }

    @Test
    fun layerKeysStayCompatibleWithVersion11() {
        // 1.1 에서 저장한 설정이 업데이트 뒤에도 그대로 읽혀야 한다
        val keys = ChartLayer.entries.map { it.prefKey }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(
            keys.containsAll(
                listOf(
                    "show_ma", "show_bollinger", "show_volume", "show_rsi", "show_macd",
                    "show_stochastic", "show_support_resistance", "show_trendlines"
                )
            )
        )
    }
}
