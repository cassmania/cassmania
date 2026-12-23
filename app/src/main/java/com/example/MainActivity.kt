package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ExchangeSource
import com.example.data.model.ThemeMode
import com.example.ui.CoinChartDashboardScreen
import com.example.ui.CoinChartViewModel
import com.example.ui.theme.CoinChartTheme

class MainActivity : ComponentActivity() {
    /** 알림·위젯에서 눌러 들어온 종목(한 번 열면 비운다) */
    private var pendingCoin by mutableStateOf<Pair<ExchangeSource, String>?>(null)

    private fun readCoin(intent: Intent?) {
        val symbol = intent?.getStringExtra(EXTRA_SYMBOL) ?: return
        val exchange = ExchangeSource.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_EXCHANGE) } ?: return
        pendingCoin = exchange to symbol
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readCoin(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 화면 회전으로 다시 만들어질 때는 옛 인텐트를 또 열지 않는다
        if (savedInstanceState == null) readCoin(intent)
        setContent {
            val viewModel: CoinChartViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingCoin) {
                pendingCoin?.let { (exchange, symbol) ->
                    viewModel.openCoin(exchange, symbol)
                    pendingCoin = null
                }
            }

            val useDarkTheme = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            CoinChartTheme(
                darkTheme = useDarkTheme,
                koreaColorStyle = state.koreaColorStyle
            ) {
                CoinChartDashboardScreen(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    companion object {
        const val EXTRA_EXCHANGE = "exchange"
        const val EXTRA_SYMBOL = "symbol"
    }
}
