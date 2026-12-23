package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ChartLayer
import com.example.data.model.ChartMode
import com.example.data.model.ExchangeSource
import com.example.data.model.PriceAlert
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "coinchart_prefs")

data class UserSettings(
    val exchange: ExchangeSource = ExchangeSource.BINANCE,
    val selectedSymbol: String = "BTC",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val koreaColorStyle: Boolean = true,
    val chartMode: ChartMode = ChartMode.CANDLE,
    val layers: Set<ChartLayer> = ChartLayer.DEFAULTS,
    val favoriteSymbols: Set<String> = setOf("BTC", "ETH", "SOL", "XRP"),
    val alerts: List<PriceAlert> = emptyList()
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val EXCHANGE = stringPreferencesKey("exchange_v2")
        val SELECTED_SYMBOL = stringPreferencesKey("selected_symbol")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KOREA_COLOR_STYLE = booleanPreferencesKey("korea_color_style")
        val CHART_MODE = stringPreferencesKey("chart_mode")
        val FAVORITES = stringSetPreferencesKey("favorite_symbols")
        val ALERTS = stringSetPreferencesKey("price_alerts")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            exchange = prefs[Keys.EXCHANGE]?.let {
                runCatching { ExchangeSource.valueOf(it) }.getOrNull()
            } ?: ExchangeSource.BINANCE,
            selectedSymbol = prefs[Keys.SELECTED_SYMBOL] ?: "BTC",
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            koreaColorStyle = prefs[Keys.KOREA_COLOR_STYLE] ?: true,
            chartMode = prefs[Keys.CHART_MODE]?.let {
                runCatching { ChartMode.valueOf(it) }.getOrNull()
            } ?: ChartMode.CANDLE,
            layers = ChartLayer.entries
                .filter { prefs[booleanPreferencesKey(it.prefKey)] ?: it.defaultOn }
                .toSet(),
            favoriteSymbols = prefs[Keys.FAVORITES] ?: setOf("BTC", "ETH", "SOL", "XRP"),
            alerts = decodeAlerts(prefs[Keys.ALERTS])
        )
    }

    suspend fun setExchange(exchange: ExchangeSource) {
        context.dataStore.edit { it[Keys.EXCHANGE] = exchange.name }
    }

    suspend fun setSelectedSymbol(symbol: String) {
        context.dataStore.edit { it[Keys.SELECTED_SYMBOL] = symbol }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setKoreaColorStyle(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KOREA_COLOR_STYLE] = enabled }
    }

    suspend fun setChartMode(mode: ChartMode) {
        context.dataStore.edit { it[Keys.CHART_MODE] = mode.name }
    }

    suspend fun setLayer(layer: ChartLayer, show: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey(layer.prefKey)] = show }
    }

    private fun decodeAlerts(raw: Set<String>?): List<PriceAlert> =
        raw.orEmpty().mapNotNull(PriceAlert::decode).sortedWith(compareBy({ it.symbol }, { it.target }))

    /** 같은 알림이 이미 있거나 개수 상한이면 넣지 않고 false */
    suspend fun addAlert(alert: PriceAlert): Boolean {
        var added = false
        context.dataStore.edit { prefs ->
            val current = decodeAlerts(prefs[Keys.ALERTS])
            added = current.size < PriceAlert.MAX_ALERTS && current.none { it.key == alert.key }
            if (added) prefs[Keys.ALERTS] = (current + alert).map { it.encode() }.toSet()
        }
        return added
    }

    /** 지웠으면 true. 화면과 백그라운드가 동시에 같은 알림을 울리지 않게, 지운 쪽만 알림을 띄운다. */
    suspend fun removeAlert(alert: PriceAlert): Boolean {
        var removed = false
        context.dataStore.edit { prefs ->
            val current = decodeAlerts(prefs[Keys.ALERTS])
            val next = current.filter { it.key != alert.key }
            removed = next.size < current.size
            if (removed) prefs[Keys.ALERTS] = next.map { it.encode() }.toSet()
        }
        return removed
    }

    /** 확인한 시각을 앞으로 옮긴다. 그 사이 지워진 알림은 되살리지 않는다. */
    suspend fun markAlertsChecked(checked: Map<String, Long>) {
        if (checked.isEmpty()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.ALERTS] = decodeAlerts(prefs[Keys.ALERTS])
                .map { a -> checked[a.key]?.let { a.copy(checkedUntilMs = maxOf(a.checkedUntilMs, it)) } ?: a }
                .map { it.encode() }
                .toSet()
        }
    }

    suspend fun toggleFavorite(symbol: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITES] ?: setOf("BTC", "ETH", "SOL", "XRP")
            prefs[Keys.FAVORITES] = if (current.contains(symbol)) {
                current - symbol
            } else {
                current + symbol
            }
        }
    }
}
