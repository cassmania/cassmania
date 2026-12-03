package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ChartMode
import com.example.data.model.ExchangeSource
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
    val showMa: Boolean = true,
    val showBollinger: Boolean = false,
    val showVolume: Boolean = true,
    val showRsi: Boolean = true,
    val showMacd: Boolean = true,
    val showStochastic: Boolean = false,
    val showSupportResistance: Boolean = true,
    val showTrendlines: Boolean = true,
    val favoriteSymbols: Set<String> = setOf("BTC", "ETH", "SOL", "XRP")
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val EXCHANGE = stringPreferencesKey("exchange_v2")
        val SELECTED_SYMBOL = stringPreferencesKey("selected_symbol")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KOREA_COLOR_STYLE = booleanPreferencesKey("korea_color_style")
        val CHART_MODE = stringPreferencesKey("chart_mode")
        val SHOW_MA = booleanPreferencesKey("show_ma")
        val SHOW_BOLLINGER = booleanPreferencesKey("show_bollinger")
        val SHOW_VOLUME = booleanPreferencesKey("show_volume")
        val SHOW_RSI = booleanPreferencesKey("show_rsi")
        val SHOW_MACD = booleanPreferencesKey("show_macd")
        val SHOW_STOCHASTIC = booleanPreferencesKey("show_stochastic")
        val SHOW_SUPPORT_RESISTANCE = booleanPreferencesKey("show_support_resistance")
        val SHOW_TRENDLINES = booleanPreferencesKey("show_trendlines")
        val FAVORITES = stringSetPreferencesKey("favorite_symbols")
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
            showMa = prefs[Keys.SHOW_MA] ?: true,
            showBollinger = prefs[Keys.SHOW_BOLLINGER] ?: false,
            showVolume = prefs[Keys.SHOW_VOLUME] ?: true,
            showRsi = prefs[Keys.SHOW_RSI] ?: true,
            showMacd = prefs[Keys.SHOW_MACD] ?: true,
            showStochastic = prefs[Keys.SHOW_STOCHASTIC] ?: false,
            showSupportResistance = prefs[Keys.SHOW_SUPPORT_RESISTANCE] ?: true,
            showTrendlines = prefs[Keys.SHOW_TRENDLINES] ?: true,
            favoriteSymbols = prefs[Keys.FAVORITES] ?: setOf("BTC", "ETH", "SOL", "XRP")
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

    suspend fun setShowMa(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_MA] = show }
    }

    suspend fun setShowBollinger(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_BOLLINGER] = show }
    }

    suspend fun setShowVolume(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_VOLUME] = show }
    }

    suspend fun setShowRsi(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_RSI] = show }
    }

    suspend fun setShowMacd(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_MACD] = show }
    }

    suspend fun setShowStochastic(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_STOCHASTIC] = show }
    }

    suspend fun setShowSupportResistance(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_SUPPORT_RESISTANCE] = show }
    }

    suspend fun setShowTrendlines(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_TRENDLINES] = show }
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
