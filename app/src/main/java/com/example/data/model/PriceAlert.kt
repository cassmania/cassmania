package com.example.data.model

/**
 * 가격 알림 하나. 한 번 울리면 지워진다.
 * checkedUntilMs: 여기까지는 이미 확인했다는 표시. 백그라운드 확인은 이 시각 이후의 고가·저가만 본다.
 */
data class PriceAlert(
    val exchange: ExchangeSource,
    val symbol: String,
    val target: Double,
    val above: Boolean,
    val checkedUntilMs: Long
) {
    /** 같은 알림인지 가리는 값(확인 시각은 빼고 본다) */
    val key: String get() = "${exchange.name}|$symbol|$target|$above"

    fun isHit(low: Double, high: Double): Boolean = if (above) high >= target else low in 0.0..target && low > 0.0

    fun encode(): String = "$key|$checkedUntilMs"

    companion object {
        const val MAX_ALERTS = 30

        fun decode(text: String): PriceAlert? {
            val f = text.split('|')
            if (f.size != 5) return null
            return PriceAlert(
                exchange = ExchangeSource.entries.firstOrNull { it.name == f[0] } ?: return null,
                symbol = f[1],
                target = f[2].toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null,
                above = f[3].toBoolean(),
                checkedUntilMs = f[4].toLongOrNull() ?: return null
            )
        }
    }
}
