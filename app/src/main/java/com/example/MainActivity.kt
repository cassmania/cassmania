package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ThemeMode
import com.example.ui.CoinChartDashboardScreen
import com.example.ui.CoinChartViewModel
import com.example.ui.theme.CoinChartTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: CoinChartViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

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
}
