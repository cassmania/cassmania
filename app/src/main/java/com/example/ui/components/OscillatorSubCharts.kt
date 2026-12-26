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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChartLayer
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.MacdPoint
import com.example.util.StochasticPoint
import java.util.Locale
import kotlin.math.abs

/** 아지트에 올릴 그림에서만 시간봉과 지표 이름에 쓰는 색. 평소 화면에서는 null */
val LocalCaptureLabel = staticCompositionLocalOf<Color?> { null }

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
                    fontWeight = LocalCaptureLabel.current?.let { FontWeight.Bold },
                    color = LocalCaptureLabel.current ?: palette.textSecondary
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

            GuideAxis("70" to -0.455f, "50" to 0f, "30" to 0.455f)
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
        maxOf(abs(p.macd), abs(p.signal ?: 0.0), abs(p.histogram ?: 0.0))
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
                activePoint.signal?.let {
                    Text(
                        text = "DEA ${formatMacdVal(it)}",
                        style = NumericPriceStyle.copy(fontSize = 10.sp),
                        color = palette.ma7Color
                    )
                }
                activePoint.histogram?.let {
                    Text(
                        text = "HIST ${formatMacdVal(it)}",
                        style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = if (it >= 0) palette.bullColor else palette.bearColor
                    )
                }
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
                    val hist = p?.histogram
                    if (hist != null) {
                        val x = idx * slotW + (slotW - barW) / 2f
                        val yVal = valToY(hist)
                        val top = minOf(midY, yVal)
                        val barH = abs(yVal - midY).coerceAtLeast(1.dp.toPx())
                        val barColor = if (hist >= 0) palette.bullColor else palette.bearColor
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
                var sigStarted = false
                visibleMacd.forEachIndexed { idx, p ->
                    if (p != null) {
                        val x = idx * slotW + slotW / 2f
                        val yM = valToY(p.macd)
                        if (started) macdPath.lineTo(x, yM) else macdPath.moveTo(x, yM)
                        started = true
                        p.signal?.let { sig ->
                            val yS = valToY(sig)
                            if (sigStarted) sigPath.lineTo(x, yS) else sigPath.moveTo(x, yS)
                            sigStarted = true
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
                    fontWeight = LocalCaptureLabel.current?.let { FontWeight.Bold },
                    color = LocalCaptureLabel.current ?: palette.textSecondary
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

            GuideAxis("80" to -0.68f, "50" to 0f, "20" to 0.68f)
        }
    }
}

/** 켜 둔 보조 차트를 순서대로 쌓는다(대시보드·전체화면 공용). */
@Composable
internal fun OscillatorStack(
    layers: Set<ChartLayer>,
    vis: VisibleIndicators,
    selectedVisibleIndex: Int?
) {
    val palette = LocalMacPalette.current
    if (ChartLayer.RSI in layers) RsiSubChart(vis.rsi, selectedVisibleIndex)
    if (ChartLayer.MACD in layers) MacdSubChart(vis.macd, selectedVisibleIndex)
    if (ChartLayer.STOCHASTIC in layers) StochasticSubChart(vis.stoch, selectedVisibleIndex)
    if (ChartLayer.CCI in layers) {
        val bound = remember(vis) { vis.cci.maxOfOrNull { abs(it ?: 0.0) }?.coerceAtLeast(200.0) ?: 200.0 }
        LineSubChart(
            title = "CCI (20)",
            lines = listOf(SubChartLine("", palette.amber, vis.cci)),
            min = -bound,
            max = bound,
            guides = listOf(100.0 to palette.bearColor, -100.0 to palette.bullColor, 0.0 to palette.textTertiary),
            selectedVisibleIndex = selectedVisibleIndex
        )
    }
    if (ChartLayer.ADX in layers) {
        val lines = remember(vis, palette) {
            listOf(
                SubChartLine("ADX", palette.ma25Color, vis.adx.map { it?.adx }),
                SubChartLine("+DI", palette.bullColor, vis.adx.map { it?.plusDi }),
                SubChartLine("-DI", palette.bearColor, vis.adx.map { it?.minusDi })
            )
        }
        val top = remember(lines) { lines.maxOf { l -> l.values.maxOfOrNull { it ?: 0.0 } ?: 0.0 }.coerceAtLeast(50.0) }
        LineSubChart(
            title = "ADX (14)",
            lines = lines,
            min = 0.0,
            max = top,
            guides = listOf(25.0 to palette.textTertiary),
            selectedVisibleIndex = selectedVisibleIndex
        )
    }
}

internal class SubChartLine(val label: String, val color: Color, val values: List<Double?>)

/** 선 몇 개와 기준선만 있는 보조 차트. x 축 간격은 메인 차트와 같다. */
@Composable
private fun LineSubChart(
    title: String,
    lines: List<SubChartLine>,
    min: Double,
    max: Double,
    guides: List<Pair<Double, Color>>,
    selectedVisibleIndex: Int?
) {
    val palette = LocalMacPalette.current
    val textMeasurer = rememberTextMeasurer()
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.divider))
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            lines.forEach { line ->
                val v = if (selectedVisibleIndex != null) line.values.getOrNull(selectedVisibleIndex) else line.values.lastOrNull()
                if (v != null) {
                    Text(
                        text = "${line.label} ${String.format(Locale.US, "%.1f", v)}".trim(),
                        style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = line.color
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
            val axisW = 68.dp.toPx()
            val w = size.width - axisW
            val pad = 4.dp.toPx()
            val slotW = w / lines.first().values.size.coerceAtLeast(1)
            fun toY(v: Double): Float =
                size.height - pad - ((v - min) / (max - min)).toFloat().coerceIn(0f, 1f) * (size.height - pad * 2)

            val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
            var labelBottom = Float.NEGATIVE_INFINITY
            var labelTop = Float.POSITIVE_INFINITY
            guides.forEach { (level, color) ->
                val y = toY(level)
                drawLine(color.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), 0.9.dp.toPx(), pathEffect = dash)
                val label = textMeasurer.measure("%.0f".format(level), NumericPriceStyle.copy(fontSize = 10.sp, color = palette.textTertiary))
                val top = (y - label.size.height / 2f).coerceIn(0f, size.height - label.size.height)
                // 축 범위가 넓어 기준선이 붙으면 겹치는 숫자는 생략한다(중요한 기준부터 적는다)
                if (top >= labelBottom || top + label.size.height <= labelTop) {
                    drawText(label, topLeft = Offset(size.width - label.size.width, top))
                    labelBottom = maxOf(labelBottom, top + label.size.height)
                    labelTop = minOf(labelTop, top)
                }
            }
            lines.forEach { line ->
                val path = Path()
                var started = false
                line.values.forEachIndexed { idx, v ->
                    if (v != null) {
                        val x = idx * slotW + slotW / 2f
                        if (started) path.lineTo(x, toY(v)) else path.moveTo(x, toY(v))
                        started = true
                    }
                }
                drawPath(path, line.color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (selectedVisibleIndex != null) {
                val cx = selectedVisibleIndex * slotW + slotW / 2f
                drawLine(palette.textSecondary.copy(alpha = 0.6f), Offset(cx, 0f), Offset(cx, size.height), 1.dp.toPx())
            }
        }
    }
}

/** 오른쪽 축 숫자를 실제 기준선 높이에 맞춰 놓는다(-1 = 맨 위, 1 = 맨 아래). */
@Composable
private fun GuideAxis(vararg marks: Pair<String, Float>) {
    Box(modifier = Modifier.width(68.dp).fillMaxHeight()) {
        marks.forEach { (text, bias) ->
            Text(
                text = text,
                style = NumericPriceStyle.copy(fontSize = 10.sp),
                color = LocalMacPalette.current.textTertiary,
                modifier = Modifier.align(BiasAlignment(1f, bias))
            )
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
