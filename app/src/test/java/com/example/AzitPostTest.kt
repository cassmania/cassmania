package com.example

import com.example.azit.AzitPost
import com.example.data.model.Candle
import com.example.data.model.ExchangeSource
import com.example.util.IndicatorBriefingEngine
import com.example.util.TechnicalIndicators
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AzitPostTest {
    private fun at(h: Int, m: Int, day: Int = 10) = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, day, h, m, 0)
    }.timeInMillis

    @Test
    fun nextTimePicksNearestAndRollsOver() {
        val times = listOf(9 * 60, 21 * 60)
        assertEquals(at(9, 0), AzitPost.nextTime(times, at(8, 59)))
        assertEquals(at(21, 0), AzitPost.nextTime(times, at(9, 0)))
        assertEquals(at(9, 0, 11), AzitPost.nextTime(times, at(21, 0)))
        assertNull(AzitPost.nextTime(emptyList(), at(9, 0)))
    }

    @Test
    fun briefingTextHasSummaryAndEveryRequestedIndicator() {
        val candles = List(200) { i ->
            val p = 100.0 + i % 17 + i * 0.1
            Candle(timestampMs = i * 3_600_000L, open = p, high = p + 2, low = p - 2, close = p + 1, volume = 10.0)
        }
        AzitPost.TIMEFRAMES.forEach { tf ->
            val report = IndicatorBriefingEngine.generateReport(
                "BTC", "비트코인", ExchangeSource.BINANCE, tf, null, candles, TechnicalIndicators.calculateAll(candles), null
            )
            val text = AzitPost.briefingText(report, tf)
            assertTrue(text.startsWith("🔴 ${tf.shortLabel.removeSuffix("봉")}봉 ━━━━━━━━━━\n실시간 종합 브리핑 (${tf.shortLabel})"))
            listOf("지지선", "이동평균선", "볼린저 밴드", "RSI", "스토캐스틱", "슈퍼트렌드").forEach { assertTrue(it, "🟥 $it" in text) }
        }
    }

    @Test
    fun photoStampMatchesOnlySameDateAndTime() {
        val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).parse("2026-12-26 16:26")!!.time
        val want = com.example.azit.AzitPostService.photoStamp(time)
        val stamp = { s: String -> com.example.azit.AzitPostService.photoStamp(s) }
        assertEquals(want, stamp("2026. 12. 26. 16:26에 촬영한 사진"))
        assertEquals(want, stamp("2026. 12. 26. 오후 4:26에 촬영한 사진"))
        assertEquals(false, want == stamp("2026. 12. 20. 16:26에 촬영한 사진"))
        assertEquals(null, stamp("미디어 그리드"))
    }

    @Test
    fun postedCardMatchesOnlyThisBriefing() {
        val same = com.example.azit.AzitPostService::sameHead
        val body = { price: String -> "실시간 종합 브리핑 (1시간)\n약세 우위 · 지지선 방어 여부 확인\n현재 비트코인(BTC/USDT) 1시간 기준 가격은 ${price}이며 전체 11개 진단 항목 중 강세 4개, 중립 1개, 약세 6개로 분석됩니다." }
        val text = body("\$48,792.93") + "\n\n■ 지지선"
        assertEquals(true, same(body("\$48,792.93").replace('\n', ' '), text))
        assertEquals(false, same(body("\$49,875.84"), text))
        assertEquals(false, same("", text))
        assertEquals(false, same("", ""))
    }

    @Test
    fun shotsFitAzitLimitAndDefaultIsFour() {
        val shots = com.example.azit.AzitPost.SHOTS
        assertEquals(10, shots.size)
        assertEquals(10, shots.map { it.key }.toSet().size)
        assertEquals(listOf("코인 가격", "1시간 차트", "12시간 차트", "일봉 차트"), shots.filter { it.cards.isEmpty() }.map { it.label })
    }
}
