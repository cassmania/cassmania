package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.OrderBookEntry
import com.example.data.model.OrderBookState
import com.example.data.model.SortOption
import com.example.data.model.SupportedCoins
import com.example.data.model.TradeTick
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils
import kotlinx.coroutines.delay

@Composable
fun OrderBookCard(
    orderBook: OrderBookState,
    exchange: ExchangeSource,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tab_orderbook),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            if (orderBook.spread > 0.0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.elevatedSurface)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "스프레드 ${FormatUtils.formatPrice(orderBook.spread, exchange)} (${
                            String.format("%.2f%%", orderBook.spreadPercent)
                        })",
                        style = NumericPriceStyle.copy(fontSize = 10.sp),
                        color = palette.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (orderBook.asks.isEmpty() && orderBook.bids.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "호가 데이터 수신 대기 중…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary
                )
            }
        } else {
            // Side-by-side Asks & Bids for easy macOS scanning
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "매수 잔량",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                        Text(
                            text = "매수가",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                    orderBook.bids.take(8).forEach { entry ->
                        OrderBookRow(
                            entry = entry,
                            exchange = exchange,
                            isAsk = false
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(216.dp)
                        .background(palette.divider)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "매도가",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                        Text(
                            text = "매도 잔량",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                    orderBook.asks.take(8).forEach { entry ->
                        OrderBookRow(
                            entry = entry,
                            exchange = exchange,
                            isAsk = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderBookRow(
    entry: OrderBookEntry,
    exchange: ExchangeSource,
    isAsk: Boolean
) {
    val palette = LocalMacPalette.current
    val toneColor = if (isAsk) palette.bearColor else palette.bullColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        Box(
            modifier = Modifier
                .align(if (isAsk) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxWidth(entry.depthRatio)
                .height(24.dp)
                .background(toneColor.copy(alpha = 0.14f))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isAsk) {
                Text(
                    text = FormatUtils.formatPrice(entry.price, exchange),
                    style = NumericPriceStyle.copy(fontSize = 11.sp),
                    color = toneColor,
                    maxLines = 1
                )
                Text(
                    text = FormatUtils.formatCoinAmount(entry.size),
                    style = NumericPriceStyle.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    maxLines = 1
                )
            } else {
                Text(
                    text = FormatUtils.formatCoinAmount(entry.size),
                    style = NumericPriceStyle.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = FormatUtils.formatPrice(entry.price, exchange),
                    style = NumericPriceStyle.copy(fontSize = 11.sp),
                    color = toneColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun RecentTradesCard(
    trades: List<TradeTick>,
    exchange: ExchangeSource,
    symbol: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tab_trades),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Text(
                text = "$symbol/${exchange.quoteCurrency}",
                style = NumericPriceStyle.copy(fontSize = 11.sp),
                color = palette.textTertiary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "시간",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                modifier = Modifier.weight(0.9f)
            )
            Text(
                text = "체결가",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.2f)
            )
            Text(
                text = "체결량",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }

        if (trades.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "체결 내역을 수신하는 중…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary
                )
            }
        } else {
            trades.take(12).forEachIndexed { idx, trade ->
                val priceColor = if (trade.isBuy) palette.bullColor else palette.bearColor
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = FormatUtils.formatTradeTime(trade.timestampMs),
                        style = NumericPriceStyle.copy(fontSize = 11.sp),
                        color = palette.textTertiary,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        text = FormatUtils.formatPrice(trade.price, exchange),
                        style = NumericPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = priceColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.2f)
                    )
                    Text(
                        text = FormatUtils.formatCoinAmount(trade.size),
                        style = NumericPriceStyle.copy(fontSize = 11.sp),
                        color = palette.textPrimary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (idx < minOf(trades.size, 12) - 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(palette.divider)
                    )
                }
            }
        }
    }
}

@Composable
fun WatchlistSearchAndFilterBar(
    searchQuery: String,
    favoritesOnly: Boolean,
    sortOption: SortOption,
    onSearchChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onCycleSort: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Spotlight-style search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(17.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coin_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = palette.textSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onSearchChange("") }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (favoritesOnly) palette.accent.copy(alpha = 0.14f) else palette.elevatedSurface)
                    .border(
                        1.dp,
                        if (favoritesOnly) palette.accent.copy(alpha = 0.45f) else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleFavoritesOnly)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("favorites_filter_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (favoritesOnly) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = if (favoritesOnly) palette.amber else palette.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.favorites_only),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (favoritesOnly) palette.textPrimary else palette.textSecondary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.elevatedSurface)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleSort)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("sort_cycle_chip")
            ) {
                Text(
                    text = "정렬: ${sortOption.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
fun WatchlistCoinRow(
    ticker: CoinTicker,
    exchange: ExchangeSource,
    selected: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMacPalette.current
    val def = SupportedCoins.bySymbol(ticker.symbol)
    val isUp = ticker.change24hRate >= 0.0
    val changeColor = if (isUp) palette.bullColor else palette.bearColor

    // Real-time flash highlight when price ticks
    var flashDirection by remember { mutableStateOf(0) }
    var lastFlashAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(ticker.price) {
        val now = android.os.SystemClock.uptimeMillis()
        if (ticker.priceDirection != 0 && now - lastFlashAt >= 1_000L) {
            lastFlashAt = now
            flashDirection = ticker.priceDirection
        }
    }
    LaunchedEffect(flashDirection) {
        if (flashDirection != 0) {
            delay(350)
            flashDirection = 0
        }
    }
    val flashColor by animateColorAsState(
        targetValue = when (flashDirection) {
            1 -> palette.bullColor.copy(alpha = 0.20f)
            -1 -> palette.bearColor.copy(alpha = 0.20f)
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "tickFlash"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> palette.accent.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .then(
                if (selected) Modifier.border(
                    1.dp,
                    palette.accent.copy(alpha = 0.45f),
                    RoundedCornerShape(12.dp)
                ) else Modifier
            )
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("watchlist_row_${ticker.symbol}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoinBadge(coin = def, sizeDp = 34)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = def.symbol,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 1
            )
            Text(
                text = def.nameKo,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        MiniSparklineChart(
            points = ticker.sparkline,
            lineColor = changeColor,
            modifier = Modifier
                .width(46.dp)
                .height(22.dp)
                .padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.width(6.dp))

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(flashColor)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (ticker.price > 0.0) FormatUtils.formatPrice(ticker.price, exchange) else "—",
                style = NumericPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(changeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = FormatUtils.formatPercent(ticker.change24hRate),
                    style = NumericPriceStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = changeColor,
                    maxLines = 1
                )
            }
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("favorite_toggle_${ticker.symbol}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "Favorite ${def.symbol}",
                tint = if (isFavorite) palette.amber else palette.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
