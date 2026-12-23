package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.R
import com.example.alerts.PriceAlerts
import com.example.data.model.CoinTicker
import com.example.data.model.SupportedCoins
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.repository.CryptoRepository
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 즐겨찾기 코인 시세 위젯. 30분마다, 그리고 새로 고침을 누르거나 앱을 닫을 때 갱신한다. */
class PriceWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAsync(context)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) refreshAsync(context) else super.onReceive(context, intent)
    }

    private fun refreshAsync(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REFRESH = "com.example.widget.REFRESH"
        private const val MAX_ROWS = 4

        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PriceWidget::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            val settings = UserPreferencesRepository(context).settingsFlow.first()
            val repository = CryptoRepository()
            // 즐겨찾기 순서: 앱의 기본 목록 순서를 먼저, 그 밖은 이름순
            val order = SupportedCoins.all.map { it.symbol }
            val symbols = settings.favoriteSymbols
                .sortedWith(compareBy({ order.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it }))
                .take(MAX_ROWS)
            val tickers = coroutineScope {
                symbols.map { async { repository.fetchSingleTicker(settings.exchange, it) } }.awaitAll()
            }
            // 인터넷이 안 되면 지금 보이는 값을 그대로 둔다
            if (symbols.isNotEmpty() && tickers.all { it == null }) return
            manager.updateAppWidget(component, render(context, settings, symbols, tickers))
        }

        private fun render(
            context: Context,
            settings: UserSettings,
            symbols: List<String>,
            tickers: List<CoinTicker?>
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_prices)
            views.removeAllViews(R.id.widget_rows)
            views.setTextViewText(
                R.id.widget_title,
                "${settings.exchange.displayName} · ${SimpleDateFormat("HH:mm", Locale.KOREA).format(Date())} 기준"
            )
            val refresh = PendingIntent.getBroadcast(
                context, 0, Intent(context, PriceWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh, refresh)
            if (symbols.isEmpty()) {
                val row = RemoteViews(context.packageName, R.layout.widget_price_row)
                row.setTextViewText(R.id.row_symbol, "즐겨찾기한 코인이 없어요")
                views.addView(R.id.widget_rows, row)
            }
            symbols.forEachIndexed { i, symbol ->
                val t = tickers[i]
                val row = RemoteViews(context.packageName, R.layout.widget_price_row)
                row.setTextViewText(R.id.row_symbol, symbol)
                row.setTextViewText(R.id.row_price, t?.let { FormatUtils.formatPrice(it.price, settings.exchange) } ?: "—")
                row.setTextViewText(R.id.row_change, t?.let { FormatUtils.formatPercent(it.change24hRate) } ?: "")
                if (t != null) {
                    val up = t.change24hRate >= 0.0
                    val color = when {
                        settings.koreaColorStyle -> if (up) R.color.widget_kr_up else R.color.widget_kr_down
                        else -> if (up) R.color.widget_gl_up else R.color.widget_gl_down
                    }
                    // 색 이름으로 넘겨야 밝은/어두운 모드가 바뀔 때 위젯 색도 함께 바뀐다(안드로이드 12부터 지원)
                    if (Build.VERSION.SDK_INT >= 31) row.setColor(R.id.row_change, "setTextColor", color)
                    else row.setTextColor(R.id.row_change, context.getColor(color))
                }
                row.setOnClickPendingIntent(R.id.widget_row, PriceAlerts.openIntent(context, settings.exchange, symbol))
                views.addView(R.id.widget_rows, row)
            }
            return views
        }
    }
}
