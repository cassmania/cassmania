package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.MacdPoint
import com.example.util.StochasticPoint
import java.util.Locale
import kotlin.math.abs

@Composable
fun RsiSubChart(
    visibleRsi: List<Double?>,
    selectedVisibleIndex: Int?,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val activeIdx = selectedVisibleIndex ?: visibleRsi.indexOfLast { it != null }
    val activeVal = if (activeIdx in visibleRsi.indices) visibleRsi[activeIdx] else null
    val statusText = when {
        activeVal == null -> ""
        activeVal >= 70.0 -> "과매수"
        activeVal <= 30.0 -> "과매도"
        else -> "중립"
    }
    val valueColor = when {
        activeVal == null -> palette.textSecondary
        activeVal >= 70.0 -> palette.bearColor
        activeVal <= 30.0 -> palette.bullColor
        else -> palette.ma25Color
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RSI (14)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                if (activeVal != null) {
                    Text(
                        text = String.format(Locale.US, "%.1f", activeVal),
                        style = NumericPriceStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = valueColor
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(valueColor.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 10.sp,
                            color = valueColor
                        )
                    }
                }
            }
            Text(
                text = "70 / 30",
                style = NumericPriceStyle.copy(fontSize = 10.sp),
                color = palette.textTertiary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val w = size.width
                val h = size.height
                val slotW = w / visibleRsi.size.coerceAtLeast(1)

                fun rsiY(v: Double): Float {
                    val norm = (v.coerceIn(0.0, 100.0) / 100.0).toFloat()
                    return h - (norm * (h - 6.dp.toPx())) - 3.dp.toPx()
                }

                // Shaded 30..70 channel
                val y70 = rsiY(70.0)
                val y30 = rsiY(30.0)
                drawRect(
                    color = palette.ma25Color.copy(alpha = 0.06f),
                    topLeft = Offset(0f, y70),
                    size = Size(w, (y30 - y70).coerceAtLeast(1f))
                )

                val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                drawLine(
                    color = palette.bearColor.copy(alpha = 0.45f),
                    start = Offset(0f, y70),
                    end = Offset(w, y70),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = dash
                )
                drawLine(
                    color = palette.bullColor.copy(alpha = 0.45f),
                    start = Offset(0f, y30),
                    end = Offset(w, y30),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = dash
                )

                val path = Path()
                var started = false
                visibleRsi.forEachIndexed { idx, v ->
                    if (v != null) {
                        val x = idx * slotW + slotW / 2f
                        val y = rsiY(v)
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                }
                if (started) {
                    drawPath(
                        path = path,
                        color = palette.ma25Color,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (selectedVisibleIndex != null && selectedVisibleIndex in visibleRsi.indices) {
                    val cx = selectedVisibleIndex * slotW + slotW / 2f
                    drawLine(
                        color = palette.textSecondary.copy(alpha = 0.6f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    visibleRsi[selectedVisibleIndex]?.let { v ->
                        drawCircle(
                            color = palette.ma25Color,
                            radius = 3.5.dp.toPx(),
                            center = Offset(cx, rsiY(v))
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("70", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
                Text("50", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
                Text("30", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
            }
        }
    }
}

@Composable
fun MacdSubChart(
    visibleMacd: List<MacdPoint?>,
    selectedVisibleIndex: Int?,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val activeIdx = selectedVisibleIndex ?: visibleMacd.indexOfLast { it != null }
    val activePoint = if (activeIdx in visibleMacd.indices) visibleMacd[activeIdx] else null

    val maxAbs = visibleMacd.filterNotNull().maxOfOrNull { p ->
        maxOf(abs(p.macd), abs(p.signal), abs(p.histogram))
    }?.coerceAtLeast(1e-8) ?: 1.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MACD (12,26,9)",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            if (activePoint != null) {
                Text(
                    text = "DIF ${formatMacdVal(activePoint.macd)}",
                    style = NumericPriceStyle.copy(fontSize = 10.sp),
                    color = palette.accent
                )
                Text(
                    text = "DEA ${formatMacdVal(activePoint.signal)}",
                    style = NumericPriceStyle.copy(fontSize = 10.sp),
                    color = palette.ma7Color
                )
                val histColor = if (activePoint.histogram >= 0) palette.bullColor else palette.bearColor
                Text(
                    text = "HIST ${formatMacdVal(activePoint.histogram)}",
                    style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = histColor
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val halfH = (h / 2f - 4.dp.toPx()).coerceAtLeast(1f)
                val slotW = w / visibleMacd.size.coerceAtLeast(1)

                fun valToY(v: Double): Float {
                    return midY - ((v / maxAbs).toFloat().coerceIn(-1f, 1f) * halfH)
                }

                // Zero baseline
                drawLine(
                    color = palette.divider,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.dp.toPx()
                )

                // Histogram bars
                val barW = (slotW * 0.58f).coerceAtLeast(1.5.dp.toPx())
                visibleMacd.forEachIndexed { idx, p ->
                    if (p != null) {
                        val x = idx * slotW + (slotW - barW) / 2f
                        val yVal = valToY(p.histogram)
                        val top = minOf(midY, yVal)
                        val barH = abs(yVal - midY).coerceAtLeast(1.dp.toPx())
                        val barColor = if (p.histogram >= 0) palette.bullColor else palette.bearColor
                        drawRect(
                            color = barColor.copy(alpha = 0.55f),
                            topLeft = Offset(x, top),
                            size = Size(barW, barH)
                        )
                    }
                }

                // MACD line & Signal line
                val macdPath = Path()
                val sigPath = Path()
                var started = false
                visibleMacd.forEachIndexed { idx, p ->
                    if (p != null) {
                        val x = idx * slotW + slotW / 2f
                        val yM = valToY(p.macd)
                        val yS = valToY(p.signal)
                        if (!started) {
                            macdPath.moveTo(x, yM)
                            sigPath.moveTo(x, yS)
                            started = true
                        } else {
                            macdPath.lineTo(x, yM)
                            sigPath.lineTo(x, yS)
                        }
                    }
                }
                if (started) {
                    drawPath(
                        path = macdPath,
                        color = palette.accent,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = sigPath,
                        color = palette.ma7Color,
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (selectedVisibleIndex != null && selectedVisibleIndex in visibleMacd.indices) {
                    val cx = selectedVisibleIndex * slotW + slotW / 2f
                    drawLine(
                        color = palette.textSecondary.copy(alpha = 0.6f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(formatMacdVal(maxAbs), style = NumericPriceStyle.copy(fontSize = 9.sp), color = palette.textTertiary)
                Text("0", style = NumericPriceStyle.copy(fontSize = 9.sp), color = palette.textTertiary)
                Text(formatMacdVal(-maxAbs), style = NumericPriceStyle.copy(fontSize = 9.sp), color = palette.textTertiary)
            }
        }
    }
}

@Composable
fun StochasticSubChart(
    visibleStoch: List<StochasticPoint?>,
    selectedVisibleIndex: Int?,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val activeIdx = selectedVisibleIndex ?: visibleStoch.indexOfLast { it != null }
    val activePoint = if (activeIdx in visibleStoch.indices) visibleStoch[activeIdx] else null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stoch (14,3,3)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                if (activePoint != null) {
                    Text(
                        text = "%K ${String.format(Locale.US, "%.1f", activePoint.k)}",
                        style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = palette.accent
                    )
                    Text(
                        text = "%D ${String.format(Locale.US, "%.1f", activePoint.d)}",
                        style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = palette.ma7Color
                    )
                }
            }
            Text(
                text = "80 / 20",
                style = NumericPriceStyle.copy(fontSize = 10.sp),
                color = palette.textTertiary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val w = size.width
                val h = size.height
                val slotW = w / visibleStoch.size.coerceAtLeast(1)

                fun stochY(v: Double): Float {
                    val norm = (v.coerceIn(0.0, 100.0) / 100.0).toFloat()
                    return h - (norm * (h - 6.dp.toPx())) - 3.dp.toPx()
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                val y80 = stochY(80.0)
                val y20 = stochY(20.0)
                drawLine(palette.bearColor.copy(alpha = 0.4f), Offset(0f, y80), Offset(w, y80), 0.9.dp.toPx(), pathEffect = dash)
                drawLine(palette.bullColor.copy(alpha = 0.4f), Offset(0f, y20), Offset(w, y20), 0.9.dp.toPx(), pathEffect = dash)

                val kPath = Path()
                val dPath = Path()
                var started = false
                visibleStoch.forEachIndexed { idx, p ->
                    if (p != null) {
                        val x = idx * slotW + slotW / 2f
                        val yK = stochY(p.k)
                        val yD = stochY(p.d)
                        if (!started) {
                            kPath.moveTo(x, yK)
                            dPath.moveTo(x, yD)
                            started = true
                        } else {
                            kPath.lineTo(x, yK)
                            dPath.lineTo(x, yD)
                        }
                    }
                }
                if (started) {
                    drawPath(kPath, palette.accent, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(dPath, palette.ma7Color, style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                if (selectedVisibleIndex != null && selectedVisibleIndex in visibleStoch.indices) {
                    val cx = selectedVisibleIndex * slotW + slotW / 2f
                    drawLine(palette.textSecondary.copy(alpha = 0.6f), Offset(cx, 0f), Offset(cx, h), 1.dp.toPx())
                }
            }

            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("80", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
                Text("50", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
                Text("20", style = NumericPriceStyle.copy(fontSize = 10.sp), color = palette.textTertiary)
            }
        }
    }
}

private fun formatMacdVal(value: Double): String {
    return when {
        abs(value) >= 100.0 -> String.format(Locale.US, "%.1f", value)
        abs(value) >= 1.0 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.4f", value)
    }
}
