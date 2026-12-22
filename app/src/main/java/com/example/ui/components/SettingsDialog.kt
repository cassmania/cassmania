package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.model.ExchangeSource
import com.example.data.model.ThemeMode
import com.example.ui.theme.LocalMacPalette

@Composable
fun MacPreferencesDialog(
    themeMode: ThemeMode,
    koreaColorStyle: Boolean,
    showMa: Boolean,
    showBollinger: Boolean,
    showVolume: Boolean,
    showRsi: Boolean,
    showMacd: Boolean,
    showStochastic: Boolean,
    showSupportResistance: Boolean,
    showTrendlines: Boolean,
    exchange: ExchangeSource,
    onSelectTheme: (ThemeMode) -> Unit,
    onSetKoreaColor: (Boolean) -> Unit,
    onToggleMa: () -> Unit,
    onToggleBollinger: () -> Unit,
    onToggleVolume: () -> Unit,
    onToggleRsi: () -> Unit,
    onToggleMacd: () -> Unit,
    onToggleStochastic: () -> Unit,
    onToggleSupportResistance: () -> Unit,
    onToggleTrendlines: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMacPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.windowSurface)
                .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MacTrafficLights()
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.theme_mode_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                MacSegmentedControl(
                    items = ThemeMode.entries,
                    selectedItem = themeMode,
                    labelProvider = { it.label },
                    onItemSelected = onSelectTheme,
                    tagPrefix = "theme_mode",
                    modifier = Modifier.fillMaxWidth(),
                    equalWidth = true
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.color_convention_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ColorConventionOption(
                        label = stringResource(R.string.color_korea),
                        selected = koreaColorStyle,
                        onClick = { onSetKoreaColor(true) },
                        modifier = Modifier.testTag("color_korea_option")
                    )
                    ColorConventionOption(
                        label = stringResource(R.string.color_global),
                        selected = !koreaColorStyle,
                        onClick = { onSetKoreaColor(false) },
                        modifier = Modifier.testTag("color_global_option")
                    )
                }
            }

            Text(
                text = "보조지표 설정",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.elevatedSurface)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                IndicatorToggleRow("지지선 / 저항선 (S·R)", showSupportResistance, onToggleSupportResistance)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("자동 추세선 (상승·하락)", showTrendlines, onToggleTrendlines)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("이동평균선 (MA 7 / 25 / 99)", showMa, onToggleMa)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("볼린저 밴드 (BB 20, 2)", showBollinger, onToggleBollinger)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("거래량 히스토그램", showVolume, onToggleVolume)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("RSI (14) 오실레이터", showRsi, onToggleRsi)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("MACD (12, 26, 9)", showMacd, onToggleMacd)
                HorizontalHairline(palette.divider)
                IndicatorToggleRow("스토캐스틱 (14, 3, 3)", showStochastic, onToggleStochastic)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevatedSurface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "실시간 데이터 소스",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = when (exchange) {
                        ExchangeSource.BINANCE -> "Binance Public WebSocket (data-stream.binance.vision) + REST v3"
                        ExchangeSource.UPBIT -> "Upbit Public WebSocket (wss://api.upbit.com) + REST v1"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
        }
    }
}

@Composable
private fun IndicatorToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.windowSurface,
                checkedTrackColor = palette.accent
            )
        )
    }
}

@Composable
private fun HorizontalHairline(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}

@Composable
private fun ColorConventionOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.12f) else palette.elevatedSurface)
            .border(
                1.dp,
                if (selected) palette.accent.copy(alpha = 0.5f) else palette.border,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = palette.textPrimary
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Spacer(modifier = Modifier.size(18.dp))
        }
    }
}
