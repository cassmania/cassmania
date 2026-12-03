package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoinDefinition
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.MarketSearchItem
import com.example.data.model.SupportedCoins
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils

private enum class SearchFilterMode(val label: String) {
    ALL("전체 마켓"),
    FAVORITES("즐겨찾기"),
    GAINERS("상승 TOP"),
    LOSERS("하락 TOP"),
    VOLUME("거래대금 TOP")
}

@Composable
fun FullscreenCoinSearchScreen(
    exchange: ExchangeSource,
    selectedSymbol: String,
    tickers: Map<String, CoinTicker>,
    marketCatalog: List<MarketSearchItem>,
    isLoadingCatalog: Boolean,
    favoriteSymbols: Set<String>,
    onLoadCatalog: (Boolean) -> Unit,
    onSelectCoin: (MarketSearchItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalMacPalette.current
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(SearchFilterMode.ALL) }

    BackHandler(onBack = onClose)

    LaunchedEffect(exchange) {
        onLoadCatalog(false)
    }

    // Merge live tickers with full market catalog
    val mergedItems = remember(tickers, marketCatalog) {
        val bySymbol = LinkedHashMap<String, MarketSearchItem>()
        SupportedCoins.coreWatchlist.forEach { def ->
            val live = tickers[def.symbol]
            bySymbol[def.symbol] = MarketSearchItem(
                symbol = def.symbol,
                nameKo = def.nameKo,
                nameEn = def.nameEn,
                price = live?.price ?: 0.0,
                change24hRate = live?.change24hRate ?: 0.0,
                quoteVolume24h = live?.quoteVolume24h ?: 0.0,
                badgeColorHex = def.badgeColorHex
            )
        }
        marketCatalog.forEach { cat ->
            val live = tickers[cat.symbol]
            bySymbol[cat.symbol] = if (live != null && live.price > 0.0) {
                cat.copy(
                    price = live.price,
                    change24hRate = live.change24hRate,
                    quoteVolume24h = live.quoteVolume24h
                )
            } else cat
        }
        bySymbol.values.toList()
    }

    val filteredItems = remember(mergedItems, query, filterMode, favoriteSymbols) {
        val q = query.trim().lowercase()
        val base = mergedItems.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.symbol.lowercase().contains(q) ||
                item.nameKo.lowercase().contains(q) ||
                item.nameEn.lowercase().contains(q)
            val matchesFilter = when (filterMode) {
                SearchFilterMode.FAVORITES -> favoriteSymbols.contains(item.symbol)
                else -> true
            }
            matchesQuery && matchesFilter
        }
        when (filterMode) {
            SearchFilterMode.GAINERS -> base.sortedByDescending { it.change24hRate }
            SearchFilterMode.LOSERS -> base.sortedBy { it.change24hRate }
            SearchFilterMode.VOLUME -> base.sortedByDescending { it.quoteVolume24h }
            else -> base
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = palette.windowBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // macOS Fullscreen Search Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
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
                        text = "전체 코인 검색 · ${exchange.displayName} ${exchange.quoteCurrency}",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onLoadCatalog(true) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("search_refresh_catalog")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "마켓 목록 새로고침",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_fullscreen_search")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "닫기",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp)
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

            // Spotlight Search Bar + Filters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarSurface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.windowSurface)
                        .border(1.5.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "심볼 또는 코인명 검색 (예: BTC, PEPE, BNB, 솔라나…)",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fullscreen_search_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "지우기",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { query = "" }
                        )
                    }
                }

                // Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchFilterMode.entries.forEach { mode ->
                        val active = filterMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) palette.accent.copy(alpha = 0.16f) else palette.elevatedSurface)
                                .border(
                                    1.dp,
                                    if (active) palette.accent else palette.border,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { filterMode = mode }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                                .testTag("search_filter_${mode.name}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) palette.accent else palette.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${filteredItems.size}개 종목",
                        style = NumericPriceStyle.copy(fontSize = 11.sp),
                        color = palette.textTertiary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )

            // Search Results List
            if (isLoadingCatalog && marketCatalog.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${exchange.displayName} 전체 마켓 시세를 불러오는 중…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "일치하는 코인이 없습니다. 다른 심볼이나 이름을 입력해 보세요.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textTertiary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.symbol }) { item ->
                        FullscreenSearchResultRow(
                            item = item,
                            exchange = exchange,
                            isSelected = item.symbol == selectedSymbol,
                            isFavorite = favoriteSymbols.contains(item.symbol),
                            onSelect = {
                                onSelectCoin(item)
                                onClose()
                            },
                            onToggleFavorite = { onToggleFavorite(item.symbol) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenSearchResultRow(
    item: MarketSearchItem,
    exchange: ExchangeSource,
    isSelected: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val palette = LocalMacPalette.current
    val isUp = item.change24hRate >= 0.0
    val deltaColor = if (isUp) palette.bullColor else palette.bearColor
    val def = CoinDefinition(
        symbol = item.symbol,
        nameKo = item.nameKo,
        nameEn = item.nameEn,
        binanceSymbol = "${item.symbol}USDT",
        upbitMarket = "KRW-${item.symbol}",
        badgeColorHex = item.badgeColorHex
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else palette.windowSurface)
            .border(
                1.dp,
                if (isSelected) palette.accent else palette.border,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp)
            .testTag("fullscreen_result_${item.symbol}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoinBadge(coin = def, sizeDp = 38)
        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.symbol,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "/ ${exchange.quoteCurrency}",
                    style = NumericPriceStyle.copy(fontSize = 11.sp),
                    color = palette.textTertiary
                )
            }
            Text(
                text = if (item.nameKo == item.nameEn) item.nameEn else "${item.nameKo} · ${item.nameEn}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = if (item.price > 0.0) FormatUtils.formatPrice(item.price, exchange) else "—",
                style = NumericPriceStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.quoteVolume24h > 0.0) {
                    Text(
                        text = "거래 ${FormatUtils.formatQuoteVolume(item.quoteVolume24h, exchange)}",
                        style = NumericPriceStyle.copy(fontSize = 10.sp),
                        color = palette.textTertiary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(deltaColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = FormatUtils.formatPercent(item.change24hRate),
                        style = NumericPriceStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = deltaColor
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("search_fav_${item.symbol}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "Favorite ${item.symbol}",
                tint = if (isFavorite) palette.amber else palette.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
