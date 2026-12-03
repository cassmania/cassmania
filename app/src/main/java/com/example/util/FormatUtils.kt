package com.example.util

import com.example.data.model.ExchangeSource
import com.example.data.model.Timeframe
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    private val krwIntFormat = DecimalFormat("#,###")
    private val twoDecFormat = DecimalFormat("#,##0.00")
    private val threeDecFormat = DecimalFormat("#,##0.000")
    private val fourDecFormat = DecimalFormat("0.0000")

    fun formatPrice(price: Double, exchange: ExchangeSource): String {
        if (price <= 0.0) return if (exchange == ExchangeSource.UPBIT) "₩0" else "$0.00"
        return when (exchange) {
            ExchangeSource.UPBIT -> when {
                price >= 100.0 -> "₩${krwIntFormat.format(price)}"
                price >= 1.0 -> "₩${twoDecFormat.format(price)}"
                else -> "₩${fourDecFormat.format(price)}"
            }
            ExchangeSource.BINANCE -> when {
                price >= 100.0 -> "$${twoDecFormat.format(price)}"
                price >= 1.0 -> "$${threeDecFormat.format(price)}"
                else -> "$${fourDecFormat.format(price)}"
            }
        }
    }

    fun formatAxisPrice(price: Double, exchange: ExchangeSource): String {
        if (price <= 0.0) return "0"
        return when (exchange) {
            ExchangeSource.UPBIT -> when {
                price >= 10_000_000.0 -> String.format(Locale.US, "%.1fM", price / 1_000_000.0)
                price >= 1000.0 -> krwIntFormat.format(price)
                price >= 1.0 -> twoDecFormat.format(price)
                else -> fourDecFormat.format(price)
            }
            ExchangeSource.BINANCE -> when {
                price >= 1000.0 -> krwIntFormat.format(price)
                price >= 1.0 -> twoDecFormat.format(price)
                else -> fourDecFormat.format(price)
            }
        }
    }

    fun formatQuoteVolume(quoteVolume: Double, exchange: ExchangeSource): String {
        if (quoteVolume <= 0.0) return "-"
        return when (exchange) {
            ExchangeSource.UPBIT -> when {
                quoteVolume >= 1_000_000_000_000.0 ->
                    String.format(Locale.US, "₩%.2f조", quoteVolume / 1_000_000_000_000.0)
                quoteVolume >= 100_000_000.0 ->
                    String.format(Locale.US, "₩%,.0f억", quoteVolume / 100_000_000.0)
                else ->
                    String.format(Locale.US, "₩%,.0f만", quoteVolume / 10_000.0)
            }
            ExchangeSource.BINANCE -> when {
                quoteVolume >= 1_000_000_000.0 ->
                    String.format(Locale.US, "$%.2fB", quoteVolume / 1_000_000_000.0)
                quoteVolume >= 1_000_000.0 ->
                    String.format(Locale.US, "$%.1fM", quoteVolume / 1_000_000.0)
                else ->
                    String.format(Locale.US, "$%.1fK", quoteVolume / 1_000.0)
            }
        }
    }

    fun formatCoinAmount(amount: Double): String {
        return when {
            amount >= 1000.0 -> String.format(Locale.US, "%,.1f", amount)
            amount >= 1.0 -> String.format(Locale.US, "%.3f", amount)
            else -> String.format(Locale.US, "%.4f", amount)
        }
    }

    fun formatPercent(rate: Double): String {
        val pct = rate * 100.0
        val sign = if (pct > 0.0001) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", pct)}%"
    }

    fun formatSignedPercentValue(percentValue: Double): String {
        val sign = if (percentValue > 0.0001) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", percentValue)}%"
    }

    fun formatChangeAmount(changePrice: Double, exchange: ExchangeSource): String {
        val sign = if (changePrice > 0) "+" else if (changePrice < 0) "-" else ""
        return "$sign${formatPrice(abs(changePrice), exchange)}"
    }

    fun formatCandleTime(timestampMs: Long, timeframe: Timeframe): String {
        val pattern = when (timeframe) {
            Timeframe.MO1 -> "yy/MM"
            Timeframe.W1 -> "yy/MM/dd"
            Timeframe.D1 -> "MM/dd"
            Timeframe.H12, Timeframe.H8, Timeframe.H4, Timeframe.H1 -> "MM/dd HH:mm"
            else -> "HH:mm"
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
    }

    fun formatTradeTime(timestampMs: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
    }
}
