package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CoinDefinition
import com.example.data.model.ConnectionStatus
import com.example.data.model.ExchangeSource
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.TrafficGreen
import com.example.ui.theme.TrafficRed
import com.example.ui.theme.TrafficYellow

@Composable
fun MacWindowToolbar(
    exchange: ExchangeSource,
    connectionStatus: ConnectionStatus,
    compactMode: Boolean,
    onSelectExchange: (ExchangeSource) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBriefingRoom: () -> Unit,
    onOpenFullscreenChart: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.sidebarSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MacTrafficLights()
                Text(
                    text = "CoinChart",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ConnectionStatusPill(status = connectionStatus)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!compactMode) {
                    MacSegmentedControl(
                        items = ExchangeSource.entries,
                        selectedItem = exchange,
                        labelProvider = { "${it.displayName} ${it.quoteCurrency}" },
                        onItemSelected = onSelectExchange,
                        tagPrefix = "exchange"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    ToolbarActionPill(
                        icon = Icons.Rounded.Search,
                        label = "검색",
                        tint = palette.textPrimary,
                        containerColor = palette.elevatedSurface,
                        borderColor = palette.border,
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("toolbar_search_button")
                    )
                    ToolbarActionPill(
                        icon = Icons.Rounded.OpenInFull,
                        label = "전체차트",
                        tint = palette.textPrimary,
                        containerColor = palette.elevatedSurface,
                        borderColor = palette.border,
                        onClick = onOpenFullscreenChart,
                        modifier = Modifier.testTag("toolbar_fullscreen_button")
                    )
                    ToolbarActionPill(
                        icon = Icons.Rounded.AutoGraph,
                        label = "브리핑 룸",
                        tint = palette.accent,
                        containerColor = palette.accent.copy(alpha = 0.14f),
                        borderColor = palette.accent.copy(alpha = 0.35f),
                        onClick = onOpenBriefingRoom,
                        modifier = Modifier.testTag("toolbar_briefing_button")
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.retry_action),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (compactMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MacSegmentedControl(
                    items = ExchangeSource.entries,
                    selectedItem = exchange,
                    labelProvider = { "${it.displayName} (${it.quoteCurrency})" },
                    onItemSelected = onSelectExchange,
                    tagPrefix = "exchange",
                    modifier = Modifier.fillMaxWidth(),
                    equalWidth = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolbarActionPill(
                        icon = Icons.Rounded.Search,
                        label = "코인 검색",
                        tint = palette.textPrimary,
                        containerColor = palette.elevatedSurface,
                        borderColor = palette.border,
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toolbar_search_button")
                    )
                    ToolbarActionPill(
                        icon = Icons.Rounded.OpenInFull,
                        label = "전체차트",
                        tint = palette.textPrimary,
                        containerColor = palette.elevatedSurface,
                        borderColor = palette.border,
                        onClick = onOpenFullscreenChart,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toolbar_fullscreen_button")
                    )
                    ToolbarActionPill(
                        icon = Icons.Rounded.AutoGraph,
                        label = "브리핑 룸",
                        tint = palette.accent,
                        containerColor = palette.accent.copy(alpha = 0.14f),
                        borderColor = palette.accent.copy(alpha = 0.35f),
                        onClick = onOpenBriefingRoom,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toolbar_briefing_button")
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider)
        )
    }
}

@Composable
private fun ToolbarActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    containerColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MacTrafficLights(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(TrafficRed)
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(TrafficYellow)
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(TrafficGreen)
        )
    }
}

@Composable
fun ConnectionStatusPill(
    status: ConnectionStatus,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "livePulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        // 3초에 한 번 0.6초만 깜빡인다(예전엔 쉬지 않고 깜빡여 화면을 계속 다시 그렸다)
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3_000
                1f at 0
                0.35f at 300
                1f at 600
                1f at 3_000
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

    val (dotColor, labelRes) = when (status) {
        ConnectionStatus.CONNECTED -> TrafficGreen to R.string.status_connected
        ConnectionStatus.CONNECTING -> palette.amber to R.string.status_connecting
        ConnectionStatus.RECONNECTING -> palette.amber to R.string.status_reconnecting
        ConnectionStatus.POLLING -> palette.accent to R.string.status_polling
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.elevatedSurface)
            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 깜빡임은 그리기 단계에서만 바꾼다(예전엔 매 프레임 이 부분을 다시 구성해 앱이 쉬지 못했다)
        val pulsing = status == ConnectionStatus.CONNECTED
        Box(
            modifier = Modifier
                .size(7.dp)
                .graphicsLayer { alpha = if (pulsing) pulseAlpha else 1f }
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = palette.textSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun <T> MacSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "segment",
    itemPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
    /** 강조형(시간봉 고르기). 고른 칸을 앱 강조색으로 채운다. */
    neon: Boolean = false,
    /** 가로를 꽉 채워 칸을 똑같이 나눌 때만 true. 옆으로 밀리는 줄 안에서 true 면 칸이 0 폭이 돼 글자가 사라진다. */
    equalWidth: Boolean = false
) {
    val palette = LocalMacPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.elevatedSurface)
            .border(1.dp, if (neon) palette.accent.copy(alpha = 0.35f) else palette.border, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item == selectedItem
            val bgColor by animateColorAsState(
                targetValue = when {
                    !isSelected -> Color.Transparent
                    neon -> palette.accent
                    else -> palette.windowSurface
                },
                animationSpec = tween(180),
                label = "segBg"
            )
            val textColor by animateColorAsState(
                targetValue = when {
                    isSelected && neon -> Color.White
                    isSelected -> palette.textPrimary
                    else -> palette.textSecondary
                },
                animationSpec = tween(180),
                label = "segText"
            )
            Box(
                modifier = Modifier
                    .then(if (equalWidth) Modifier.weight(1f) else Modifier)
                    .clip(RoundedCornerShape(7.dp))
                    .background(bgColor)
                    .then(
                        if (isSelected && !neon) Modifier.border(
                            0.5.dp,
                            palette.border,
                            RoundedCornerShape(7.dp)
                        ) else Modifier
                    )
                    .clickable { onItemSelected(item) }
                    .padding(itemPadding)
                    .testTag("${tagPrefix}_$index"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelProvider(item),
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun CoinBadge(
    coin: CoinDefinition,
    modifier: Modifier = Modifier,
    sizeDp: Int = 34
) {
    val baseColor = Color(coin.badgeColorHex)
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(baseColor.copy(alpha = 0.16f))
            .border(1.dp, baseColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = coin.symbol.take(3),
            style = MaterialTheme.typography.labelSmall,
            fontSize = if (sizeDp >= 38) 12.sp else 10.sp,
            fontWeight = FontWeight.Bold,
            color = baseColor
        )
    }
}

@Composable
fun MiniSparklineChart(
    points: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) {
            drawLine(
                color = lineColor.copy(alpha = 0.45f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.5.dp.toPx()
            )
            return@Canvas
        }
        val minVal = points.min()
        val maxVal = points.max()
        val range = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        val padY = size.height * 0.12f
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

        val linePath = Path()
        val fillPath = Path()

        points.forEachIndexed { idx, v ->
            val x = idx * stepX
            val ratio = ((v - minVal) / range).toFloat()
            val y = size.height - padY - (ratio * usableH)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
