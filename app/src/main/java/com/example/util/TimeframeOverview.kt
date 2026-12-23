package com.example.util

import com.example.data.model.Timeframe

/** 한 시간봉의 지금 상태. 1 = 상승, -1 = 하락, 0 = 섞임/알 수 없음 */
data class TimeframeStatus(
    val timeframe: Timeframe,
    val supertrend: Int,
    val movingAverage: Int,
    val macd: Int,
    val rsi: Double?
) {
    /** 셋 중 둘 이상이 같은 쪽일 때만 방향으로 친다 */
    val overall: Int
        get() = when {
            listOf(supertrend, movingAverage, macd).count { it > 0 } >= 2 -> 1
            listOf(supertrend, movingAverage, macd).count { it < 0 } >= 2 -> -1
            else -> 0
        }
}

object TimeframeOverview {
    val TIMEFRAMES = listOf(Timeframe.H1, Timeframe.H4, Timeframe.H12, Timeframe.D1, Timeframe.W1)

    fun statusOf(timeframe: Timeframe, ind: TechnicalIndicatorData): TimeframeStatus {
        val ma7 = ind.ma7.lastOrNull()
        val ma25 = ind.ma25.lastOrNull()
        val ma99 = ind.ma99.lastOrNull()
        return TimeframeStatus(
            timeframe = timeframe,
            supertrend = ind.supertrend.lastOrNull()?.let { if (it.up) 1 else -1 } ?: 0,
            movingAverage = when {
                ma7 == null || ma25 == null || ma99 == null -> 0
                ma7 > ma25 && ma25 > ma99 -> 1
                ma7 < ma25 && ma25 < ma99 -> -1
                else -> 0
            },
            macd = ind.macd.lastOrNull()?.histogram?.let { if (it > 0.0) 1 else if (it < 0.0) -1 else 0 } ?: 0,
            rsi = ind.rsi14.lastOrNull()
        )
    }
}
