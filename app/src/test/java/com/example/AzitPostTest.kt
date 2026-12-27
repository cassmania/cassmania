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
    fun postTextHasOnlyTheKeyPoints() {
        val candles = List(200) { i ->
            val p = 100.0 + i % 17 + i * 0.1
            Candle(timestampMs = i * 3_600_000L, open = p, high = p + 2, low = p - 2, close = p + 1, volume = 10.0)
        }
        val reports = AzitPost.TIMEFRAMES.map { tf ->
            tf to IndicatorBriefingEngine.generateReport(
                "ETH", "이더리움", ExchangeSource.BINANCE, tf, null, candles, TechnicalIndicators.calculateAll(candles), null
            )
        }
        val text = AzitPost.postText("이더리움", "\$1,579.12", "2026.12.27 09:30", reports)
        assertTrue(text.startsWith("이더리움 \$1,579.12\n2026.12.27 09:30 기준\n\n🔴 1시간봉: "))
        listOf("🔴 12시간봉: ", "🔴 일봉: ", "강세 ", "보조지표 분석은 사진 참고").forEach { assertTrue(it, it in text) }
        // 지표 설명은 사진으로 대신한다
        listOf("볼린저", "RSI", "스토캐스틱", "슈퍼트렌드").forEach { assertTrue(it, it !in text) }
        assertTrue("${text.length}자", text.length < 500)
        // 사진에 담는 지표 카드가 브리핑 룸에 모두 있어야 한다
        val cards = AzitPost.SHOTS.mapNotNull { it.card } - AzitPost.SUMMARY
        assertEquals(emptyList<String>(), cards - reports.first().second.items.map { it.id }.toSet())
    }

    @Test
    fun photosAreEightWithoutRepeats() {
        assertEquals(
            listOf("코인 가격", "일봉 차트", "12시간봉 차트", "1시간봉 차트", "실시간 종합 브리핑", "지지선·저항선", "이동평균선", "볼린저 밴드"),
            AzitPost.SHOTS.map { it.label }
        )
        assertEquals(8, AzitPost.SHOTS.distinctBy { it.key }.size)
    }
}
