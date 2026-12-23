package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.alerts.PriceAlerts
import com.example.data.model.CoinDefinition
import com.example.data.model.ExchangeSource
import com.example.data.model.PriceAlert
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.MathContext

/** 앱이 보여 주는 자릿수에 맞춘 입력용 가격(쉼표 없음) */
internal fun priceInputText(price: Double): String {
    val digits = when {
        price >= 1000.0 -> BigDecimal(price).setScale(0, java.math.RoundingMode.HALF_UP)
        else -> BigDecimal(price).round(MathContext(5))
    }
    return digits.stripTrailingZeros().toPlainString()
}

internal fun parsePriceInput(text: String): Double? =
    text.replace(",", "").trim().toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }

@Composable
fun PriceAlertDialog(
    coin: CoinDefinition,
    exchange: ExchangeSource,
    currentPrice: Double,
    alerts: List<PriceAlert>,
    onAdd: suspend (Double) -> String?,
    onRemove: (PriceAlert) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMacPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var canNotify by remember { mutableStateOf(PriceAlerts.canNotify(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = PriceAlerts.canNotify(context)
    }

    fun submit() {
        val target = parsePriceInput(input)
        if (target == null) {
            message = "가격을 숫자로 적어 주세요"
            return
        }
        scope.launch {
            message = onAdd(target)
            if (message == null) {
                input = ""
                if (!canNotify && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "가격 알림",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_alerts")) {
                    Icon(Icons.Rounded.Close, "닫기", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Text(
                text = "${coin.nameKo} 지금 ${FormatUtils.formatPrice(currentPrice, exchange)}",
                style = NumericPriceStyle,
                color = palette.textSecondary
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; message = null },
                label = { Text("알림 받을 가격 (${exchange.quoteCurrency})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().testTag("alert_price_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-5, -3, -1, 1, 3, 5).forEach { pct ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevatedSurface)
                            .clickable(enabled = currentPrice > 0.0) {
                                input = priceInputText(currentPrice * (1 + pct / 100.0))
                                message = null
                            }
                            .padding(vertical = 14.dp)
                    ) {
                        Text(
                            text = "${if (pct > 0) "+" else ""}$pct%",
                            style = NumericPriceStyle.copy(fontSize = 12.sp),
                            maxLines = 1,
                            color = if (pct > 0) palette.bullColor else palette.bearColor
                        )
                    }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.amber) }
            Button(
                onClick = { submit() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.fillMaxWidth().testTag("alert_add")
            ) { Text("알림 추가") }

            if (!canNotify && alerts.isNotEmpty()) {
                Text(
                    text = "이 앱의 알림이 꺼져 있어 울리지 않아요. 폰 설정 > 애플리케이션 > CoinChart > 알림에서 켜 주세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.amber
                )
            }

            alerts.forEach { alert ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.elevatedSurface)
                        .padding(start = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            text = "${alert.symbol} ${FormatUtils.formatPrice(alert.target, alert.exchange)}",
                            style = NumericPriceStyle,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${alert.exchange.displayName} · ${if (alert.above) "이 가격 위로 오르면" else "이 가격 아래로 내리면"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    IconButton(onClick = { onRemove(alert) }) {
                        Icon(Icons.Rounded.Delete, "${alert.symbol} 알림 지우기", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Text(
                text = "한 번 울리면 지워집니다. 앱을 켜 두면 바로, 꺼 두면 15분쯤마다 확인합니다(그 사이 잠깐 닿은 가격도 찾습니다). 폰이 절전 중이면 더 늦을 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
    }
}
